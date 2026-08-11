package com.tingyao.ai.newapi.domain.relay.route;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.domain.option.OptionService;
import com.tingyao.ai.newapi.domain.option.constant.GroupRatioSettingOptionKeys;
import com.tingyao.ai.newapi.support.i18n.I18nService;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class AutoGroupResolverTest {

    private final OptionService optionService = mock(OptionService.class);
    private final ObjectMapper objectMapper = new ObjectMapper();
    private final I18nService i18nService = mock(I18nService.class);
    private final UserUsableGroupResolver userUsableGroupResolver =
            new UserUsableGroupResolver(optionService, objectMapper, i18nService);
    private final AutoGroupResolver autoGroupResolver =
            new AutoGroupResolver(optionService, objectMapper, userUsableGroupResolver);

    @Test
    void resolveForUserAppliesSpecialRulesBeforeAutoGroupFiltering() {
        when(optionService.getValue("AutoGroups")).thenReturn(Optional.of("[\"vip-special\", \"default\"]"));
        when(optionService.getValue("UserUsableGroups")).thenReturn(Optional.of("{\"default\":\"Default\"}"));
        when(optionService.getValue(GroupRatioSettingOptionKeys.GROUP_SPECIAL_USABLE_GROUP))
                .thenReturn(Optional.of("{\"vip\":{\"-:default\":\"\",\"+:vip-special\":\"VIP special\"}}"));

        List<String> groups = autoGroupResolver.resolveForUser("vip");

        assertThat(groups).containsExactly("vip-special");
    }

    @Test
    void resolveForUserReturnsEmptyListWhenNoAutoGroupIsUsable() {
        when(optionService.getValue("AutoGroups")).thenReturn(Optional.of("[\"vip\"]"));
        when(optionService.getValue("UserUsableGroups")).thenReturn(Optional.of("{\"default\":\"Default\"}"));
        when(optionService.getValue(GroupRatioSettingOptionKeys.GROUP_SPECIAL_USABLE_GROUP))
                .thenReturn(Optional.of("{}"));

        assertThat(autoGroupResolver.resolveForUser("default")).isEmpty();
    }
}
