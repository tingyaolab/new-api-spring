package com.tingyao.ai.newapi.domain.relay.service;

import com.tingyao.ai.newapi.common.context.RequestContextHolder;
import com.tingyao.ai.newapi.common.context.TokenContext;
import com.tingyao.ai.newapi.domain.billing.model.BillingReserveRequest;
import com.tingyao.ai.newapi.domain.billing.accounting.BillingSession;
import com.tingyao.ai.newapi.domain.billing.calculation.BillingQuotaCalculator;
import com.tingyao.ai.newapi.domain.billing.accounting.BillingSessionService;
import com.tingyao.ai.newapi.domain.billing.calculation.TieredExpressionEvaluator;
import com.tingyao.ai.newapi.domain.billing.model.TextQuotaRequest;
import com.tingyao.ai.newapi.domain.billing.model.QuotaCalculationResult;
import com.tingyao.ai.newapi.domain.billing.model.QuotaClamp;
import com.tingyao.ai.newapi.domain.billing.model.TieredRequestInput;
import com.tingyao.ai.newapi.domain.billing.model.TieredExpressionOutcome;
import java.math.BigDecimal;
import com.tingyao.ai.newapi.domain.relay.common.RelayContext;
import com.tingyao.ai.newapi.domain.relay.common.RelayUsageSnapshot;
import com.tingyao.ai.newapi.domain.relay.helper.RelayPromptTokenEstimator;
import com.tingyao.ai.newapi.web.dto.relay.RelayChatCompletionRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

@Service
public class RelayBillingService {

    private static final Logger log = LoggerFactory.getLogger(RelayBillingService.class);

    private final BillingSessionService billingSessionService;
    private final BillingQuotaCalculator billingQuotaCalculator;
    private final RelayPromptTokenEstimator relayPromptTokenEstimator;
    private final TieredExpressionEvaluator tieredExpressionEvaluator;

    public RelayBillingService(BillingSessionService billingSessionService,
                               BillingQuotaCalculator billingQuotaCalculator,
                               RelayPromptTokenEstimator relayPromptTokenEstimator,
                               TieredExpressionEvaluator tieredExpressionEvaluator) {
        this.billingSessionService = billingSessionService;
        this.billingQuotaCalculator = billingQuotaCalculator;
        this.relayPromptTokenEstimator = relayPromptTokenEstimator;
        this.tieredExpressionEvaluator = tieredExpressionEvaluator;
    }

    public BillingSession reserve(RelayContext relayContext) {
        TokenContext tokenContext = relayContext.getTokenContext();
        RelayChatCompletionRequest request = relayContext.getValidatedRequest().getRequest();
        BillingReserveRequest reserveRequest = new BillingReserveRequest(
                RequestContextHolder.getRequestId(),
                tokenContext.getUserId(),
                tokenContext.getTokenId(),
                relayContext.getRequestModel(),
                relayContext.getEffectiveGroup(),
                relayContext.getSelectedChannel().getType(),
                resolveWebSearchPreviewCallCount(relayContext),
                relayPromptTokenEstimator.estimate(relayContext.getValidatedRequest()),
                resolveMaxTokens(request),
                BigDecimal.ONE,
                buildTieredRequestInput(relayContext)
        );
        return billingSessionService.reserve(reserveRequest);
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

    public int settle(BillingSession billingSession, RelayUsageSnapshot usageSnapshot) {
        QuotaCalculationResult calculation = resolveActualQuota(billingSession, usageSnapshot);
        int actualQuota = calculation.getQuota();
        billingSession.noteQuotaClamp(calculation.getClamp());
        billingSessionService.settle(billingSession, actualQuota);
        return actualQuota;
    }

    public void refund(BillingSession billingSession) {
        try {
            billingSessionService.refund(billingSession);
        } catch (Exception exception) {
            log.error(
                    "Relay billing refund failed, userId={}, tokenId={}",
                    billingSession.getUserId(),
                    billingSession.getTokenId(),
                    exception
            );
            throw exception;
        }
    }

    private int resolveMaxTokens(RelayChatCompletionRequest request) {
        if (request.getMaxCompletionTokens() != null) {
            return request.getMaxCompletionTokens();
        }
        if (request.getMaxTokens() != null) {
            return request.getMaxTokens();
        }
        return 0;
    }

    private QuotaCalculationResult resolveActualQuota(BillingSession billingSession, RelayUsageSnapshot usageSnapshot) {
        if (billingSession.getSnapshot().isUsePrice()) {
            return addToolSurcharge(billingSession, billingQuotaCalculator.calculateFeeQuotaChecked(
                    billingSession.getSnapshot().getModelPrice(),
                    billingSession.getSnapshot().getGroupRatio(),
                    billingSession.getSnapshot().getQuotaPerUnit()
            ));
        }
        if (usageSnapshot == null) {
            // 对齐 Go：缺失 usage 时至少保留请求阶段的输入估算。
            int promptTokens = billingSession.getSnapshot().getPromptTokens();
            usageSnapshot = new RelayUsageSnapshot(promptTokens, 0, promptTokens);
        }
        if (billingSession.getSnapshot().isUseTieredExpression()) {
            try {
                return addToolSurcharge(billingSession, calculateTieredQuota(billingSession, usageSnapshot));
            } catch (RuntimeException exception) {
                return addToolSurcharge(billingSession, result(billingSession.getSnapshot().getReservedQuota()));
            }
        }
        int promptTokens = usageSnapshot.getPromptTokens() > 0
                ? usageSnapshot.getPromptTokens()
                : billingSession.getSnapshot().getPromptTokens();
        return addToolSurcharge(billingSession, billingQuotaCalculator.calculateTextQuotaChecked(new TextQuotaRequest(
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
                billingSession.getSnapshot().getModelRatio(),
                billingSession.getSnapshot().getGroupRatio(),
                billingSession.getSnapshot().getCompletionRatio(),
                billingSession.getSnapshot().getCacheRatio(),
                billingSession.getSnapshot().getCacheCreationRatio(),
                billingSession.getSnapshot().getCacheCreation5mRatio(),
                billingSession.getSnapshot().getCacheCreation1hRatio(),
                billingSession.getSnapshot().getImageRatio(),
                billingSession.getSnapshot().getInputAudioPricePerMillionTokens(),
                billingSession.getSnapshot().getAudioRatio(),
                billingSession.getSnapshot().getAudioCompletionRatio(),
                billingSession.getSnapshot().isAudioRatioConfigured(),
                billingSession.getSnapshot().isAudioCompletionRatioConfigured(),
                billingSession.getSnapshot().getQuotaPerUnit(),
                usageSnapshot.getCost(),
                billingSession.getSnapshot().getChannelType()
        )));
    }

    private QuotaCalculationResult addToolSurcharge(BillingSession billingSession,
                                                    QuotaCalculationResult baseCalculation) {
        if (billingSession.getSnapshot().getToolCallSurchargeQuota() == 0) {
            return baseCalculation;
        }
        QuotaCalculationResult total = billingQuotaCalculator.addQuotaChecked(
                baseCalculation.getQuota(), billingSession.getSnapshot().getToolCallSurchargeQuota());
        QuotaClamp clamp = baseCalculation.getClamp() == null ? total.getClamp() : baseCalculation.getClamp();
        return new QuotaCalculationResult(total.getQuota(), clamp);
    }

    private QuotaCalculationResult calculateTieredQuota(BillingSession billingSession,
                                                        RelayUsageSnapshot usageSnapshot) {
        String expression = billingSession.getSnapshot().getTieredExpression();
        TieredExpressionOutcome outcome = tieredExpressionEvaluator.calculateQuotaValue(
                expression,
                tieredExpressionEvaluator.buildTokenVariables(
                        expression,
                        usageSnapshot.toTieredTokenUsage(billingSession.getSnapshot().getPromptTokens())
                ),
                billingSession.getSnapshot().getGroupRatio(),
                billingSession.getSnapshot().getQuotaPerUnit(),
                billingSession.getTieredRequestInput()
        );
        billingSession.noteMatchedTier(outcome.getMatchedTier());
        return billingQuotaCalculator.quotaFromDecimalChecked(outcome.getValue());
    }

    private TieredRequestInput buildTieredRequestInput(RelayContext relayContext) {
        byte[] rawRequestBody = relayContext.getValidatedRequest().getRawRequestBody();
        if (rawRequestBody != null && rawRequestBody.length > 0) {
            return new TieredRequestInput(
                    relayContext.getValidatedRequest().getRequestHeaders(), rawRequestBody);
        }
        return new TieredRequestInput(
                relayContext.getValidatedRequest().getRequestHeaders(),
                relayContext.getValidatedRequest().getRootNode());
    }

    private QuotaCalculationResult result(int quota) {
        return new QuotaCalculationResult(quota, null);
    }
}
