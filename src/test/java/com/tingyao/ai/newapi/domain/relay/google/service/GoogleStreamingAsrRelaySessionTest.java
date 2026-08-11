package com.tingyao.ai.newapi.domain.relay.google.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.google.cloud.speech.v2.StreamingRecognizeResponse;
import com.tingyao.ai.newapi.common.context.TokenContext;
import com.tingyao.ai.newapi.domain.channel.affinity.ChannelAffinityPreselectResult;
import com.tingyao.ai.newapi.domain.channel.disable.ChannelDisableTrigger;
import com.tingyao.ai.newapi.domain.relay.realtime.billing.RealtimeBillingSession;
import com.tingyao.ai.newapi.domain.relay.realtime.event.RealtimeAsrEventListener;
import com.tingyao.ai.newapi.domain.relay.realtime.model.RealtimeRouteContext;
import com.tingyao.ai.newapi.domain.relay.google.transport.GoogleStreamingAsrSession;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.entity.ChannelEntity;
import org.junit.jupiter.api.Test;

class GoogleStreamingAsrRelaySessionTest {

    @Test
    void shouldStopRetryEligibilityAfterVoiceActivityEvent() {
        RealtimeAsrEventListener downstreamListener = mock(RealtimeAsrEventListener.class);
        GoogleStreamingAsrRelaySession session = new GoogleStreamingAsrRelaySession(routeContext(),
                mock(RealtimeBillingSession.class), downstreamListener, mock(ChannelDisableTrigger.class),
                new GoogleStreamingAsrResponseMapper());

        session.onResponse(StreamingRecognizeResponse.newBuilder()
                .setSpeechEventType(StreamingRecognizeResponse.SpeechEventType.SPEECH_ACTIVITY_BEGIN)
                .build());

        assertThat(session.canRetryBeforeMedia()).isFalse();
        verify(downstreamListener).onEvent(any());
    }

    @Test
    void shouldNotDisableChannelWhenCallerClosesSession() {
        RealtimeAsrEventListener downstreamListener = mock(RealtimeAsrEventListener.class);
        ChannelDisableTrigger channelDisableTrigger = mock(ChannelDisableTrigger.class);
        GoogleStreamingAsrSession upstreamSession = mock(GoogleStreamingAsrSession.class);
        GoogleStreamingAsrRelaySession session = new GoogleStreamingAsrRelaySession(routeContext(),
                mock(RealtimeBillingSession.class), downstreamListener, channelDisableTrigger,
                new GoogleStreamingAsrResponseMapper());
        session.attachUpstreamSession(upstreamSession);

        session.close();
        session.onError(new IllegalStateException("caller cancellation callback"));

        verify(upstreamSession).close();
        verify(channelDisableTrigger, never()).triggerAsync(any(), any(Boolean.class), any(), any());
        verify(downstreamListener, never()).onError(any());
    }

    private RealtimeRouteContext routeContext() {
        ChannelEntity channel = new ChannelEntity();
        channel.setId(1001);
        channel.setType(1);
        TokenContext tokenContext = new TokenContext(10, 20, "token", 1000, 0, false, false, "", "default",
                false, null, 0L, false);
        return new RealtimeRouteContext(tokenContext, "default", "google-stt", "chirp_3", 0, null, channel,
                ChannelAffinityPreselectResult.empty());
    }
}
