package com.tingyao.ai.newapi.domain.relay.qwen.service;

import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.domain.channel.ali.realtime.tts.config.QwenRealtimeTtsChannelConfig;
import com.tingyao.ai.newapi.domain.channel.ali.realtime.tts.config.QwenRealtimeTtsChannelConfigResolver;
import com.tingyao.ai.newapi.domain.channel.disable.ChannelDisableTrigger;
import com.tingyao.ai.newapi.domain.relay.qwen.transport.QwenRealtimeTtsClient;
import com.tingyao.ai.newapi.domain.relay.qwen.transport.QwenRealtimeTtsSession;
import com.tingyao.ai.newapi.domain.relay.realtime.billing.RealtimeAudioTokenEstimator;
import com.tingyao.ai.newapi.domain.relay.realtime.billing.RealtimeBillingCoordinator;
import com.tingyao.ai.newapi.domain.relay.realtime.billing.RealtimeBillingSession;
import com.tingyao.ai.newapi.domain.relay.realtime.model.RealtimeRouteContext;
import com.tingyao.ai.newapi.domain.relay.realtime.session.RealtimeTtsAudioListener;
import com.tingyao.ai.newapi.domain.relay.realtime.session.RealtimeTtsRelaySession;
import org.springframework.stereotype.Service;

/** 使用已选中的 Ali 渠道编排 Qwen-TTS-Realtime 会话。 */
@Service
public class QwenRealtimeTtsSessionOrchestrator {
    private final QwenRealtimeTtsChannelConfigResolver configResolver;
    private final QwenRealtimeTtsClient ttsClient;
    private final RealtimeBillingCoordinator billingCoordinator;
    private final RealtimeAudioTokenEstimator tokenEstimator;
    private final ChannelDisableTrigger channelDisableTrigger;

    public QwenRealtimeTtsSessionOrchestrator(QwenRealtimeTtsChannelConfigResolver configResolver,
                                               QwenRealtimeTtsClient ttsClient,
                                               RealtimeBillingCoordinator billingCoordinator,
                                               RealtimeAudioTokenEstimator tokenEstimator,
                                               ChannelDisableTrigger channelDisableTrigger) {
        this.configResolver = configResolver; this.ttsClient = ttsClient; this.billingCoordinator = billingCoordinator;
        this.tokenEstimator = tokenEstimator; this.channelDisableTrigger = channelDisableTrigger;
    }

    public RealtimeTtsRelaySession open(RealtimeRouteContext routeContext, String sessionId,
                                        RealtimeTtsAudioListener listener) {
        QwenRealtimeTtsChannelConfig config = configResolver.resolve(routeContext);
        RealtimeBillingSession billing = billingCoordinator.openSession(sessionId, routeContext);
        QwenRealtimeTtsRelaySession relay = new QwenRealtimeTtsRelaySession(routeContext, billing, tokenEstimator,
                listener, channelDisableTrigger);
        try {
            QwenRealtimeTtsSession upstream = ttsClient.open(config, relay);
            relay.attachUpstreamSession(upstream);
            upstream.start();
            return relay;
        } catch (RuntimeException exception) {
            relay.close();
            if (!(exception instanceof BusinessException businessException)
                    || ErrorCode.BAD_GATEWAY.equals(businessException.getErrorCode())) {
                channelDisableTrigger.triggerAsync(routeContext.getSelectedChannel(), false, null, exception);
            }
            throw exception;
        }
    }
}
