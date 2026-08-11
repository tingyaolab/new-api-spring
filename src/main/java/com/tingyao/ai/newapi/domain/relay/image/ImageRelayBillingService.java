package com.tingyao.ai.newapi.domain.relay.image;

import com.tingyao.ai.newapi.common.context.RequestContextHolder;
import com.tingyao.ai.newapi.domain.billing.accounting.BillingSession;
import com.tingyao.ai.newapi.domain.billing.accounting.BillingSessionService;
import com.tingyao.ai.newapi.domain.billing.calculation.BillingQuotaCalculator;
import com.tingyao.ai.newapi.domain.billing.calculation.TieredExpressionEvaluator;
import com.tingyao.ai.newapi.domain.billing.model.BillingReserveRequest;
import com.tingyao.ai.newapi.domain.billing.model.TextQuotaRequest;
import com.tingyao.ai.newapi.domain.billing.model.QuotaCalculationResult;
import com.tingyao.ai.newapi.domain.billing.model.QuotaClamp;
import com.tingyao.ai.newapi.domain.billing.model.TieredExpressionOutcome;
import com.tingyao.ai.newapi.domain.billing.model.TieredRequestInput;
import com.tingyao.ai.newapi.domain.billing.model.TieredTokenUsage;
import com.tingyao.ai.newapi.domain.channel.ChannelConstants;
import com.tingyao.ai.newapi.domain.relay.common.RelayUsageSnapshot;
import com.tingyao.ai.newapi.domain.relay.image.model.ImageRelayContext;
import com.tingyao.ai.newapi.domain.relay.image.model.ImageRelayUsageSnapshot;
import java.math.BigDecimal;
import org.springframework.stereotype.Service;

/** 管理同步生图的预扣、结算与退款。 */
@Service
public class ImageRelayBillingService {

    private static final int MIN_PRE_CONSUMED_TOKENS = 1;
    private static final int MAX_IMAGE_COUNT = 128;

    private final BillingSessionService billingSessionService;
    private final BillingQuotaCalculator billingQuotaCalculator;
    private final TieredExpressionEvaluator tieredExpressionEvaluator;

    public ImageRelayBillingService(BillingSessionService billingSessionService,
                                    BillingQuotaCalculator billingQuotaCalculator,
                                    TieredExpressionEvaluator tieredExpressionEvaluator) {
        this.billingSessionService = billingSessionService;
        this.billingQuotaCalculator = billingQuotaCalculator;
        this.tieredExpressionEvaluator = tieredExpressionEvaluator;
    }

    public BillingSession reserve(ImageRelayContext imageRelayContext) {
        // 固定价格模型需要在上游调用前按请求 n 预扣。
        return billingSessionService.reserve(new BillingReserveRequest(
                RequestContextHolder.getRequestId(),
                imageRelayContext.getTokenContext().getUserId(),
                imageRelayContext.getTokenContext().getTokenId(),
                imageRelayContext.getRequestModel(),
                imageRelayContext.getEffectiveGroup(),
                imageRelayContext.getSelectedChannel().getType(),
                0,
                MIN_PRE_CONSUMED_TOKENS,
                0,
                BigDecimal.valueOf(imageRelayContext.getValidatedRequest().getRequest().getN()),
                buildTieredRequestInput(imageRelayContext)
        ));
    }

    private TieredRequestInput buildTieredRequestInput(ImageRelayContext imageRelayContext) {
        byte[] rawRequestBody = imageRelayContext.getValidatedRequest().getRawRequestBody();
        if (rawRequestBody != null && rawRequestBody.length > 0) {
            return new TieredRequestInput(
                    imageRelayContext.getValidatedRequest().getRequestHeaders(), rawRequestBody);
        }
        return new TieredRequestInput(
                imageRelayContext.getValidatedRequest().getRequestHeaders(),
                imageRelayContext.getValidatedRequest().getRootNode());
    }

    public int settle(BillingSession billingSession,
                      ImageRelayContext imageRelayContext,
                      ImageRelayUsageSnapshot usageSnapshot) {
        QuotaCalculationResult calculation = resolveActualQuota(billingSession, imageRelayContext, usageSnapshot);
        int actualQuota = calculation.getQuota();
        billingSession.noteQuotaClamp(calculation.getClamp());
        billingSessionService.settle(billingSession, actualQuota);
        return actualQuota;
    }

    public void refund(BillingSession billingSession) {
        billingSessionService.refund(billingSession);
    }

    private QuotaCalculationResult resolveActualQuota(BillingSession billingSession,
                                                      ImageRelayContext imageRelayContext,
                                                      ImageRelayUsageSnapshot usageSnapshot) {
        RelayUsageSnapshot tokenUsage = usageSnapshot == null
                ? new RelayUsageSnapshot(1, 0, 1) : usageSnapshot.getTokenUsage();
        if (billingSession.getSnapshot().isUsePrice()) {
            // OpenAI 按实际 data 数修正 n；Vertex 保留请求数量。
            int imageCount = resolveFixedPriceImageCount(imageRelayContext, usageSnapshot);
            BigDecimal totalPrice = billingSession.getSnapshot().getModelPrice()
                    .multiply(BigDecimal.valueOf(imageCount));
            return addToolSurcharge(billingSession, billingQuotaCalculator.calculateFeeQuotaChecked(
                    totalPrice,
                    billingSession.getSnapshot().getGroupRatio(),
                    billingSession.getSnapshot().getQuotaPerUnit()
            ));
        }
        if (billingSession.getSnapshot().isUseTieredExpression()) {
            try {
                return addToolSurcharge(billingSession, calculateTieredQuota(billingSession, tokenUsage));
            } catch (RuntimeException exception) {
                // 阶梯表达式异常时保留已预扣额度，避免产生负差额。
                return addToolSurcharge(billingSession, result(billingSession.getSnapshot().getReservedQuota()));
            }
        }
        return addToolSurcharge(billingSession, billingQuotaCalculator.calculateTextQuotaChecked(new TextQuotaRequest(
                tokenUsage.getPromptTokens(),
                tokenUsage.getCompletionTokens(),
                tokenUsage.getCachedTokens(),
                tokenUsage.getCacheCreationTokens(),
                0,
                0,
                tokenUsage.getImageTokens(),
                tokenUsage.getAudioTokens(),
                0,
                tokenUsage.getUsageSemantic(),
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
                tokenUsage.getCost(),
                billingSession.getSnapshot().getChannelType()
        )));
    }

    private int resolveFixedPriceImageCount(ImageRelayContext imageRelayContext,
                                            ImageRelayUsageSnapshot usageSnapshot) {
        int requestedCount = imageRelayContext.getValidatedRequest().getRequest().getN();
        Integer channelType = imageRelayContext.getSelectedChannel().getType();
        boolean adjustByGeneratedImageCount = Integer.valueOf(ChannelConstants.TYPE_OPENAI).equals(channelType)
                || Integer.valueOf(ChannelConstants.TYPE_AZURE).equals(channelType)
                || Integer.valueOf(ChannelConstants.TYPE_ALI).equals(channelType)
                || Integer.valueOf(ChannelConstants.TYPE_VOLC_ENGINE).equals(channelType);
        if (!adjustByGeneratedImageCount || usageSnapshot == null) {
            return requestedCount;
        }
        int generatedCount = usageSnapshot.getGeneratedImageCount();
        return generatedCount > 0 && generatedCount <= MAX_IMAGE_COUNT ? generatedCount : requestedCount;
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
                                                        RelayUsageSnapshot tokenUsage) {
        String expression = billingSession.getSnapshot().getTieredExpression();
        TieredTokenUsage usage = tokenUsage.toTieredTokenUsage(1);
        TieredExpressionOutcome outcome = tieredExpressionEvaluator.calculateQuotaValue(
                expression,
                tieredExpressionEvaluator.buildTokenVariables(expression, usage),
                billingSession.getSnapshot().getGroupRatio(),
                billingSession.getSnapshot().getQuotaPerUnit(),
                billingSession.getTieredRequestInput()
        );
        billingSession.noteMatchedTier(outcome.getMatchedTier());
        return billingQuotaCalculator.quotaFromDecimalChecked(outcome.getValue());
    }

    private QuotaCalculationResult result(int quota) {
        return new QuotaCalculationResult(quota, null);
    }
}
