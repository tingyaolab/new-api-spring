package com.tingyao.ai.newapi.domain.relay.audio;

import com.tingyao.ai.newapi.common.context.RequestContextHolder;
import com.tingyao.ai.newapi.common.context.TokenContext;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.common.error.I18nBusinessException;
import com.tingyao.ai.newapi.domain.billing.accounting.BillingSession;
import com.tingyao.ai.newapi.domain.billing.accounting.BillingSessionService;
import com.tingyao.ai.newapi.domain.billing.calculation.BillingQuotaCalculator;
import com.tingyao.ai.newapi.domain.billing.calculation.TieredExpressionEvaluator;
import com.tingyao.ai.newapi.domain.billing.model.AudioQuotaRequest;
import com.tingyao.ai.newapi.domain.billing.model.BillingReserveRequest;
import com.tingyao.ai.newapi.domain.billing.model.QuotaCalculationResult;
import com.tingyao.ai.newapi.domain.billing.model.QuotaClamp;
import com.tingyao.ai.newapi.domain.billing.model.TieredExpressionOutcome;
import com.tingyao.ai.newapi.domain.billing.model.TieredRequestInput;
import com.tingyao.ai.newapi.domain.billing.model.TieredTokenUsage;
import com.tingyao.ai.newapi.domain.relay.audio.model.AudioRelayContext;
import com.tingyao.ai.newapi.domain.relay.audio.model.AudioRelayUsageSnapshot;
import com.tingyao.ai.newapi.support.i18n.constant.I18nMessageKeys;
import java.math.BigDecimal;
import org.springframework.stereotype.Service;
@Service
public class AudioRelayBillingService {

    private static final int MIN_PRE_CONSUMED_TOKENS = 1;

    private final BillingSessionService billingSessionService;
    private final BillingQuotaCalculator billingQuotaCalculator;
    private final TieredExpressionEvaluator tieredExpressionEvaluator;

    public AudioRelayBillingService(BillingSessionService billingSessionService,
                                    BillingQuotaCalculator billingQuotaCalculator,
                                    TieredExpressionEvaluator tieredExpressionEvaluator) {
        this.billingSessionService = billingSessionService;
        this.billingQuotaCalculator = billingQuotaCalculator;
        this.tieredExpressionEvaluator = tieredExpressionEvaluator;
    }

    public BillingSession reserve(AudioRelayContext audioRelayContext, AudioRelayUsageSnapshot requestUsageSnapshot) {
        int promptTokens = resolveReservedPromptTokens(requestUsageSnapshot);
        TieredRequestInput tieredRequestInput = buildTieredRequestInput(audioRelayContext);
        return billingSessionService.reserve(new BillingReserveRequest(
                RequestContextHolder.getRequestId(),
                audioRelayContext.getTokenContext().getUserId(),
                audioRelayContext.getTokenContext().getTokenId(),
                audioRelayContext.getRequestModel(),
                audioRelayContext.getEffectiveGroup(),
                audioRelayContext.getSelectedChannel().getType(),
                0,
                promptTokens,
                0,
                BigDecimal.ONE,
                tieredRequestInput
        ));
    }

    private TieredRequestInput buildTieredRequestInput(AudioRelayContext audioRelayContext) {
        byte[] rawRequestBody = audioRelayContext.getValidatedRequest().getRawRequestBody();
        if (rawRequestBody.length > 0) {
            return new TieredRequestInput(
                    audioRelayContext.getValidatedRequest().getRequestHeaders(), rawRequestBody);
        }
        return TieredRequestInput.fromJsonText(
                audioRelayContext.getValidatedRequest().getRequestHeaders(),
                audioRelayContext.getValidatedRequest().getJsonBody());
    }

    public BillingSession reserve(AudioRelayContext audioRelayContext) {
        return reserve(audioRelayContext, null);
    }

    /** 为异步实时会话创建独立的音频分段预扣。 */
    public BillingSession reserve(String requestId, TokenContext tokenContext, String requestModel,
                                  String effectiveGroup, Integer channelType) {
        return billingSessionService.reserve(new BillingReserveRequest(
                requestId,
                tokenContext.getUserId(),
                tokenContext.getTokenId(),
                requestModel,
                effectiveGroup,
                channelType,
                MIN_PRE_CONSUMED_TOKENS,
                0
        ));
    }

    public int settle(BillingSession billingSession, AudioRelayUsageSnapshot usageSnapshot) {
        return settle(billingSession, usageSnapshot, true);
    }

    /** Realtime 对齐 Go PostWssConsumeQuota，仅向阶梯表达式暴露输入输出总量。 */
    public int settleRealtime(BillingSession billingSession, AudioRelayUsageSnapshot usageSnapshot) {
        return settle(billingSession, usageSnapshot, false);
    }

    private int settle(BillingSession billingSession,
                       AudioRelayUsageSnapshot usageSnapshot,
                       boolean exposeAudioDetails) {
        QuotaCalculationResult calculation = resolveActualQuota(billingSession, usageSnapshot, exposeAudioDetails);
        int actualQuota = calculation.getQuota();
        billingSession.noteQuotaClamp(calculation.getClamp());
        billingSessionService.settle(billingSession, actualQuota);
        return actualQuota;
    }

    public void refund(BillingSession billingSession) {
        billingSessionService.refund(billingSession);
    }

    private QuotaCalculationResult resolveActualQuota(BillingSession billingSession,
                                                      AudioRelayUsageSnapshot usageSnapshot,
                                                      boolean exposeAudioDetails) {
        if (billingSession.getSnapshot().isUsePrice()) {
            return addToolSurcharge(billingSession, billingQuotaCalculator.calculateFeeQuotaChecked(
                    billingSession.getSnapshot().getModelPrice(),
                    billingSession.getSnapshot().getGroupRatio(),
                    billingSession.getSnapshot().getQuotaPerUnit()
            ));
        }
        AudioRelayUsageSnapshot effectiveUsage = resolveEffectiveUsage(billingSession, usageSnapshot);
        if (billingSession.getSnapshot().isUseTieredExpression()) {
            try {
                return addToolSurcharge(billingSession,
                        calculateTieredQuota(billingSession, effectiveUsage, exposeAudioDetails));
            } catch (RuntimeException exception) {
                return addToolSurcharge(billingSession, result(billingSession.getSnapshot().getReservedQuota()));
            }
        }
        return addToolSurcharge(billingSession, billingQuotaCalculator.calculateAudioQuotaChecked(new AudioQuotaRequest(
                effectiveUsage.getInputTextTokens(),
                effectiveUsage.getOutputTextTokens(),
                effectiveUsage.getInputAudioTokens(),
                effectiveUsage.getOutputAudioTokens(),
                billingSession.getSnapshot().getModelRatio(),
                billingSession.getSnapshot().getGroupRatio(),
                billingSession.getSnapshot().getCompletionRatio(),
                billingSession.getSnapshot().getAudioRatio(),
                billingSession.getSnapshot().getAudioCompletionRatio()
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
                                                        AudioRelayUsageSnapshot usageSnapshot,
                                                        boolean exposeAudioDetails) {
        String expression = billingSession.getSnapshot().getTieredExpression();
        int inputAudioTokens = exposeAudioDetails ? usageSnapshot.getInputAudioTokens() : 0;
        int outputAudioTokens = exposeAudioDetails ? usageSnapshot.getOutputAudioTokens() : 0;
        TieredTokenUsage usage = new TieredTokenUsage(
                usageSnapshot.getInputTextTokens() + usageSnapshot.getInputAudioTokens(),
                usageSnapshot.getOutputTextTokens() + usageSnapshot.getOutputAudioTokens(),
                0, 0, 0, 0, 0, 0, inputAudioTokens, outputAudioTokens, false
        );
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

    private int resolveReservedPromptTokens(AudioRelayUsageSnapshot requestUsageSnapshot) {
        if (requestUsageSnapshot == null) {
            return MIN_PRE_CONSUMED_TOKENS;
        }
        long promptTokens = (long) requestUsageSnapshot.getInputTextTokens()
                + requestUsageSnapshot.getInputAudioTokens();
        if (promptTokens > Integer.MAX_VALUE) {
            throw new I18nBusinessException(ErrorCode.INVALID_ARGUMENT, I18nMessageKeys.AUDIO_FILE_INVALID);
        }
        return Math.max((int) promptTokens, MIN_PRE_CONSUMED_TOKENS);
    }

    /** 结算末端不能把成功响应的缺 usage 等价为零消费。 */
    private AudioRelayUsageSnapshot resolveEffectiveUsage(BillingSession billingSession,
                                                           AudioRelayUsageSnapshot usageSnapshot) {
        if (usageSnapshot != null && usageSnapshot.hasBillableTokens()) {
            return usageSnapshot;
        }
        int promptTokens = Math.max(billingSession.getSnapshot().getPromptTokens(), MIN_PRE_CONSUMED_TOKENS);
        return new AudioRelayUsageSnapshot(promptTokens, 0, 0, 0, promptTokens);
    }

    private QuotaCalculationResult result(int quota) {
        return new QuotaCalculationResult(quota, null);
    }
}
