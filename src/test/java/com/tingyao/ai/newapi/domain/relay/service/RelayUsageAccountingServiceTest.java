package com.tingyao.ai.newapi.domain.relay.service;

import com.tingyao.ai.newapi.common.context.TokenContext;
import com.tingyao.ai.newapi.domain.relay.common.RelayContext;
import com.tingyao.ai.newapi.domain.relay.common.ValidatedRelayChatRequest;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.entity.AbilityEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.entity.ChannelEntity;
import com.tingyao.ai.newapi.domain.usage.UsageAccountingWriteService;
import com.tingyao.ai.newapi.web.dto.relay.RelayChatCompletionRequest;
import org.junit.jupiter.api.Test;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class RelayUsageAccountingServiceTest {

    private final UsageAccountingWriteService usageAccountingWriteService = mock(UsageAccountingWriteService.class);
    private final RelayUsageAccountingService relayUsageAccountingService = new RelayUsageAccountingService(
            usageAccountingWriteService
    );

    @Test
    void recordSettledUsageIncreasesRequestCountAndChannelQuota() {
        RelayContext relayContext = relayContext();
        relayUsageAccountingService.recordSettledUsage(relayContext, 45);

        verify(usageAccountingWriteService).record(1, 100, 45);
    }

    @Test
    void recordSettledUsageStillCountsFreeRequest() {
        RelayContext relayContext = relayContext();
        relayUsageAccountingService.recordSettledUsage(relayContext, 0);

        verify(usageAccountingWriteService).record(1, 100, 0);
    }

    private RelayContext relayContext() {
        RelayChatCompletionRequest request = new RelayChatCompletionRequest();
        request.setModel("gpt-4o");
        ValidatedRelayChatRequest validatedRequest = new ValidatedRelayChatRequest(request, null, new byte[0]);
        ChannelEntity channelEntity = new ChannelEntity();
        channelEntity.setId(100);
        return new RelayContext(
                tokenContext(),
                validatedRequest,
                "default",
                "gpt-4o",
                "gpt-4o",
                0,
                new AbilityEntity(),
                channelEntity
        );
    }

    private TokenContext tokenContext() {
        return new TokenContext(10, 1, "token", 1000, 0, false, false, null, "default", false, null, -1L, false);
    }
}
