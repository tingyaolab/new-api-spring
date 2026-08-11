package com.tingyao.ai.newapi.domain.subscription.plan;

import com.tingyao.ai.newapi.domain.payment.compliance.PaymentComplianceService;
import com.tingyao.ai.newapi.infrastructure.persistence.subscription.entity.SubscriptionPlanEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.subscription.repository.SubscriptionPlanRepository;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class SubscriptionPlanQueryServiceTest {

    @Test
    void publicListReturnsEmptyBeforePaymentComplianceConfirmation() {
        PaymentComplianceService complianceService = mock(PaymentComplianceService.class);
        SubscriptionPlanRepository repository = mock(SubscriptionPlanRepository.class);
        SubscriptionPlanQueryService queryService = new SubscriptionPlanQueryService(complianceService, repository);
        when(complianceService.isConfirmed()).thenReturn(false);

        assertThat(queryService.listPublicPlans()).isEmpty();

        verify(repository, never()).findEnabledPlans();
    }

    @Test
    void listNormalizesNullablePaymentFlags() {
        PaymentComplianceService complianceService = mock(PaymentComplianceService.class);
        SubscriptionPlanRepository repository = mock(SubscriptionPlanRepository.class);
        SubscriptionPlanQueryService queryService = new SubscriptionPlanQueryService(complianceService, repository);
        SubscriptionPlanEntity plan = new SubscriptionPlanEntity();
        when(complianceService.isConfirmed()).thenReturn(true);
        when(repository.isPersistenceAvailable()).thenReturn(true);
        when(repository.findEnabledPlans()).thenReturn(List.of(plan));

        List<SubscriptionPlanEntity> result = queryService.listPublicPlans();

        assertThat(result.getFirst().getAllowBalancePay()).isTrue();
        assertThat(result.getFirst().getAllowWalletOverflow()).isTrue();
    }
}
