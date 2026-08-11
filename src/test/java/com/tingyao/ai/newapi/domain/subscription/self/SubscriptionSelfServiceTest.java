package com.tingyao.ai.newapi.domain.subscription.self;

import com.tingyao.ai.newapi.domain.billing.funding.BillingFundingPreference;
import com.tingyao.ai.newapi.domain.billing.funding.BillingPreferenceService;
import com.tingyao.ai.newapi.infrastructure.persistence.subscription.entity.UserSubscriptionEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.subscription.repository.UserSubscriptionRepository;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class SubscriptionSelfServiceTest {

    @Test
    void subscriptionListsFailIndependentlyLikeGoController() {
        BillingPreferenceService preferenceService = mock(BillingPreferenceService.class);
        UserSubscriptionRepository repository = mock(UserSubscriptionRepository.class);
        SubscriptionSelfService selfService = new SubscriptionSelfService(preferenceService, repository);
        UserSubscriptionEntity active = new UserSubscriptionEntity();
        active.setId(2);
        when(preferenceService.resolvePreference(1)).thenReturn(BillingFundingPreference.WALLET_FIRST);
        when(repository.findAllByUserId(1)).thenThrow(new IllegalStateException("database error"));
        when(repository.findAllActiveByUserId(eq(1), anyLong())).thenReturn(List.of(active));

        SubscriptionSelfResult result = selfService.getSelf(1);

        assertThat(result.getBillingPreference()).isEqualTo(BillingFundingPreference.WALLET_FIRST);
        assertThat(result.getAllSubscriptions()).isEmpty();
        assertThat(result.getActiveSubscriptions()).containsExactly(active);
    }
}
