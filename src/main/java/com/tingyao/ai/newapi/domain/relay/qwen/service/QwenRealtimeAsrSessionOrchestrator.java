package com.tingyao.ai.newapi.domain.relay.qwen.service;

import com.tingyao.ai.newapi.domain.channel.ali.realtime.config.QwenRealtimeAsrChannelConfig;
import com.tingyao.ai.newapi.domain.channel.ali.realtime.config.QwenRealtimeAsrChannelConfigResolver;
import com.tingyao.ai.newapi.domain.channel.disable.ChannelDisableTrigger;
import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.domain.relay.qwen.transport.QwenRealtimeAsrClient;
import com.tingyao.ai.newapi.domain.relay.qwen.transport.QwenRealtimeAsrSession;
import com.tingyao.ai.newapi.domain.relay.realtime.billing.RealtimeBillingCoordinator;
import com.tingyao.ai.newapi.domain.relay.realtime.billing.RealtimeBillingSession;
import com.tingyao.ai.newapi.domain.relay.realtime.event.RealtimeAsrEventListener;
import com.tingyao.ai.newapi.domain.relay.realtime.model.RealtimeRouteContext;
import com.tingyao.ai.newapi.domain.relay.realtime.session.RealtimeAsrRelaySession;
import org.springframework.stereotype.Service;

/** 使用已选中的 Ali 渠道编排 Qwen-ASR WebSocket 会话。 */
@Service
public class QwenRealtimeAsrSessionOrchestrator {

    private final QwenRealtimeAsrChannelConfigResolver configResolver;
    private final QwenRealtimeAsrClient qwenRealtimeAsrClient;
    private final RealtimeBillingCoordinator billingCoordinator;
    private final ChannelDisableTrigger channelDisableTrigger;

    public QwenRealtimeAsrSessionOrchestrator(QwenRealtimeAsrChannelConfigResolver configResolver,
                                               QwenRealtimeAsrClient qwenRealtimeAsrClient,
                                               RealtimeBillingCoordinator billingCoordinator,
                                               ChannelDisableTrigger channelDisableTrigger) {
        this.configResolver = configResolver;
        this.qwenRealtimeAsrClient = qwenRealtimeAsrClient;
        this.billingCoordinator = billingCoordinator;
        this.channelDisableTrigger = channelDisableTrigger;
    }

    public RealtimeAsrRelaySession open(RealtimeRouteContext routeContext, String sessionId, String language,
                                        RealtimeAsrEventListener downstreamListener) {
        QwenRealtimeAsrChannelConfig config = configResolver.resolve(routeContext, language);
        RealtimeBillingSession billingSession = billingCoordinator.openSession(sessionId, routeContext);
        QwenRealtimeAsrRelaySession relaySession = new QwenRealtimeAsrRelaySession(routeContext, billingSession,
                downstreamListener, channelDisableTrigger);
        try {
            QwenRealtimeAsrSession upstreamSession = qwenRealtimeAsrClient.open(config, relaySession);
            relaySession.attachUpstreamSession(upstreamSession);
            upstreamSession.start();
            return relaySession;
        } catch (RuntimeException exception) {
            relaySession.close();
            if (isUpstreamFailure(exception)) {
                channelDisableTrigger.triggerAsync(routeContext.getSelectedChannel(), false, null, exception);
            }
            throw exception;
        }
    }

    private boolean isUpstreamFailure(RuntimeException exception) {
        return !(exception instanceof BusinessException businessException)
                || ErrorCode.BAD_GATEWAY.equals(businessException.getErrorCode());
    }
}
