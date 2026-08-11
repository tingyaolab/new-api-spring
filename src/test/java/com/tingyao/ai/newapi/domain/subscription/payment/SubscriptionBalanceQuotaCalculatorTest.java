package com.tingyao.ai.newapi.domain.subscription.payment;

import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.domain.billing.display.BillingDisplayConstants;
import com.tingyao.ai.newapi.domain.option.OptionService;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class SubscriptionBalanceQuotaCalculatorTest {

    @Test
    void calculateUsesCeilingLikeGoDecimalImplementation() {
        OptionService optionService = mock(OptionService.class);
        when(optionService.getValue(BillingDisplayConstants.OPTION_QUOTA_PER_UNIT))
                .thenReturn(Optional.of("500000"));
        SubscriptionBalanceQuotaCalculator calculator = new SubscriptionBalanceQuotaCalculator(optionService);

        assertThat(calculator.calculate(new BigDecimal("1.000001"))).isEqualTo(500001L);
    }

    @Test
    void positivePriceRejectsInvalidQuotaPerUnit() {
        OptionService optionService = mock(OptionService.class);
        when(optionService.getValue(BillingDisplayConstants.OPTION_QUOTA_PER_UNIT))
                .thenReturn(Optional.of("0"));
        SubscriptionBalanceQuotaCalculator calculator = new SubscriptionBalanceQuotaCalculator(optionService);

        assertThatThrownBy(() -> calculator.calculate(BigDecimal.ONE))
                .isInstanceOf(BusinessException.class)
                .hasMessage("额度单位配置错误");
    }
}
