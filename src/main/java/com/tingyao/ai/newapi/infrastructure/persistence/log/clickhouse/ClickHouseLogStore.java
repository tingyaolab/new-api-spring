package com.tingyao.ai.newapi.infrastructure.persistence.log.clickhouse;

import com.tingyao.ai.newapi.domain.log.LogSearchCriteria;
import com.tingyao.ai.newapi.domain.log.LogStatResult;
import com.tingyao.ai.newapi.infrastructure.persistence.log.entity.LogEntity;
import org.springframework.jdbc.core.JdbcOperations;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

@Repository
public class ClickHouseLogStore {

    private static final String SELECT_COLUMNS = """
            l.id, l.user_id, l.created_at, l.type, l.content, l.username,
            l.token_name, l.model_name, l.quota, l.prompt_tokens,
            l.completion_tokens, l.use_time, l.is_stream, l.channel_id,
            l.token_id, l.`group`, l.ip, l.request_id,
            l.upstream_request_id, l.other
            """;

    private static final String INSERT_SQL = """
            INSERT INTO logs (
                user_id, created_at, type, content, username, token_name,
                model_name, quota, prompt_tokens, completion_tokens, use_time,
                is_stream, channel_id, token_id, `group`, ip, request_id,
                upstream_request_id, other
            ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            """;

    private final ClickHouseLogClient client;

    public ClickHouseLogStore(ClickHouseLogClient client) {
        this.client = client;
    }

    public boolean isEnabled() {
        return client.isEnabled();
    }

    /** 写入完整日志字段，ID 使用 ClickHouse 默认值 */
    public void insert(LogEntity logEntity) {
        operations().update(
                INSERT_SQL,
                integerValue(logEntity.getUserId()),
                longValue(logEntity.getCreatedAt()),
                integerValue(logEntity.getType()),
                textValue(logEntity.getContent()),
                textValue(logEntity.getUsername()),
                textValue(logEntity.getTokenName()),
                textValue(logEntity.getModelName()),
                integerValue(logEntity.getQuota()),
                integerValue(logEntity.getPromptTokens()),
                integerValue(logEntity.getCompletionTokens()),
                integerValue(logEntity.getUseTime()),
                Boolean.TRUE.equals(logEntity.getIsStream()) ? 1 : 0,
                integerValue(logEntity.getChannelId()),
                integerValue(logEntity.getTokenId()),
                textValue(logEntity.getLogGroup()),
                textValue(logEntity.getIp()),
                textValue(logEntity.getRequestId()),
                textValue(logEntity.getUpstreamRequestId()),
                textValue(logEntity.getOther())
        );
    }

    public List<LogEntity> listRecentByTokenId(Integer tokenId, int maxItems) {
        // Token 视角同样使用 ClickHouse 稳定排序键。
        String sql = "SELECT " + SELECT_COLUMNS
                + " FROM logs l WHERE l.token_id = ?"
                + " ORDER BY l.created_at DESC, l.request_id DESC LIMIT ?";
        List<LogEntity> logs = operations().query(sql, this::mapLog, tokenId, maxItems);
        assignDisplayIds(logs, 0);
        return logs;
    }

    public List<LogEntity> searchLogs(LogSearchCriteria criteria, int offset, int limit) {
        // 方言差异在存储层组装，业务查询服务无需感知。
        StringBuilder sql = new StringBuilder("SELECT ")
                .append(SELECT_COLUMNS)
                .append(" FROM logs l WHERE 1 = 1");
        List<Object> parameters = new ArrayList<>();
        appendSearchCriteria(sql, parameters, criteria);
        sql.append(" ORDER BY l.created_at DESC, l.request_id DESC LIMIT ? OFFSET ?");
        parameters.add(limit);
        parameters.add(offset);
        List<LogEntity> logs = operations().query(sql.toString(), this::mapLog, parameters.toArray());
        assignDisplayIds(logs, offset);
        return logs;
    }

    public long countLogs(LogSearchCriteria criteria, boolean userView) {
        // 用户视角最多统计一万条，对齐 Go 的保护上限。
        StringBuilder innerSql = new StringBuilder("SELECT 1 FROM logs l WHERE 1 = 1");
        List<Object> parameters = new ArrayList<>();
        appendSearchCriteria(innerSql, parameters, criteria);
        if (userView) {
            innerSql.append(" LIMIT 10000");
        }
        String sql = "SELECT count() FROM (" + innerSql + ") limited_logs";
        Long total = operations().queryForObject(sql, Long.class, parameters.toArray());
        return total == null ? 0L : total;
    }

    public LogStatResult sumUsageStat(LogSearchCriteria criteria, long recentSince) {
        // quota 与最近一分钟 rpm/tpm 使用两次独立聚合。
        List<Object> quotaParameters = new ArrayList<>();
        StringBuilder quotaSql = new StringBuilder(
                "SELECT COALESCE(sum(l.quota), 0) FROM logs l WHERE l.type = 2"
        );
        appendStatCriteria(quotaSql, quotaParameters, criteria);
        Long quota = operations().queryForObject(quotaSql.toString(), Long.class, quotaParameters.toArray());

        List<Object> rateParameters = new ArrayList<>();
        StringBuilder rateSql = new StringBuilder("""
                SELECT count(), COALESCE(sum(l.prompt_tokens), 0)
                    + COALESCE(sum(l.completion_tokens), 0)
                FROM logs l WHERE l.type = 2
                """);
        appendStatCriteria(rateSql, rateParameters, criteria);
        rateSql.append(" AND l.created_at >= ?");
        rateParameters.add(recentSince);
        LogStatResult statResult = operations().queryForObject(
                rateSql.toString(),
                (resultSet, rowNum) -> mapStat(resultSet, quota),
                rateParameters.toArray()
        );
        return statResult == null ? emptyStat(quota) : statResult;
    }

    public long countBefore(long targetTimestamp) {
        // mutation 前先计数，用于任务进度和响应结果。
        Long total = operations().queryForObject(
                "SELECT count() FROM logs WHERE created_at < ?",
                Long.class,
                targetTimestamp
        );
        return total == null ? 0L : total;
    }

    public int deleteBefore(long targetTimestamp) {
        long total = countBefore(targetTimestamp);
        if (total <= 0L) {
            return 0;
        }
        // ClickHouse mutation 成本高，按 Go 行为一次同步删除全部命中记录。
        operations().update(
                "ALTER TABLE logs DELETE WHERE created_at < ? SETTINGS mutations_sync = 1",
                targetTimestamp
        );
        return total > Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) total;
    }

    private void appendSearchCriteria(StringBuilder sql,
                                      List<Object> parameters,
                                      LogSearchCriteria criteria) {
        // 查询维度与 Go GetAllLogs/GetUserLogs 保持一致。
        appendEquals(sql, parameters, "l.user_id", criteria.getUserId());
        appendEquals(sql, parameters, "l.type", criteria.getLogType());
        appendLowerBound(sql, parameters, "l.created_at", criteria.getStartTimestamp());
        appendUpperBound(sql, parameters, "l.created_at", criteria.getEndTimestamp());
        appendEquals(sql, parameters, "l.model_name", criteria.getModelName());
        appendLike(sql, parameters, "l.model_name", criteria.getModelNamePattern());
        appendEquals(sql, parameters, "l.username", criteria.getUsername());
        appendLike(sql, parameters, "l.username", criteria.getUsernamePattern());
        appendEquals(sql, parameters, "l.token_name", criteria.getTokenName());
        appendEquals(sql, parameters, "l.channel_id", criteria.getChannelId());
        appendEquals(sql, parameters, "l.`group`", criteria.getLogGroup());
        appendEquals(sql, parameters, "l.request_id", criteria.getRequestId());
        appendEquals(sql, parameters, "l.upstream_request_id", criteria.getUpstreamRequestId());
    }

    private void appendStatCriteria(StringBuilder sql,
                                    List<Object> parameters,
                                    LogSearchCriteria criteria) {
        // 统计接口固定消费类型，不接收请求 ID 过滤。
        appendEquals(sql, parameters, "l.user_id", criteria.getUserId());
        appendLowerBound(sql, parameters, "l.created_at", criteria.getStartTimestamp());
        appendUpperBound(sql, parameters, "l.created_at", criteria.getEndTimestamp());
        appendEquals(sql, parameters, "l.model_name", criteria.getModelName());
        appendLike(sql, parameters, "l.model_name", criteria.getModelNamePattern());
        appendEquals(sql, parameters, "l.username", criteria.getUsername());
        appendLike(sql, parameters, "l.username", criteria.getUsernamePattern());
        appendEquals(sql, parameters, "l.token_name", criteria.getTokenName());
        appendEquals(sql, parameters, "l.channel_id", criteria.getChannelId());
        appendEquals(sql, parameters, "l.`group`", criteria.getLogGroup());
    }

    private void appendEquals(StringBuilder sql, List<Object> parameters, String column, Object value) {
        if (value == null || value instanceof String text && text.isBlank()) {
            return;
        }
        sql.append(" AND ").append(column).append(" = ?");
        parameters.add(value);
    }

    private void appendLowerBound(StringBuilder sql, List<Object> parameters, String column, Long value) {
        if (value != null && value > 0L) {
            sql.append(" AND ").append(column).append(" >= ?");
            parameters.add(value);
        }
    }

    private void appendUpperBound(StringBuilder sql, List<Object> parameters, String column, Long value) {
        if (value != null && value > 0L) {
            sql.append(" AND ").append(column).append(" <= ?");
            parameters.add(value);
        }
    }

    private void appendLike(StringBuilder sql, List<Object> parameters, String column, String pattern) {
        if (pattern == null || pattern.isBlank()) {
            return;
        }
        sql.append(" AND ").append(column).append(" LIKE ?");
        parameters.add(toClickHouseLikePattern(pattern));
    }

    String toClickHouseLikePattern(String mysqlPattern) {
        // 先还原 MySQL 的 ! 转义，再应用 ClickHouse 反斜杠转义。
        StringBuilder rawPattern = new StringBuilder(mysqlPattern.length());
        for (int index = 0; index < mysqlPattern.length(); index++) {
            char current = mysqlPattern.charAt(index);
            if (current == '!' && index + 1 < mysqlPattern.length()) {
                rawPattern.append(mysqlPattern.charAt(++index));
            } else {
                rawPattern.append(current);
            }
        }
        return rawPattern.toString().replace("\\", "\\\\").replace("_", "\\_");
    }

    private LogEntity mapLog(ResultSet resultSet, int rowNum) throws SQLException {
        // 字段映射保持与 LogEntity/MySQL Mapper 完全一致。
        LogEntity logEntity = new LogEntity();
        logEntity.setId(resultSet.getInt("id"));
        logEntity.setUserId(resultSet.getInt("user_id"));
        logEntity.setCreatedAt(resultSet.getLong("created_at"));
        logEntity.setType(resultSet.getInt("type"));
        logEntity.setContent(resultSet.getString("content"));
        logEntity.setUsername(resultSet.getString("username"));
        logEntity.setTokenName(resultSet.getString("token_name"));
        logEntity.setModelName(resultSet.getString("model_name"));
        logEntity.setQuota(resultSet.getInt("quota"));
        logEntity.setPromptTokens(resultSet.getInt("prompt_tokens"));
        logEntity.setCompletionTokens(resultSet.getInt("completion_tokens"));
        logEntity.setUseTime(resultSet.getInt("use_time"));
        logEntity.setIsStream(resultSet.getInt("is_stream") != 0);
        logEntity.setChannelId(resultSet.getInt("channel_id"));
        logEntity.setTokenId(resultSet.getInt("token_id"));
        logEntity.setLogGroup(resultSet.getString("group"));
        logEntity.setIp(resultSet.getString("ip"));
        logEntity.setRequestId(resultSet.getString("request_id"));
        logEntity.setUpstreamRequestId(resultSet.getString("upstream_request_id"));
        logEntity.setOther(resultSet.getString("other"));
        return logEntity;
    }

    private LogStatResult mapStat(ResultSet resultSet, Long quota) throws SQLException {
        LogStatResult statResult = new LogStatResult();
        statResult.setQuota(toInteger(quota));
        statResult.setRpm(toInteger(resultSet.getLong(1)));
        statResult.setTpm(toInteger(resultSet.getLong(2)));
        return statResult;
    }

    private LogStatResult emptyStat(Long quota) {
        LogStatResult statResult = new LogStatResult();
        statResult.setQuota(toInteger(quota));
        statResult.setRpm(0);
        statResult.setTpm(0);
        return statResult;
    }

    private void assignDisplayIds(List<LogEntity> logs, int offset) {
        // ClickHouse 无自增 ID，展示 ID 按分页位置合成。
        for (int index = 0; index < logs.size(); index++) {
            logs.get(index).setId(offset + index + 1);
        }
    }

    private int toInteger(Long value) {
        if (value == null) {
            return 0;
        }
        return (int) Math.max(Integer.MIN_VALUE, Math.min(Integer.MAX_VALUE, value));
    }

    private int integerValue(Integer value) {
        return value == null ? 0 : value;
    }

    private long longValue(Long value) {
        return value == null ? 0L : value;
    }

    private String textValue(String value) {
        return value == null ? "" : value;
    }

    private JdbcOperations operations() {
        return client.operations();
    }
}
