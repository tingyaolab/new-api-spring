package com.tingyao.ai.newapi.domain.channel.test;

import com.tingyao.ai.newapi.domain.billing.calculation.BillingRatioService;
import com.tingyao.ai.newapi.domain.billing.calculation.TieredExpressionEvaluator;
import com.tingyao.ai.newapi.domain.billing.model.BillingRatioSnapshot;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.stereotype.Service;

/** 复现 Go settleTestQuota，仅计算日志额度，不扣用户余额。 */
@Service
public class ChannelTestQuotaCalculator {

    private final BillingRatioService billingRatioService;
    private final TieredExpressionEvaluator tieredExpressionEvaluator;

    public ChannelTestQuotaCalculator(BillingRatioService billingRatioService,
                                      TieredExpressionEvaluator tieredExpressionEvaluator) {
        this.billingRatioService = billingRatioService;
        this.tieredExpressionEvaluator = tieredExpressionEvaluator;
    }

    public int calculate(String model, int promptTokens, int completionTokens) {
        BillingRatioSnapshot ratio = billingRatioService.resolve(model, "default");
        if (ratio.isUseTieredExpression()) {
            return calculateTiered(ratio, promptTokens, completionTokens);
        }
        if (ratio.isUsePrice()) {
            return ratio.getModelPrice().multiply(ratio.getQuotaPerUnit()).intValue();
        }

        BigDecimal completionQuota = BigDecimal.valueOf(completionTokens)
                .multiply(ratio.getCompletionRatio())
                .setScale(0, RoundingMode.HALF_UP);
        BigDecimal tokenQuota = BigDecimal.valueOf(promptTokens).add(completionQuota);
        int quota = tokenQuota.multiply(ratio.getModelRatio())
                .setScale(0, RoundingMode.HALF_UP)
                .intValue();
        if (ratio.getModelRatio().signum() != 0 && quota <= 0) {
            return 1;
        }
        return quota;
    }

    private int calculateTiered(BillingRatioSnapshot ratio, int promptTokens, int completionTokens) {
        Map<String, BigDecimal> variables = new LinkedHashMap<>();
        variables.put("p", BigDecimal.valueOf(promptTokens));
        variables.put("c", BigDecimal.valueOf(completionTokens));
        variables.put("len", BigDecimal.valueOf(promptTokens));
        variables.put("cr", BigDecimal.ZERO);
        variables.put("cc", BigDecimal.ZERO);
        variables.put("cc1h", BigDecimal.ZERO);
        variables.put("img", BigDecimal.ZERO);
        variables.put("img_o", BigDecimal.ZERO);
        variables.put("ai", BigDecimal.ZERO);
        variables.put("ao", BigDecimal.ZERO);
        return tieredExpressionEvaluator.calculateQuota(
                ratio.getTieredExpression(), variables, ratio.getGroupRatio(), ratio.getQuotaPerUnit());
    }
}
