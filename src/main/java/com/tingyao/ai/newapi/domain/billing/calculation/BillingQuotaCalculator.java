package com.tingyao.ai.newapi.domain.billing.calculation;

import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.domain.channel.ChannelConstants;
import com.tingyao.ai.newapi.domain.billing.model.AudioQuotaRequest;
import com.tingyao.ai.newapi.domain.billing.model.QuotaCalculationResult;
import com.tingyao.ai.newapi.domain.billing.model.QuotaClamp;
import com.tingyao.ai.newapi.domain.billing.model.TextQuotaRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;

@Component
public class BillingQuotaCalculator {

    private static final Logger log = LoggerFactory.getLogger(BillingQuotaCalculator.class);
    private static final String DECIMAL_OPERATION = "QuotaFromDecimal";

    public int calculatePreConsumedTextQuota(int promptTokens,
                                             int maxTokens,
                                             BigDecimal modelRatio,
                                             BigDecimal groupRatio) {
        if (promptTokens <= 0) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "promptTokens must be estimated before billing");
        }
        int billableTokens = checkedAdd(promptTokens, nonNegative(maxTokens, "maxTokens"));
        return calculateRatioQuota(BigDecimal.valueOf(billableTokens), modelRatio, groupRatio);
    }

    public int calculateTextQuota(TextQuotaRequest request) {
        return calculateTextQuota(request, false).getQuota();
    }

    public QuotaCalculationResult calculateTextQuotaChecked(TextQuotaRequest request) {
        return calculateTextQuota(request, true);
    }

    private QuotaCalculationResult calculateTextQuota(TextQuotaRequest request, boolean checked) {
        int promptTokens = request.getPromptTokens();
        if (promptTokens <= 0) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "promptTokens must be estimated before billing");
        }
        int cachedTokens = nonNegative(request.getCachedTokens(), "cachedTokens");
        int cacheCreationTokens = nonNegative(request.getCacheCreationTokens(), "cacheCreationTokens");
        int cacheCreation5mTokens = nonNegative(request.getCacheCreation5mTokens(), "cacheCreation5mTokens");
        int cacheCreation1hTokens = nonNegative(request.getCacheCreation1hTokens(), "cacheCreation1hTokens");
        int imageTokens = nonNegative(request.getImageTokens(), "imageTokens");
        int audioTokens = nonNegative(request.getAudioTokens(), "audioTokens");
        int completionAudioTokens = nonNegative(request.getCompletionAudioTokens(), "completionAudioTokens");
        boolean claudeUsageSemantic = "anthropic".equalsIgnoreCase(request.getUsageSemantic());
        boolean openRouterClaudeBilling = claudeUsageSemantic
                && Integer.valueOf(ChannelConstants.TYPE_OPEN_ROUTER).equals(request.getChannelType());
        boolean audioRatioBilling = (audioTokens > 0 || completionAudioTokens > 0)
                && (request.isAudioRatioConfigured() || request.isAudioCompletionRatioConfigured());
        BigDecimal inputAudioPrice = requireNonNegative(request.getInputAudioPricePerMillionTokens(), "inputAudioPricePerMillionTokens");
        if (openRouterClaudeBilling && cacheCreationTokens == 0) {
            int inferredCacheCreationTokens = calculateOpenRouterCacheCreateTokens(request, promptTokens, cachedTokens);
            if (inferredCacheCreationTokens >= 0 && promptTokens >= inferredCacheCreationTokens) {
                cacheCreationTokens = inferredCacheCreationTokens;
            }
        }
        int basePromptTokens = promptTokens - imageTokens;
        if (inputAudioPrice.signum() > 0 || audioRatioBilling) {
            basePromptTokens = basePromptTokens - audioTokens;
        }
        if (!claudeUsageSemantic || openRouterClaudeBilling) {
            basePromptTokens = basePromptTokens - cachedTokens - cacheCreationTokens;
        }
        if (basePromptTokens < 0) {
            basePromptTokens = 0;
        }
        BigDecimal promptQuota = BigDecimal.valueOf(basePromptTokens)
                .add(BigDecimal.valueOf(cachedTokens).multiply(requireNonNegative(request.getCacheRatio(), "cacheRatio")))
                .add(calculateCacheCreationQuota(request, cacheCreationTokens, cacheCreation5mTokens, cacheCreation1hTokens, claudeUsageSemantic))
                .add(BigDecimal.valueOf(imageTokens).multiply(requireNonNegative(request.getImageRatio(), "imageRatio")));
        BigDecimal completionQuota = calculateCompletionQuota(request, completionAudioTokens, audioRatioBilling);
        if (audioRatioBilling) {
            promptQuota = promptQuota.add(BigDecimal.valueOf(audioTokens).multiply(requireNonNegative(request.getAudioRatio(), "audioRatio")));
        }
        BigDecimal quotaValue = promptQuota.add(completionQuota)
                .multiply(requireNonNegative(request.getModelRatio(), "modelRatio"))
                .multiply(requireNonNegative(request.getGroupRatio(), "groupRatio"))
                .add(calculateInputAudioQuotaValue(
                        audioTokens, inputAudioPrice, request.getQuotaPerUnit(), request.getGroupRatio()));
        return convertDecimal(quotaValue, checked);
    }

    private BigDecimal calculateCompletionQuota(TextQuotaRequest request,
                                                int completionAudioTokens,
                                                boolean audioRatioBilling) {
        int completionTokens = nonNegative(request.getCompletionTokens(), "completionTokens");
        if (!audioRatioBilling) {
            return BigDecimal.valueOf(completionTokens)
                    .multiply(requireNonNegative(request.getCompletionRatio(), "completionRatio"));
        }
        int textCompletionTokens = completionTokens - completionAudioTokens;
        if (textCompletionTokens < 0) {
            textCompletionTokens = 0;
        }
        return BigDecimal.valueOf(textCompletionTokens).multiply(requireNonNegative(request.getCompletionRatio(), "completionRatio"))
                .add(BigDecimal.valueOf(completionAudioTokens)
                        .multiply(requireNonNegative(request.getAudioRatio(), "audioRatio"))
                        .multiply(requireNonNegative(request.getAudioCompletionRatio(), "audioCompletionRatio")));
    }

    private BigDecimal calculateInputAudioQuotaValue(int audioTokens,
                                                     BigDecimal inputAudioPrice,
                                                     BigDecimal quotaPerUnit,
                                                     BigDecimal groupRatio) {
        if (audioTokens <= 0 || inputAudioPrice.signum() <= 0) {
            return BigDecimal.ZERO;
        }
        BigDecimal quotaValue = inputAudioPrice
                .multiply(requirePositive(quotaPerUnit, "quotaPerUnit"))
                .multiply(requireNonNegative(groupRatio, "groupRatio"))
                .multiply(BigDecimal.valueOf(audioTokens))
                .divide(BigDecimal.valueOf(1_000_000), 8, RoundingMode.HALF_UP);
        return quotaValue;
    }

    private BigDecimal calculateCacheCreationQuota(TextQuotaRequest request,
                                                   int cacheCreationTokens,
                                                   int cacheCreation5mTokens,
                                                   int cacheCreation1hTokens,
                                                   boolean claudeUsageSemantic) {
        if (claudeUsageSemantic) {
            int remainingCacheCreationTokens = cacheCreationTokens - cacheCreation5mTokens - cacheCreation1hTokens;
            if (remainingCacheCreationTokens < 0) {
                remainingCacheCreationTokens = 0;
            }
            return BigDecimal.valueOf(remainingCacheCreationTokens).multiply(requireNonNegative(request.getCacheCreationRatio(), "cacheCreationRatio"))
                    .add(BigDecimal.valueOf(cacheCreation5mTokens).multiply(requireNonNegative(request.getCacheCreation5mRatio(), "cacheCreation5mRatio")))
                    .add(BigDecimal.valueOf(cacheCreation1hTokens).multiply(requireNonNegative(request.getCacheCreation1hRatio(), "cacheCreation1hRatio")));
        }
        return BigDecimal.valueOf(cacheCreationTokens).multiply(requireNonNegative(request.getCacheCreationRatio(), "cacheCreationRatio"));
    }

    private int calculateOpenRouterCacheCreateTokens(TextQuotaRequest request, int promptTokens, int cachedTokens) {
        if (request.getCost() == null || request.getCost().signum() == 0) {
            return 0;
        }
        BigDecimal modelRatio = requireNonNegative(request.getModelRatio(), "modelRatio");
        BigDecimal quotaPerUnit = requirePositive(request.getQuotaPerUnit(), "quotaPerUnit");
        BigDecimal cacheCreationRatio = requireNonNegative(request.getCacheCreationRatio(), "cacheCreationRatio");
        if (BigDecimal.ONE.compareTo(cacheCreationRatio) == 0) {
            return 0;
        }

        BigDecimal quotaPrice = modelRatio.divide(quotaPerUnit, 16, RoundingMode.HALF_UP);
        BigDecimal promptCacheCreatePrice = quotaPrice.multiply(cacheCreationRatio);
        BigDecimal denominator = promptCacheCreatePrice.subtract(quotaPrice);
        if (denominator.signum() == 0) {
            return 0;
        }

        BigDecimal promptCacheReadPrice = quotaPrice.multiply(requireNonNegative(request.getCacheRatio(), "cacheRatio"));
        BigDecimal completionPrice = quotaPrice.multiply(requireNonNegative(request.getCompletionRatio(), "completionRatio"));
        BigDecimal numerator = request.getCost()
                .subtract(BigDecimal.valueOf(promptTokens).multiply(quotaPrice))
                .add(BigDecimal.valueOf(cachedTokens).multiply(quotaPrice.subtract(promptCacheReadPrice)))
                .subtract(BigDecimal.valueOf(nonNegative(request.getCompletionTokens(), "completionTokens")).multiply(completionPrice));
        return numerator.divide(denominator, 0, RoundingMode.HALF_UP).intValue();
    }

    public int calculateRatioQuota(BigDecimal billableQuota,
                                   BigDecimal modelRatio,
                                   BigDecimal groupRatio) {
        requireNonNegative(billableQuota, "billableQuota");
        BigDecimal quotaValue = billableQuota
                .multiply(requireNonNegative(modelRatio, "modelRatio"))
                .multiply(requireNonNegative(groupRatio, "groupRatio"));
        return quotaFromDecimal(quotaValue);
    }

    public QuotaCalculationResult calculateRatioQuotaChecked(BigDecimal billableQuota,
                                                              BigDecimal modelRatio,
                                                              BigDecimal groupRatio) {
        requireNonNegative(billableQuota, "billableQuota");
        BigDecimal quotaValue = billableQuota
                .multiply(requireNonNegative(modelRatio, "modelRatio"))
                .multiply(requireNonNegative(groupRatio, "groupRatio"));
        return quotaFromDecimalChecked(quotaValue);
    }

    public int calculateAudioQuota(AudioQuotaRequest request) {
        return calculateAudioQuota(request, false).getQuota();
    }

    public QuotaCalculationResult calculateAudioQuotaChecked(AudioQuotaRequest request) {
        return calculateAudioQuota(request, true);
    }

    private QuotaCalculationResult calculateAudioQuota(AudioQuotaRequest request, boolean checked) {
        BigDecimal modelRatio = requireNonNegative(request.getModelRatio(), "modelRatio");
        BigDecimal groupRatio = requireNonNegative(request.getGroupRatio(), "groupRatio");
        BigDecimal ratio = modelRatio.multiply(groupRatio);
        BigDecimal quotaValue = BigDecimal.valueOf(nonNegative(request.getInputTextTokens(), "inputTextTokens"))
                .add(BigDecimal.valueOf(nonNegative(request.getOutputTextTokens(), "outputTextTokens"))
                        .multiply(requireNonNegative(request.getCompletionRatio(), "completionRatio")))
                .add(BigDecimal.valueOf(nonNegative(request.getInputAudioTokens(), "inputAudioTokens"))
                        .multiply(requireNonNegative(request.getAudioRatio(), "audioRatio")))
                .add(BigDecimal.valueOf(nonNegative(request.getOutputAudioTokens(), "outputAudioTokens"))
                        .multiply(requireNonNegative(request.getAudioRatio(), "audioRatio"))
                        .multiply(requireNonNegative(request.getAudioCompletionRatio(), "audioCompletionRatio")))
                .multiply(ratio);
        if (ratio.signum() != 0 && quotaValue.compareTo(BigDecimal.ZERO) <= 0) {
            quotaValue = BigDecimal.ONE;
        }
        return convertDecimal(quotaValue, checked);
    }

    public int calculateFeeQuota(BigDecimal amount, BigDecimal groupRatio, BigDecimal quotaPerUnit) {
        return calculateFeeQuota(amount, groupRatio, quotaPerUnit, false).getQuota();
    }

    public QuotaCalculationResult calculateFeeQuotaChecked(BigDecimal amount,
                                                            BigDecimal groupRatio,
                                                            BigDecimal quotaPerUnit) {
        return calculateFeeQuota(amount, groupRatio, quotaPerUnit, true);
    }

    private QuotaCalculationResult calculateFeeQuota(BigDecimal amount,
                                                      BigDecimal groupRatio,
                                                      BigDecimal quotaPerUnit,
                                                      boolean checked) {
        BigDecimal quotaValue = requireNonNegative(amount, "amount")
                .multiply(requireNonNegative(groupRatio, "groupRatio"))
                .multiply(requirePositive(quotaPerUnit, "quotaPerUnit"));
        return convertDecimal(quotaValue, checked);
    }

    public int quotaFromDecimal(BigDecimal value) {
        if (value == null) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Quota value is required");
        }
        if (value.signum() < 0) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Quota value must not be negative");
        }
        // 对齐 Go decimal.Round(0)，正数小数按 HALF_UP 转换为 quota。
        QuotaCalculationResult result = quotaFromDecimalChecked(value);
        if (result.getClamp() != null) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Quota value is too large");
        }
        return result.getQuota();
    }

    public QuotaCalculationResult quotaFromDecimalChecked(BigDecimal value) {
        if (value == null) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Quota value is required");
        }
        BigDecimal roundedValue = value.setScale(0, RoundingMode.HALF_UP);
        if (roundedValue.compareTo(BigDecimal.valueOf(Integer.MAX_VALUE)) >= 0) {
            return clampedResult(roundedValue, QuotaClamp.OVERFLOW, Integer.MAX_VALUE);
        }
        if (roundedValue.compareTo(BigDecimal.valueOf(Integer.MIN_VALUE)) <= 0) {
            return clampedResult(roundedValue, QuotaClamp.UNDERFLOW, Integer.MIN_VALUE);
        }
        return new QuotaCalculationResult(roundedValue.intValueExact(), null);
    }

    public QuotaCalculationResult addQuotaChecked(int left, int right) {
        nonNegative(left, "left");
        nonNegative(right, "right");
        return quotaFromDecimalChecked(BigDecimal.valueOf(left).add(BigDecimal.valueOf(right)));
    }

    public int checkedAdd(int left, int right) {
        nonNegative(left, "left");
        nonNegative(right, "right");
        long result = (long) left + right;
        if (result > Integer.MAX_VALUE) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Quota value is too large");
        }
        return (int) result;
    }

    public int checkedSubtract(int left, int right) {
        nonNegative(left, "left");
        nonNegative(right, "right");
        if (right > left) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Quota result must not be negative");
        }
        return left - right;
    }

    private int nonNegative(int value, String fieldName) {
        if (value < 0) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, fieldName + " must not be negative");
        }
        return value;
    }

    private BigDecimal requireNonNegative(BigDecimal value, String fieldName) {
        if (value == null) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, fieldName + " is required");
        }
        if (value.signum() < 0) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, fieldName + " must not be negative");
        }
        return value;
    }

    private BigDecimal requirePositive(BigDecimal value, String fieldName) {
        requireNonNegative(value, fieldName);
        if (value.signum() == 0) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, fieldName + " must be positive");
        }
        return value;
    }

    private QuotaCalculationResult convertDecimal(BigDecimal value, boolean checked) {
        if (checked) {
            return quotaFromDecimalChecked(value);
        }
        return new QuotaCalculationResult(quotaFromDecimal(value), null);
    }

    private QuotaCalculationResult clampedResult(BigDecimal original, String kind, int clamped) {
        QuotaClamp clamp = new QuotaClamp(DECIMAL_OPERATION, kind, original, clamped);
        log.warn("Quota conversion saturated, operation={}, kind={}, original={}, clamped={}",
                clamp.getOperation(), clamp.getKind(), clamp.getOriginal(), clamp.getClamped());
        return new QuotaCalculationResult(clamped, clamp);
    }
}
