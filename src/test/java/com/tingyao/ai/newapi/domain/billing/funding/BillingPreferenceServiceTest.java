package com.tingyao.ai.newapi.domain.billing.funding;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.infrastructure.persistence.user.entity.UserEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.user.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class BillingPreferenceServiceTest {

    @Test
    void updateNormalizesPreferenceAndPreservesOtherSettings() throws Exception {
        UserRepository repository = mock(UserRepository.class);
        ObjectMapper objectMapper = new ObjectMapper();
        BillingPreferenceService service = new BillingPreferenceService(repository, objectMapper);
        UserEntity user = new UserEntity();
        user.setId(1);
        user.setSetting("{\"language\":\"zh-CN\",\"billing_preference\":\"wallet_only\"}");
        when(repository.findById(1)).thenReturn(Optional.of(user));
        BillingFundingPreference result = service.updatePreference(1, "invalid");

        assertThat(result).isEqualTo(BillingFundingPreference.SUBSCRIPTION_FIRST);
        ArgumentCaptor<String> settingCaptor = ArgumentCaptor.forClass(String.class);
        verify(repository).updateSetting(org.mockito.ArgumentMatchers.eq(1), settingCaptor.capture());
        assertThat(objectMapper.readTree(settingCaptor.getValue()).get("language").asText()).isEqualTo("zh-CN");
        assertThat(objectMapper.readTree(settingCaptor.getValue()).get("billing_preference").asText())
                .isEqualTo("subscription_first");
    }
}
