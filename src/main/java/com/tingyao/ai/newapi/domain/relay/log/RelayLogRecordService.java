package com.tingyao.ai.newapi.domain.relay.log;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.common.context.RequestContextHolder;
import com.tingyao.ai.newapi.domain.billing.accounting.BillingLogMetadataAppender;
import com.tingyao.ai.newapi.domain.billing.calculation.BillingQuotaCalculator;
import com.tingyao.ai.newapi.domain.billing.calculation.BillingRatioService;
import com.tingyao.ai.newapi.domain.billing.model.BillingRatioSnapshot;
import com.tingyao.ai.newapi.domain.billing.model.TextQuotaRequest;
import com.tingyao.ai.newapi.domain.billing.calculation.ToolSurchargeService;
import com.tingyao.ai.newapi.domain.billing.calculation.TieredExpressionEvaluator;
import com.tingyao.ai.newapi.domain.relay.common.RelayContext;
import com.tingyao.ai.newapi.domain.relay.common.RelayUsageSnapshot;
import com.tingyao.ai.newapi.domain.relay.helper.RelayPromptTokenEstimator;
import com.tingyao.ai.newapi.infrastructure.persistence.log.entity.LogEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.user.entity.UserEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.log.repository.LogRepository;
import com.tingyao.ai.newapi.infrastructure.persistence.user.repository.UserRepository;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

@Service
public class RelayLogRecordService {

    private static final int LOG_TYPE_CONSUME = 2;
    private static final int LOG_TYPE_ERROR = 5;

    private final LogRepository logRepository;
    private final UserRepository userRepository;
    private final ObjectMapper objectMapper;
    private final Clock clock;
    private final BillingRatioService billingRatioService;
    private final BillingQuotaCalculator billingQuotaCalculator;
    private final RelayPromptTokenEstimator relayPromptTokenEstimator;
    private final ToolSurchargeService toolSurchargeService;
    private final TieredExpressionEvaluator tieredExpressionEvaluator;
    private final BillingLogMetadataAppender billingLogMetadataAppender;
    private final RelayParamOverrideLogMetadataAppender paramOverrideLogMetadataAppender;

    public RelayLogRecordService(LogRepository logRepository,
                                 UserRepository userRepository,
                                 ObjectMapper objectMapper,
                                 Clock clock,
                                 BillingRatioService billingRatioService,
                                 BillingQuotaCalculator billingQuotaCalculator,
                                 RelayPromptTokenEstimator relayPromptTokenEstimator,
                                 ToolSurchargeService toolSurchargeService,
                                 TieredExpressionEvaluator tieredExpressionEvaluator,
                                 BillingLogMetadataAppender billingLogMetadataAppender,
                                 RelayParamOverrideLogMetadataAppender paramOverrideLogMetadataAppender) {
        this.logRepository = logRepository;
        this.userRepository = userRepository;
        this.objectMapper = objectMapper;
        this.clock = clock;
        this.billingRatioService = billingRatioService;
        this.billingQuotaCalculator = billingQuotaCalculator;
        this.relayPromptTokenEstimator = relayPromptTokenEstimator;
        this.toolSurchargeService = toolSurchargeService;
        this.tieredExpressionEvaluator = tieredExpressionEvaluator;
        this.billingLogMetadataAppender = billingLogMetadataAppender;
        this.paramOverrideLogMetadataAppender = paramOverrideLogMetadataAppender;
    }

    public void record(RelayContext relayContext,
                       int upstreamStatus,
                       HttpHeaders headers,
                       String upstreamRequestId,
                       RelayUsageSnapshot usageSnapshot,
                       long latencyMillis,
                       boolean streamCompleted,
                       String streamFailureReason) {
        if (!logRepository.isPersistenceAvailable()) {
            return;
        }

        LogEntity logEntity = new LogEntity();
        UserEntity userEntity = userRepository.findById(relayContext.getTokenContext().getUserId()).orElse(null);
        boolean streamRequest = Boolean.TRUE.equals(relayContext.getValidatedRequest().getRequest().getStream());
        boolean relaySucceeded = isSuccessfulRelay(upstreamStatus, streamRequest, streamCompleted);

        logEntity.setUserId(relayContext.getTokenContext().getUserId());
        logEntity.setTokenId(relayContext.getTokenContext().getTokenId());
        logEntity.setModelName(relayContext.getRequestModel());
        logEntity.setUsername(userEntity == null ? null : userEntity.getUsername());
        logEntity.setTokenName(relayContext.getTokenContext().getTokenName());
        logEntity.setChannelId(relayContext.getSelectedChannel().getId());
        logEntity.setType(relaySucceeded ? LOG_TYPE_CONSUME : LOG_TYPE_ERROR);
        logEntity.setContent(buildLogContent(upstreamStatus, streamRequest, streamCompleted, streamFailureReason));
        logEntity.setQuota(calculateLogQuota(relayContext, usageSnapshot));
        logEntity.setPromptTokens(usageSnapshot == null ? 0 : usageSnapshot.getPromptTokens());
        logEntity.setCompletionTokens(usageSnapshot == null ? 0 : usageSnapshot.getCompletionTokens());
        logEntity.setUseTime(safeLatencyMillis(latencyMillis));
        logEntity.setIsStream(streamRequest);
        logEntity.setLogGroup(relayContext.getEffectiveGroup());
        logEntity.setRequestId(RequestContextHolder.getRequestId());
        logEntity.setUpstreamRequestId(normalizeUpstreamRequestId(upstreamRequestId));
        logEntity.setOther(buildOtherJson(
                relayContext,
                upstreamStatus,
                usageSnapshot,
                relaySucceeded,
                streamRequest,
                streamCompleted,
                streamFailureReason
        ));
        logEntity.setCreatedAt(Instant.now(clock).getEpochSecond());
        logRepository.insert(logEntity);
    }

    public void recordViolationFee(RelayContext relayContext, int feeQuota, long latencyMillis) {
        if (!logRepository.isPersistenceAvailable() || relayContext == null || feeQuota <= 0) {
            return;
        }
        LogEntity logEntity = new LogEntity();
        UserEntity userEntity = userRepository.findById(relayContext.getTokenContext().getUserId()).orElse(null);
        logEntity.setUserId(relayContext.getTokenContext().getUserId());
        logEntity.setTokenId(relayContext.getTokenContext().getTokenId());
        logEntity.setModelName(relayContext.getRequestModel());
        logEntity.setUsername(userEntity == null ? null : userEntity.getUsername());
        logEntity.setTokenName(relayContext.getTokenContext().getTokenName());
        logEntity.setChannelId(relayContext.getSelectedChannel().getId());
        logEntity.setType(LOG_TYPE_CONSUME);
        logEntity.setContent("Violation fee charged");
        logEntity.setQuota(feeQuota);
        logEntity.setPromptTokens(0);
        logEntity.setCompletionTokens(0);
        logEntity.setUseTime(safeLatencyMillis(latencyMillis));
        logEntity.setIsStream(Boolean.TRUE.equals(relayContext.getValidatedRequest().getRequest().getStream()));
        logEntity.setLogGroup(relayContext.getEffectiveGroup());
        logEntity.setRequestId(RequestContextHolder.getRequestId());
        logEntity.setOther(buildViolationFeeOtherJson(relayContext, feeQuota));
        logEntity.setCreatedAt(Instant.now(clock).getEpochSecond());
        logRepository.insert(logEntity);
    }

    private boolean isSuccess(int upstreamStatus) {
        return upstreamStatus >= 200 && upstreamStatus < 300;
    }

    private boolean isSuccessfulRelay(int upstreamStatus, boolean streamRequest, boolean streamCompleted) {
        if (!isSuccess(upstreamStatus)) {
            return false;
        }
        return !streamRequest || streamCompleted;
    }

    private String buildLogContent(int upstreamStatus,
                                   boolean streamRequest,
                                   boolean streamCompleted,
                                   String streamFailureReason) {
        if (isSuccessfulRelay(upstreamStatus, streamRequest, streamCompleted)) {
            return "Relay completion succeeded";
        }
        if (streamRequest && !streamCompleted) {
            if (streamFailureReason == null || streamFailureReason.isBlank()) {
                return "Relay stream terminated before completion";
            }
            return "Relay stream terminated before completion: " + streamFailureReason;
        }
        return "Relay completion failed with status " + upstreamStatus;
    }

    private String normalizeUpstreamRequestId(String upstreamRequestId) {
        if (upstreamRequestId == null || upstreamRequestId.isBlank()) {
            return null;
        }
        return upstreamRequestId.trim();
    }

    private int calculateLogQuota(RelayContext relayContext, RelayUsageSnapshot usageSnapshot) {
        if (relayContext.getBillingSession() != null && relayContext.getBillingSession().isSettled()) {
            // 复用已经结算的饱和值，避免日志阶段再次执行 Strict 转换。
            return relayContext.getBillingSession().getActualQuota();
        }
        if (usageSnapshot == null || usageSnapshot.getTotalTokens() <= 0) {
            return 0;
        }
        BillingRatioSnapshot ratioSnapshot = billingRatioService.resolve(
                relayContext.getRequestModel(),
                relayContext.getEffectiveGroup()
        );
        if (ratioSnapshot.isUsePrice()) {
            return addToolSurcharge(relayContext, ratioSnapshot, billingQuotaCalculator.calculateFeeQuota(
                    ratioSnapshot.getModelPrice(),
                    ratioSnapshot.getGroupRatio(),
                    ratioSnapshot.getQuotaPerUnit()
            ));
        }
        if (ratioSnapshot.isUseTieredExpression()) {
            try {
                return addToolSurcharge(relayContext, ratioSnapshot, calculateTieredLogQuota(relayContext, usageSnapshot, ratioSnapshot));
            } catch (RuntimeException exception) {
                return 0;
            }
        }
        int promptTokens = usageSnapshot.getPromptTokens() > 0
                ? usageSnapshot.getPromptTokens()
                : relayPromptTokenEstimator.estimate(relayContext.getValidatedRequest());
        return addToolSurcharge(relayContext, ratioSnapshot, billingQuotaCalculator.calculateTextQuota(new TextQuotaRequest(
                promptTokens,
                usageSnapshot.getCompletionTokens(),
                usageSnapshot.getCachedTokens(),
                usageSnapshot.getCacheCreationTokens(),
                usageSnapshot.getCacheCreation5mTokens(),
                usageSnapshot.getCacheCreation1hTokens(),
                usageSnapshot.getImageTokens(),
                usageSnapshot.getAudioTokens(),
                usageSnapshot.getCompletionAudioTokens(),
                usageSnapshot.getUsageSemantic(),
                ratioSnapshot.getModelRatio(),
                ratioSnapshot.getGroupRatio(),
                ratioSnapshot.getCompletionRatio(),
                ratioSnapshot.getCacheRatio(),
                ratioSnapshot.getCacheCreationRatio(),
                ratioSnapshot.getCacheCreation5mRatio(),
                ratioSnapshot.getCacheCreation1hRatio(),
                ratioSnapshot.getImageRatio(),
                ratioSnapshot.getInputAudioPricePerMillionTokens(),
                ratioSnapshot.getAudioRatio(),
                ratioSnapshot.getAudioCompletionRatio(),
                ratioSnapshot.isAudioRatioConfigured(),
                ratioSnapshot.isAudioCompletionRatioConfigured(),
                ratioSnapshot.getQuotaPerUnit(),
                usageSnapshot.getCost(),
                relayContext.getSelectedChannel().getType()
        )));
    }

    private int addToolSurcharge(RelayContext relayContext, BillingRatioSnapshot ratioSnapshot, int baseQuota) {
        int callCount = resolveWebSearchPreviewCallCount(relayContext);
        int surchargeQuota = toolSurchargeService.calculateWebSearchPreviewSurcharge(
                relayContext.getRequestModel(),
                callCount,
                ratioSnapshot.getGroupRatio(),
                ratioSnapshot.getQuotaPerUnit()
        );
        return baseQuota + surchargeQuota;
    }

    private int calculateTieredLogQuota(RelayContext relayContext,
                                        RelayUsageSnapshot usageSnapshot,
                                        BillingRatioSnapshot ratioSnapshot) {
        String expression = ratioSnapshot.getTieredExpression();
        int fallbackPromptTokens = relayPromptTokenEstimator.estimate(
                relayContext.getValidatedRequest());
        return tieredExpressionEvaluator.calculateQuota(
                expression,
                tieredExpressionEvaluator.buildTokenVariables(
                        expression,
                        usageSnapshot.toTieredTokenUsage(fallbackPromptTokens)
                ),
                ratioSnapshot.getGroupRatio(),
                ratioSnapshot.getQuotaPerUnit()
        );
    }

    private int resolveWebSearchPreviewCallCount(RelayContext relayContext) {
        if (relayContext.getRequestModel() != null && relayContext.getRequestModel().endsWith("search-preview")) {
            return 1;
        }
        if (relayContext.getValidatedRequest() != null
                && relayContext.getValidatedRequest().getRootNode() != null
                && relayContext.getValidatedRequest().getRootNode().hasNonNull("web_search_options")) {
            return 1;
        }
        return 0;
    }

    private String buildOtherJson(RelayContext relayContext,
                                  int upstreamStatus,
                                  RelayUsageSnapshot usageSnapshot,
                                  boolean relaySucceeded,
                                  boolean streamRequest,
                                  boolean streamCompleted,
                                  String streamFailureReason) {
        try {
            Map<String, Object> other = new LinkedHashMap<>();
            other.put("upstream_status", upstreamStatus);
            other.put("upstream_model", relayContext.getUpstreamModel());
            other.put("retry_index", relayContext.getRetryIndex());
            other.put("success", relaySucceeded);
            if (streamRequest) {
                other.put("stream_completed", streamCompleted);
            }
            if (usageSnapshot != null) {
                other.put("total_tokens", usageSnapshot.getTotalTokens());
            }
            if (streamFailureReason != null && !streamFailureReason.isBlank()) {
                other.put("stream_failure_reason", streamFailureReason);
            }
            // 前端按 Go 的 other.po 数组展示参数覆盖审计。
            paramOverrideLogMetadataAppender.append(other, relayContext.getParamOverrideAudit());
            billingLogMetadataAppender.append(other, relayContext.getBillingSession());
            return objectMapper.writeValueAsString(other);
        } catch (Exception exception) {
            return null;
        }
    }

    private String buildViolationFeeOtherJson(RelayContext relayContext, int feeQuota) {
        try {
            Map<String, Object> other = new LinkedHashMap<>();
            other.put("violation_fee", true);
            other.put("fee_quota", feeQuota);
            other.put("upstream_model", relayContext.getUpstreamModel());
            other.put("channel_id", relayContext.getSelectedChannel().getId());
            return objectMapper.writeValueAsString(other);
        } catch (Exception exception) {
            return null;
        }
    }

    private int safeLatencyMillis(long latencyMillis) {
        if (latencyMillis <= 0) {
            return 0;
        }
        if (latencyMillis > Integer.MAX_VALUE) {
            return Integer.MAX_VALUE;
        }
        return (int) latencyMillis;
    }
}
