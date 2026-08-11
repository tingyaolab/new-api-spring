package com.tingyao.ai.newapi.domain.model;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.domain.option.OptionService;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.repository.AbilityRepository;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.repository.ChannelRepository;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class UserModelQueryServiceTest {

    @Test
    void listsConfiguredGroupsForAnonymousUser() {
        OptionService optionService = mock(OptionService.class);
        when(optionService.getValue("UserUsableGroups"))
                .thenReturn(Optional.of("{\"default\":\"默认分组\",\"auto\":\"自动选择\"}"));
        when(optionService.getValue("GroupRatio"))
                .thenReturn(Optional.of("{\"default\":1,\"vip\":2}"));
        UserModelQueryService service = new UserModelQueryService(
                mock(AbilityRepository.class),
                mock(ChannelRepository.class),
                optionService,
                new ObjectMapper()
        );

        Map<String, Map<String, Object>> groups = service.listPublicUserGroups();

        assertThat(groups).containsOnlyKeys("default", "auto");
        assertThat(groups.get("default"))
                .containsEntry("ratio", BigDecimal.ONE)
                .containsEntry("desc", "默认分组");
        assertThat(groups.get("auto"))
                .containsEntry("ratio", "自动")
                .containsEntry("desc", "自动选择");
    }
}
