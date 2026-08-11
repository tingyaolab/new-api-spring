package com.tingyao.ai.newapi.domain.quota;

import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.infrastructure.persistence.quota.entity.QuotaDataEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.quota.projection.FlowQuotaDataRow;
import com.tingyao.ai.newapi.infrastructure.persistence.quota.repository.QuotaDataRepository;
import com.tingyao.ai.newapi.support.auth.AuthConstants;
import com.tingyao.ai.newapi.web.dto.log.FlowQuotaDataView;
import com.tingyao.ai.newapi.web.dto.log.QuotaDataView;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class QuotaDataQueryService {

    private static final int MAX_RECENT_ITEMS = 1000;
    // Go 自查限制 30 天
    private static final long MAX_SELF_QUERY_SECONDS = 2_592_000L;

    private final QuotaDataRepository quotaDataRepository;

    public QuotaDataQueryService(QuotaDataRepository quotaDataRepository) {
        this.quotaDataRepository = quotaDataRepository;
    }

    public List<QuotaDataView> listRecentByTokenId(Integer tokenId) {
        ensurePersistenceAvailable();
        if (tokenId == null || tokenId <= 0) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED, "Invalid token");
        }

        return quotaDataRepository.listRecentByTokenId(tokenId, MAX_RECENT_ITEMS)
                .stream()
                .map(this::toQuotaDataView)
                .toList();
    }

    public List<QuotaDataView> listSelfQuotaData(Integer userId, Long startTimestamp, Long endTimestamp) {
        ensurePersistenceAvailable();
        if (userId == null || userId <= 0) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED, "Authentication required");
        }
        // 普通自查仅限制有效时间
        validateSelfQueryRange(startTimestamp, endTimestamp);

        return quotaDataRepository.listQuotaDataByUserId(userId, timestampOrZero(startTimestamp), timestampOrZero(endTimestamp))
                .stream()
                .map(this::toQuotaDataView)
                .toList();
    }

    public List<QuotaDataView> listAllQuotaData(Long startTimestamp, Long endTimestamp, String username) {
        ensurePersistenceAvailable();
        // Go 缺省时间按 0 查询
        return quotaDataRepository.listAllQuotaDates(
                        timestampOrZero(startTimestamp),
                        timestampOrZero(endTimestamp),
                        normalizeText(username))
                .stream()
                .map(this::toQuotaDataView)
                .toList();
    }

    public List<QuotaDataView> listQuotaDataGroupByUser(Long startTimestamp, Long endTimestamp) {
        ensurePersistenceAvailable();
        // 用户维度不接收过滤名
        return quotaDataRepository.listQuotaDataGroupByUser(timestampOrZero(startTimestamp), timestampOrZero(endTimestamp))
                .stream()
                .map(this::toQuotaDataView)
                .toList();
    }

    public List<FlowQuotaDataView> listFlowQuotaData(Long startTimestamp,
                                                     Long endTimestamp,
                                                     String username,
                                                     Integer userId,
                                                     Integer role) {
        ensurePersistenceAvailable();
        validateFlowTimeRange(startTimestamp, endTimestamp);
        List<FlowQuotaDataRow> rows;
        // Flow 维度随角色收敛
        if (role != null && role >= AuthConstants.ROLE_ROOT_USER) {
            rows = quotaDataRepository.listRootFlowQuotaData(startTimestamp, endTimestamp, normalizeText(username));
        } else if (role != null && role >= AuthConstants.ROLE_ADMIN_USER) {
            rows = quotaDataRepository.listAdminFlowQuotaData(startTimestamp, endTimestamp, normalizeText(username));
        } else {
            rows = quotaDataRepository.listSelfFlowQuotaData(startTimestamp, endTimestamp, userId);
        }
        return rows.stream().map(this::toFlowQuotaDataView).toList();
    }

    public List<FlowQuotaDataView> listSelfFlowQuotaData(Integer userId, Long startTimestamp, Long endTimestamp) {
        if (userId == null || userId <= 0) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED, "Authentication required");
        }
        // 自查 flow 先按 Go 校验
        validateFlowTimeRange(startTimestamp, endTimestamp);
        validateSelfQueryRange(startTimestamp, endTimestamp);
        return listFlowQuotaData(startTimestamp, endTimestamp, "", userId, AuthConstants.ROLE_COMMON_USER);
    }

    private void validateSelfQueryRange(Long startTimestamp, Long endTimestamp) {
        if (startTimestamp == null || endTimestamp == null) {
            return;
        }
        // Go 对无效普通时间不报错
        if (startTimestamp <= 0 || endTimestamp <= 0) {
            return;
        }
        if (endTimestamp - startTimestamp > MAX_SELF_QUERY_SECONDS) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "时间跨度不能超过 1 个月");
        }
    }

    private void validateFlowTimeRange(Long startTimestamp, Long endTimestamp) {
        // Flow 接口要求显式时间
        if (startTimestamp == null || startTimestamp <= 0) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "invalid start_timestamp");
        }
        if (endTimestamp == null || endTimestamp <= 0) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "invalid end_timestamp");
        }
        if (endTimestamp < startTimestamp) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "invalid time range");
        }
    }

    private QuotaDataView toQuotaDataView(QuotaDataEntity quotaDataEntity) {
        return new QuotaDataView(
                quotaDataEntity.getId(),
                quotaDataEntity.getUserId(),
                quotaDataEntity.getUsername(),
                quotaDataEntity.getModelName(),
                quotaDataEntity.getTokenId(),
                quotaDataEntity.getChannelId(),
                quotaDataEntity.getNodeName(),
                quotaDataEntity.getUseGroup(),
                quotaDataEntity.getTokenUsed(),
                quotaDataEntity.getCount(),
                quotaDataEntity.getQuota(),
                quotaDataEntity.getCreatedAt()
        );
    }

    private FlowQuotaDataView toFlowQuotaDataView(FlowQuotaDataRow row) {
        // SQL 空值对齐 Go 零值
        return new FlowQuotaDataView(
                numberOrZero(row.getUserId()),
                textOrEmpty(row.getUsername()),
                textOrEmpty(row.getNodeName()),
                numberOrZero(row.getTokenId()),
                textOrEmpty(row.getTokenName()),
                textOrEmpty(row.getUseGroup()),
                numberOrZero(row.getChannelId()),
                textOrEmpty(row.getChannelName()),
                textOrEmpty(row.getModelName()),
                numberOrZero(row.getTokenUsed()),
                numberOrZero(row.getCount()),
                numberOrZero(row.getQuota())
        );
    }

    private long timestampOrZero(Long timestamp) {
        // 保留 Go 零值语义
        return timestamp == null ? 0L : timestamp;
    }

    private String normalizeText(String value) {
        if (value == null) {
            return "";
        }
        String trimmedValue = value.trim();
        return trimmedValue.isEmpty() ? "" : trimmedValue;
    }

    private Integer numberOrZero(Integer value) {
        return value == null ? 0 : value;
    }

    private String textOrEmpty(String value) {
        return value == null ? "" : value;
    }

    private void ensurePersistenceAvailable() {
        if (!quotaDataRepository.isPersistenceAvailable()) {
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "Quota data persistence is not available");
        }
    }
}
