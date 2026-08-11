package com.tingyao.ai.newapi.domain.relay.route;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.domain.option.OptionService;
import com.tingyao.ai.newapi.domain.option.constant.GroupRatioSettingOptionKeys;
import com.tingyao.ai.newapi.support.i18n.I18nService;
import com.tingyao.ai.newapi.support.i18n.constant.I18nMessageKeys;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class UserUsableGroupResolverTest {

    @Test
    void resolveAppliesRemoveAddAndCurrentUserGroupRules() {
        OptionService optionService = mock(OptionService.class);
        when(optionService.getValue("UserUsableGroups"))
                .thenReturn(Optional.of("{\"default\":\"默认分组\",\"legacy\":\"旧组\"}"));
        when(optionService.getValue(GroupRatioSettingOptionKeys.GROUP_SPECIAL_USABLE_GROUP))
                .thenReturn(Optional.of("{\"vip\":{\"-:legacy\":\"\",\"+:special\":\"特价组\"}}"));
        I18nService i18nService = mock(I18nService.class);
        when(i18nService.translate(I18nMessageKeys.PRICING_USER_GROUP)).thenReturn("用户分组");
        UserUsableGroupResolver resolver = new UserUsableGroupResolver(optionService, new ObjectMapper(), i18nService);

        Map<String, String> groups = resolver.resolve("vip");

        assertThat(groups).containsEntry("default", "默认分组")
                .containsEntry("special", "特价组")
                .containsEntry("vip", "用户分组")
                .doesNotContainKey("legacy");
    }
}
