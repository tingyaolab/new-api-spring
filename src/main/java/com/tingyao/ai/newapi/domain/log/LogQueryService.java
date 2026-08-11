package com.tingyao.ai.newapi.domain.log;

import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.domain.model.MetadataPageResult;
import com.tingyao.ai.newapi.infrastructure.persistence.log.repository.LogRepository;
import com.tingyao.ai.newapi.web.dto.log.UsageLogView;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.List;

@Service
public class LogQueryService {

    private static final int DEFAULT_PAGE_SIZE = 20;
    private static final int MAX_PAGE_SIZE = 100;
    private static final int RPM_TPM_WINDOW_SECONDS = 60;

    private final LogRepository logRepository;
    private final UsageLogViewConverter usageLogViewConverter;

    public LogQueryService(LogRepository logRepository,
                           UsageLogViewConverter usageLogViewConverter) {
        this.logRepository = logRepository;
        this.usageLogViewConverter = usageLogViewConverter;
    }

    public MetadataPageResult<UsageLogView> listAdminLogs(LogSearchRequest request) {
        ensurePersistenceAvailable();
        // 管理端保留渠道名称和 admin_info
        LogSearchCriteria criteria = buildCriteria(request, null, null);
        int page = normalizePage(request.getPage());
        int pageSize = normalizePageSize(request.getPageSize());
        long total = logRepository.countLogs(criteria, false);
        List<UsageLogView> items = logRepository.searchLogs(criteria, offset(page, pageSize), pageSize, true, false)
                .stream()
                .map(usageLogViewConverter::toAdminView)
                .toList();
        return new MetadataPageResult<>(items, total, page, pageSize);
    }

    public MetadataPageResult<UsageLogView> listUserLogs(Integer userId, LogSearchRequest request) {
        ensurePersistenceAvailable();
        // 用户端只能按认证用户 ID 查询
        LogSearchCriteria criteria = buildCriteria(request, userId, null);
        int page = normalizePage(request.getPage());
        int pageSize = normalizePageSize(request.getPageSize());
        long total = logRepository.countLogs(criteria, true);
        List<UsageLogView> items = logRepository.searchLogs(criteria, offset(page, pageSize), pageSize, false, true)
                .stream()
                .map(usageLogViewConverter::toUserView)
                .toList();
        return new MetadataPageResult<>(items, total, page, pageSize);
    }

    public LogStatResult getAdminStat(LogSearchRequest request) {
        ensurePersistenceAvailable();
        // Go 统计接口忽略 type 入参，SQL 中固定消费日志
        LogSearchCriteria criteria = buildCriteria(request, null, null);
        return normalizeStat(logRepository.sumUsageStat(criteria, recentSince()));
    }

    public LogStatResult getUserStat(String username, LogSearchRequest request) {
        ensurePersistenceAvailable();
        if (normalizeText(username) == null) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED, "Authentication username is required");
        }
        // Go 自身统计按 username 过滤，而不是按 query 参数
        LogSearchCriteria criteria = buildCriteria(request, null, username);
        return normalizeStat(logRepository.sumUsageStat(criteria, recentSince()));
    }

    private LogSearchCriteria buildCriteria(LogSearchRequest request, Integer userId, String forcedUsername) {
        // 空值和 0 在 Go 中都表示不过滤
        LogSearchCriteria criteria = new LogSearchCriteria();
        criteria.setUserId(normalizePositive(userId));
        criteria.setLogType(normalizePositive(request.getLogType()));
        criteria.setStartTimestamp(normalizePositiveLong(request.getStartTimestamp()));
        criteria.setEndTimestamp(normalizePositiveLong(request.getEndTimestamp()));
        applyTextFilter(criteria, request.getModelName(), "model");
        applyUsernameFilter(criteria, forcedUsername == null ? request.getUsername() : forcedUsername);
        criteria.setTokenName(normalizeText(request.getTokenName()));
        criteria.setChannelId(normalizePositive(request.getChannelId()));
        criteria.setLogGroup(normalizeText(request.getLogGroup()));
        criteria.setRequestId(normalizeText(request.getRequestId()));
        criteria.setUpstreamRequestId(normalizeText(request.getUpstreamRequestId()));
        return criteria;
    }

    private void applyTextFilter(LogSearchCriteria criteria, String value, String fieldName) {
        String normalizedValue = normalizeText(value);
        if (normalizedValue == null) {
            return;
        }
        if (normalizedValue.contains("%")) {
            criteria.setModelNamePattern(sanitizeLikePattern(normalizedValue, fieldName));
            return;
        }
        criteria.setModelName(normalizedValue);
    }

    private void applyUsernameFilter(LogSearchCriteria criteria, String value) {
        String normalizedValue = normalizeText(value);
        if (normalizedValue == null) {
            return;
        }
        if (normalizedValue.contains("%")) {
            criteria.setUsernamePattern(sanitizeLikePattern(normalizedValue, "username"));
            return;
        }
        criteria.setUsername(normalizedValue);
    }

    private String sanitizeLikePattern(String value, String fieldName) {
        // 对齐 Go：! 和 _ 先转义，% 作为受限通配符保留
        String pattern = value.replace("!", "!!").replace("_", "!_");
        if (pattern.contains("%%")) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, fieldName + " pattern cannot contain consecutive percent wildcards");
        }
        int wildcardCount = countPercent(pattern);
        if (wildcardCount > 2) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, fieldName + " pattern can contain at most two percent wildcards");
        }
        String keyword = pattern.replace("%", "");
        if (wildcardCount > 0 && keyword.length() < 2) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, fieldName + " fuzzy keyword must contain at least two characters");
        }
        return pattern;
    }

    private int countPercent(String value) {
        int count = 0;
        for (int index = 0; index < value.length(); index++) {
            if (value.charAt(index) == '%') {
                count++;
            }
        }
        return count;
    }

    private LogStatResult normalizeStat(LogStatResult statResult) {
        // MyBatis 空聚合结果要补成 Go 返回的 0
        if (statResult == null) {
            return new LogStatResult();
        }
        if (statResult.getQuota() == null) {
            statResult.setQuota(0);
        }
        if (statResult.getRpm() == null) {
            statResult.setRpm(0);
        }
        if (statResult.getTpm() == null) {
            statResult.setTpm(0);
        }
        return statResult;
    }

    private long recentSince() {
        // rpm/tpm 只看最近 60 秒
        return Instant.now().getEpochSecond() - RPM_TPM_WINDOW_SECONDS;
    }

    private int normalizePage(Integer page) {
        int normalizedPage = page == null ? 1 : page;
        if (normalizedPage < 1) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "page must be greater than zero");
        }
        return normalizedPage;
    }

    private int normalizePageSize(Integer pageSize) {
        int normalizedPageSize = pageSize == null || pageSize <= 0 ? DEFAULT_PAGE_SIZE : pageSize;
        return Math.min(normalizedPageSize, MAX_PAGE_SIZE);
    }

    private int offset(int page, int pageSize) {
        return (page - 1) * pageSize;
    }

    private Integer normalizePositive(Integer value) {
        return value == null || value <= 0 ? null : value;
    }

    private Long normalizePositiveLong(Long value) {
        return value == null || value <= 0 ? null : value;
    }

    private String normalizeText(String value) {
        if (value == null) {
            return null;
        }
        String trimmedValue = value.trim();
        return trimmedValue.isEmpty() ? null : trimmedValue;
    }

    private void ensurePersistenceAvailable() {
        if (!logRepository.isPersistenceAvailable()) {
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "Log persistence is not available");
        }
    }
}
