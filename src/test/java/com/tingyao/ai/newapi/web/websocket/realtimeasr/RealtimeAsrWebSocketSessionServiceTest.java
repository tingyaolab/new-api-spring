package com.tingyao.ai.newapi.web.websocket.realtimeasr;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.common.context.TokenContext;
import com.tingyao.ai.newapi.domain.relay.realtime.session.RealtimeAsrRelaySession;
import com.tingyao.ai.newapi.domain.relay.realtime.session.RealtimeAsrSessionRouter;
import com.tingyao.ai.newapi.domain.relay.realtime.event.RealtimeAsrEvent;
import com.tingyao.ai.newapi.domain.relay.realtime.event.RealtimeAsrEventListener;
import com.tingyao.ai.newapi.domain.relay.realtime.event.RealtimeAsrEventType;
import com.tingyao.ai.newapi.domain.relay.realtime.model.RealtimeRouteRequest;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;

class RealtimeAsrWebSocketSessionServiceTest {

    @Test
    void shouldRouteAudioAndMapAsrEvents() throws Exception {
        RealtimeAsrSessionRouter orchestrator = mock(RealtimeAsrSessionRouter.class);
        RealtimeAsrRelaySession relaySession = mock(RealtimeAsrRelaySession.class);
        WebSocketSession webSocketSession = mock(WebSocketSession.class);
        when(webSocketSession.getId()).thenReturn("websocket-1");
        when(webSocketSession.isOpen()).thenReturn(true);
        when(orchestrator.open(any(), any(), eq("websocket-1"), any(), any()))
                .thenReturn(relaySession);
        RealtimeAsrWebSocketSessionService service = new RealtimeAsrWebSocketSessionService(new ObjectMapper(),
                orchestrator);

        service.open(webSocketSession, tokenContext());
        service.handleTextMessage(webSocketSession, """
                {"type":"session.update","session":{"type":"transcription","model":"google-stt",
                "audio":{"input":{"format":{"type":"audio/pcm","rate":16000,"channels":1}}}}}
                """);
        service.handleTextMessage(webSocketSession, """
                {"type":"input_audio_buffer.append","audio":"AQID"}
                """);

        ArgumentCaptor<RealtimeRouteRequest> requestCaptor = ArgumentCaptor.forClass(RealtimeRouteRequest.class);
        ArgumentCaptor<RealtimeAsrEventListener> listenerCaptor = ArgumentCaptor.forClass(RealtimeAsrEventListener.class);
        verify(orchestrator).open(any(), requestCaptor.capture(), eq("websocket-1"), any(),
                listenerCaptor.capture());
        assertThat(requestCaptor.getValue().getRequestPath()).isEqualTo("/v1/audio/transcriptions/realtime");
        assertThat(requestCaptor.getValue().getModel()).isEqualTo("google-stt");
        verify(relaySession).appendAudio(new byte[] {1, 2, 3}, 16000, 1);

        listenerCaptor.getValue().onEvent(new RealtimeAsrEvent(RealtimeAsrEventType.SPEECH_STARTED, null, 120L));
        listenerCaptor.getValue().onEvent(new RealtimeAsrEvent(RealtimeAsrEventType.TRANSCRIPT_FINAL,
                "final transcript", 340L));

        List<String> eventPayloads = sentPayloads(webSocketSession);
        assertThat(eventPayloads).anyMatch(payload -> payload.contains("session.created"));
        assertThat(eventPayloads).anyMatch(payload -> payload.contains("session.updated"));
        assertThat(eventPayloads).anyMatch(payload -> payload.contains("speech_started"));
        assertThat(eventPayloads).anyMatch(payload -> payload.contains("final transcript"));
    }

    @Test
    void shouldRejectManualCommitAndCloseRelayOnDisconnect() throws Exception {
        RealtimeAsrSessionRouter orchestrator = mock(RealtimeAsrSessionRouter.class);
        RealtimeAsrRelaySession relaySession = mock(RealtimeAsrRelaySession.class);
        WebSocketSession webSocketSession = mock(WebSocketSession.class);
        when(webSocketSession.getId()).thenReturn("websocket-2");
        when(webSocketSession.isOpen()).thenReturn(true);
        when(orchestrator.open(any(), any(), any(), any(), any()))
                .thenReturn(relaySession);
        RealtimeAsrWebSocketSessionService service = new RealtimeAsrWebSocketSessionService(new ObjectMapper(),
                orchestrator);

        service.open(webSocketSession, tokenContext());
        service.handleTextMessage(webSocketSession, """
                {"type":"session.update","session":{"model":"google-stt",
                "audio":{"input":{"format":{"type":"pcm16"}}}}}
                """);
        service.handleTextMessage(webSocketSession, """
                {"type":"input_audio_buffer.commit"}
                """);
        service.close(webSocketSession);

        assertThat(sentPayloads(webSocketSession)).anyMatch(payload -> payload.contains("unsupported_realtime_event"));
        verify(relaySession).close();
    }

    @Test
    void shouldReconnectOnceWhenUpstreamFailsBeforeAudioIsSent() throws Exception {
        RealtimeAsrSessionRouter orchestrator = mock(RealtimeAsrSessionRouter.class);
        RealtimeAsrRelaySession firstRelaySession = mock(RealtimeAsrRelaySession.class);
        RealtimeAsrRelaySession replacementRelaySession = mock(RealtimeAsrRelaySession.class);
        WebSocketSession webSocketSession = mock(WebSocketSession.class);
        when(webSocketSession.getId()).thenReturn("websocket-3");
        when(webSocketSession.isOpen()).thenReturn(true);
        when(firstRelaySession.canRetryBeforeMedia()).thenReturn(true);
        when(orchestrator.open(any(), any(), eq("websocket-3"), any(), any()))
                .thenReturn(firstRelaySession, replacementRelaySession);
        RealtimeAsrWebSocketSessionService service = new RealtimeAsrWebSocketSessionService(new ObjectMapper(),
                orchestrator);

        service.open(webSocketSession, tokenContext());
        service.handleTextMessage(webSocketSession, """
                {"type":"session.update","session":{"model":"google-stt",
                "audio":{"input":{"format":{"type":"pcm16"}}}}}
                """);
        ArgumentCaptor<RealtimeAsrEventListener> listenerCaptor = ArgumentCaptor.forClass(RealtimeAsrEventListener.class);
        verify(orchestrator).open(any(), any(), eq("websocket-3"), any(), listenerCaptor.capture());

        listenerCaptor.getValue().onError(new IllegalStateException("pre-media upstream failure"));

        verify(orchestrator, times(2)).open(any(), any(), eq("websocket-3"), any(), any());
        verify(firstRelaySession).close();
        assertThat(sentPayloads(webSocketSession)).anyMatch(payload -> payload.contains("\"reconnected\":true"));
    }

    @Test
    void shouldNotReconnectWhenUpstreamFailsAfterAudioIsSent() throws Exception {
        RealtimeAsrSessionRouter orchestrator = mock(RealtimeAsrSessionRouter.class);
        RealtimeAsrRelaySession relaySession = mock(RealtimeAsrRelaySession.class);
        WebSocketSession webSocketSession = mock(WebSocketSession.class);
        when(webSocketSession.getId()).thenReturn("websocket-4");
        when(webSocketSession.isOpen()).thenReturn(true);
        when(relaySession.canRetryBeforeMedia()).thenReturn(false);
        when(orchestrator.open(any(), any(), eq("websocket-4"), any(), any()))
                .thenReturn(relaySession);
        RealtimeAsrWebSocketSessionService service = new RealtimeAsrWebSocketSessionService(new ObjectMapper(),
                orchestrator);

        service.open(webSocketSession, tokenContext());
        service.handleTextMessage(webSocketSession, """
                {"type":"session.update","session":{"model":"google-stt",
                "audio":{"input":{"format":{"type":"pcm16"}}}}}
                """);
        ArgumentCaptor<RealtimeAsrEventListener> listenerCaptor = ArgumentCaptor.forClass(RealtimeAsrEventListener.class);
        verify(orchestrator).open(any(), any(), eq("websocket-4"), any(), listenerCaptor.capture());
        service.handleTextMessage(webSocketSession, """
                {"type":"input_audio_buffer.append","audio":"AQID"}
                """);

        listenerCaptor.getValue().onError(new IllegalStateException("post-media upstream failure"));

        verify(orchestrator, times(1)).open(any(), any(), eq("websocket-4"), any(), any());
        verify(relaySession).appendAudio(new byte[] {1, 2, 3}, 16000, 1);
        verify(relaySession).close();
        assertThat(sentPayloads(webSocketSession)).anyMatch(payload -> payload.contains("upstream_error"));
    }

    private List<String> sentPayloads(WebSocketSession webSocketSession) throws Exception {
        ArgumentCaptor<TextMessage> messageCaptor = ArgumentCaptor.forClass(TextMessage.class);
        verify(webSocketSession, atLeastOnce()).sendMessage(messageCaptor.capture());
        List<String> payloads = new ArrayList<>();
        for (TextMessage message : messageCaptor.getAllValues()) {
            payloads.add(new String(message.asBytes(), StandardCharsets.UTF_8));
        }
        return payloads;
    }

    private TokenContext tokenContext() {
        return new TokenContext(10, 20, "token", 1000, 0, false, false, "", "default", false,
                null, 0L, false);
    }
}
