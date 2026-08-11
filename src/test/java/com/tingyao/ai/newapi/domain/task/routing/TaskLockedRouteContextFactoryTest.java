package com.tingyao.ai.newapi.domain.task.routing;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.common.context.TokenContext;
import com.tingyao.ai.newapi.domain.channel.multikey.ChannelKeyRuntimeService;
import com.tingyao.ai.newapi.domain.channel.multikey.ChannelKeySelection;
import com.tingyao.ai.newapi.domain.task.origin.TaskOriginResolution;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.entity.ChannelEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.task.entity.TaskEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.user.repository.UserRepository;
import java.util.Map;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** 验证 remix 上游调用只使用原任务渠道选出的密钥。 */
class TaskLockedRouteContextFactoryTest {

    @Test
    void buildsContextFromLockedChannelInsteadOfGlobalRouting() {
        UserRepository userRepository = mock(UserRepository.class);
        ChannelKeyRuntimeService keyRuntimeService = mock(ChannelKeyRuntimeService.class);
        ChannelEntity channel = new ChannelEntity();
        channel.setId(9);
        channel.setModelMapping("{\"origin-model\":\"upstream-model\"}");
        when(keyRuntimeService.select(channel)).thenReturn(new ChannelKeySelection("locked-key", 1, true));
        TaskOriginResolution originResolution = new TaskOriginResolution(new TaskEntity(), channel,
                "origin-model", Map.of("seconds", 8D));
        TokenContext tokenContext = new TokenContext(1, 7, "token", 0, 0, false, false,
                "", "user-group", "token-group", false, null, -1L, false);

        TaskRouteContext context = new TaskLockedRouteContextFactory(userRepository, keyRuntimeService, new ObjectMapper())
                .build(tokenContext, originResolution);

        assertThat(context.getSelectedChannel()).isSameAs(channel);
        assertThat(context.getUsingKey()).isEqualTo("locked-key");
        assertThat(context.isMultiKey()).isTrue();
        assertThat(context.getOriginModelName()).isEqualTo("origin-model");
        assertThat(context.getUpstreamModelName()).isEqualTo("upstream-model");
        assertThat(context.getEffectiveGroup()).isEqualTo("token-group");
    }
}
