package com.tingyao.ai.newapi.domain.quota;

import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.domain.option.OptionService;
import com.tingyao.ai.newapi.infrastructure.persistence.quota.entity.QuotaDataEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.quota.repository.QuotaDataRepository;
import org.springframework.stereotype.Service;

@Service
public class QuotaDataService {

    private static final long SECONDS_PER_HOUR = 3600L;
    private static final String DATA_EXPORT_ENABLED_OPTION = "DataExportEnabled";

    private final QuotaDataRepository quotaDataRepository;
    private final QuotaDataBuffer quotaDataBuffer;
    private final OptionService optionService;

    public QuotaDataService(QuotaDataRepository quotaDataRepository,
                            QuotaDataBuffer quotaDataBuffer,
                            OptionService optionService) {
        this.quotaDataRepository = quotaDataRepository;
        this.quotaDataBuffer = quotaDataBuffer;
        this.optionService = optionService;
    }

    public void aggregate(QuotaDataAggregateRequest request) {
        validateRequest(request);
        if (request.getTokenUsed() == 0 && request.getQuota() == 0
                || !isDataExportEnabled()
                || !quotaDataRepository.isPersistenceAvailable()) {
            return;
        }

        QuotaDataEntity quotaDataEntity = new QuotaDataEntity();
        quotaDataEntity.setUserId(request.getUserId());
        quotaDataEntity.setUsername(normalizeText(request.getUsername()));
        quotaDataEntity.setModelName(normalizeText(request.getModelName()));
        quotaDataEntity.setTokenId(request.getTokenId());
        quotaDataEntity.setChannelId(request.getChannelId());
        quotaDataEntity.setNodeName(normalizeText(request.getNodeName()));
        quotaDataEntity.setUseGroup(normalizeText(request.getUseGroup()));
        quotaDataEntity.setTokenUsed(request.getTokenUsed());
        quotaDataEntity.setCount(1);
        quotaDataEntity.setQuota(request.getQuota());
        quotaDataEntity.setCreatedAt(alignToHour(request.getCreatedAt()));
        quotaDataBuffer.add(quotaDataEntity);
    }

    long alignToHour(long createdAt) {
        if (createdAt <= 0) {
            return 0L;
        }
        return createdAt - (createdAt % SECONDS_PER_HOUR);
    }

    private void validateRequest(QuotaDataAggregateRequest request) {
        if (request == null) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Quota data aggregate request is required");
        }
        if (request.getTokenUsed() < 0) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Quota data token used must not be negative");
        }
        if (request.getQuota() < 0) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Quota data quota must not be negative");
        }
    }

    private String normalizeText(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }

    private boolean isDataExportEnabled() {
        return optionService.getValue(DATA_EXPORT_ENABLED_OPTION)
                .map(Boolean::parseBoolean)
                .orElse(true);
    }
}
