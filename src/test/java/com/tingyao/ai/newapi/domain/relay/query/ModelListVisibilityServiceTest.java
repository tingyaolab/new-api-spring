package com.tingyao.ai.newapi.domain.relay.query;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.common.context.TokenContext;
import com.tingyao.ai.newapi.domain.billing.calculation.BillingRatioService;
import com.tingyao.ai.newapi.domain.option.OptionService;
import com.tingyao.ai.newapi.infrastructure.persistence.user.entity.UserEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.user.repository.UserRepository;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ModelListVisibilityServiceTest {

    private final BillingRatioService billingRatioService = mock(BillingRatioService.class);
    private final OptionService optionService = mock(OptionService.class);
    private final UserRepository userRepository = mock(UserRepository.class);
    private final ModelListVisibilityService visibilityService = new ModelListVisibilityService(
            billingRatioService,
            optionService,
            userRepository,
            new ObjectMapper()
    );

    @Test
    void tokenWhitelistDoesNotIntersectWithGroupModelsAndFiltersUnpricedModels() {
        when(optionService.getValue("SelfUseModeEnabled")).thenReturn(Optional.of("false"));
        when(userRepository.isPersistenceAvailable()).thenReturn(true);
        when(userRepository.findById(1)).thenReturn(Optional.empty());
        when(billingRatioService.hasModelBillingConfig("whitelisted-model")).thenReturn(true);
        when(billingRatioService.hasModelBillingConfig("unpriced-model")).thenReturn(false);

        List<String> models = visibilityService.filterVisibleModels(
                tokenContext(true, "whitelisted-model,unpriced-model"),
                List.of("group-only-model")
        );

        assertThat(models).containsExactly("whitelisted-model");
    }

    @Test
    void selfUseModeAllowsUnpricedWhitelistModels() {
        when(optionService.getValue("SelfUseModeEnabled")).thenReturn(Optional.of("true"));

        List<String> models = visibilityService.filterVisibleModels(
                tokenContext(true, "unpriced-model"),
                List.of()
        );

        assertThat(models).containsExactly("unpriced-model");
    }

    @Test
    void userSettingAllowsUnpricedGroupModels() {
        UserEntity userEntity = new UserEntity();
        userEntity.setSetting("{\"accept_unset_model_ratio_model\":true}");
        when(optionService.getValue("SelfUseModeEnabled")).thenReturn(Optional.of("false"));
        when(userRepository.isPersistenceAvailable()).thenReturn(true);
        when(userRepository.findById(1)).thenReturn(Optional.of(userEntity));

        List<String> models = visibilityService.filterVisibleModels(
                tokenContext(false, ""),
                List.of("unpriced-model")
        );

        assertThat(models).containsExactly("unpriced-model");
    }

    @Test
    void removesUnpricedGroupModelsWhenNoBypassApplies() {
        when(optionService.getValue("SelfUseModeEnabled")).thenReturn(Optional.of("false"));
        when(userRepository.isPersistenceAvailable()).thenReturn(true);
        when(userRepository.findById(1)).thenReturn(Optional.empty());
        when(billingRatioService.hasModelBillingConfig("priced-model")).thenReturn(true);
        when(billingRatioService.hasModelBillingConfig("unpriced-model")).thenReturn(false);

        List<String> models = visibilityService.filterVisibleModels(
                tokenContext(false, ""),
                List.of("priced-model", "unpriced-model")
        );

        assertThat(models).containsExactly("priced-model");
    }

    private TokenContext tokenContext(boolean modelLimitsEnabled, String modelLimits) {
        return new TokenContext(10, 1, "model-list-token", 1000, 0, false,
                modelLimitsEnabled, modelLimits, "default", false, null, -1L, false);
    }
}
