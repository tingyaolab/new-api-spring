package com.tingyao.ai.newapi.domain.relay.service;

import com.tingyao.ai.newapi.domain.relay.audio.model.AudioRelayContext;
import com.tingyao.ai.newapi.domain.relay.common.RelayContext;
import com.tingyao.ai.newapi.domain.relay.image.model.ImageRelayContext;
import com.tingyao.ai.newapi.domain.relay.realtime.model.RealtimeRouteContext;
import com.tingyao.ai.newapi.domain.usage.UsageAccountingWriteService;
import org.springframework.stereotype.Service;
@Service
public class RelayUsageAccountingService {

    private final UsageAccountingWriteService usageAccountingWriteService;

    public RelayUsageAccountingService(UsageAccountingWriteService usageAccountingWriteService) {
        this.usageAccountingWriteService = usageAccountingWriteService;
    }

    public void recordSettledUsage(RelayContext relayContext, int quota) {
        if (relayContext == null) {
            return;
        }
        Integer userId = relayContext.getTokenContext().getUserId();
        Integer channelId = relayContext.getSelectedChannel().getId();
        usageAccountingWriteService.record(userId, channelId, quota);
    }

    public void recordSettledUsage(AudioRelayContext audioRelayContext, int quota) {
        if (audioRelayContext == null) {
            return;
        }
        Integer userId = audioRelayContext.getTokenContext().getUserId();
        Integer channelId = audioRelayContext.getSelectedChannel().getId();
        usageAccountingWriteService.record(userId, channelId, quota);
    }

    public void recordSettledUsage(ImageRelayContext imageRelayContext, int quota) {
        if (imageRelayContext == null) {
            return;
        }
        Integer userId = imageRelayContext.getTokenContext().getUserId();
        Integer channelId = imageRelayContext.getSelectedChannel().getId();
        usageAccountingWriteService.record(userId, channelId, quota);
    }

    public void recordSettledUsage(RealtimeRouteContext routeContext, int quota) {
        if (routeContext == null) {
            return;
        }
        Integer userId = routeContext.getTokenContext().getUserId();
        Integer channelId = routeContext.getSelectedChannel().getId();
        usageAccountingWriteService.record(userId, channelId, quota);
    }
}
