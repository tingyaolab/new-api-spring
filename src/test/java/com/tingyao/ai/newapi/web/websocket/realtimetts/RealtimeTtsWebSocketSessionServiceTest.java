package com.tingyao.ai.newapi.web.websocket.realtimetts;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.common.context.TokenContext;
import com.tingyao.ai.newapi.domain.relay.realtime.model.RealtimeRouteRequest;
import com.tingyao.ai.newapi.domain.relay.realtime.session.RealtimeTtsAudioListener;
import com.tingyao.ai.newapi.domain.relay.realtime.session.RealtimeTtsRelaySession;
import com.tingyao.ai.newapi.domain.relay.realtime.session.RealtimeTtsSessionRouter;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.web.socket.BinaryMessage;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketMessage;
import org.springframework.web.socket.WebSocketSession;

class RealtimeTtsWebSocketSessionServiceTest {

    @Test
    void shouldRouteTextAndSendPcmAudio() throws Exception {
        RealtimeTtsSessionRouter sessionRouter = mock(RealtimeTtsSessionRouter.class);
        RealtimeTtsRelaySession relaySession = mock(RealtimeTtsRelaySession.class);
        WebSocketSession socket = socket("tts-1", true);
        when(sessionRouter.open(any(), any(), eq("tts-1"), any())).thenReturn(relaySession);
        RealtimeTtsWebSocketSessionService service = new RealtimeTtsWebSocketSessionService(new ObjectMapper(), sessionRouter);

        service.open(socket, tokenContext());
        service.handleTextMessage(socket, "{\"type\":\"session.update\",\"session\":{\"type\":\"tts\",\"model\":\"google-tts\"}}");
        service.handleTextMessage(socket, "{\"type\":\"input_text_buffer.append\",\"text\":\"hello\"}");
        service.handleTextMessage(socket, "{\"type\":\"session.finish\"}");

        ArgumentCaptor<RealtimeRouteRequest> requestCaptor = ArgumentCaptor.forClass(RealtimeRouteRequest.class);
        ArgumentCaptor<RealtimeTtsAudioListener> listenerCaptor = ArgumentCaptor.forClass(RealtimeTtsAudioListener.class);
        verify(sessionRouter).open(any(), requestCaptor.capture(), eq("tts-1"), listenerCaptor.capture());
        assertThat(requestCaptor.getValue().getRequestPath()).isEqualTo("/v1/audio/speech/realtime");
        verify(relaySession).appendText("hello");
        verify(relaySession).endInput();

        listenerCaptor.getValue().onAudioChunk(new byte[] {1, 2, 3});
        assertThat(binaryPayloads(socket).getFirst()).containsExactly((byte) 1, (byte) 2, (byte) 3);
        assertThat(textPayloads(socket)).anyMatch(payload -> payload.contains("session.created"));
        assertThat(textPayloads(socket)).anyMatch(payload -> payload.contains("session.updated"));
    }

    @Test
    void shouldCloseRelayWhenClientDisconnects() {
        RealtimeTtsRelaySession relaySession = mock(RealtimeTtsRelaySession.class);
        RealtimeTtsSessionRouter sessionRouter = mock(RealtimeTtsSessionRouter.class);
        WebSocketSession socket = socket("tts-2", true);
        when(sessionRouter.open(any(), any(), eq("tts-2"), any())).thenReturn(relaySession);
        RealtimeTtsWebSocketSessionService service = new RealtimeTtsWebSocketSessionService(new ObjectMapper(), sessionRouter);

        service.open(socket, tokenContext());
        service.handleTextMessage(socket, "{\"type\":\"session.update\",\"session\":{\"model\":\"google-tts\"}}");
        service.close(socket);

        verify(relaySession).close();
    }

    private WebSocketSession socket(String id, boolean open) {
        WebSocketSession socket = mock(WebSocketSession.class);
        when(socket.getId()).thenReturn(id);
        when(socket.isOpen()).thenReturn(open);
        return socket;
    }

    private List<byte[]> binaryPayloads(WebSocketSession socket) throws Exception {
        List<byte[]> payloads = new ArrayList<>();
        for (WebSocketMessage<?> message : sentMessages(socket)) {
            if (message instanceof BinaryMessage binaryMessage) {
                ByteBuffer buffer = binaryMessage.getPayload();
                byte[] bytes = new byte[buffer.remaining()];
                buffer.get(bytes);
                payloads.add(bytes);
            }
        }
        return payloads;
    }

    private List<String> textPayloads(WebSocketSession socket) throws Exception {
        List<String> payloads = new ArrayList<>();
        for (WebSocketMessage<?> message : sentMessages(socket)) {
            if (message instanceof TextMessage textMessage) {
                payloads.add(new String(textMessage.asBytes(), StandardCharsets.UTF_8));
            }
        }
        return payloads;
    }

    private List<WebSocketMessage<?>> sentMessages(WebSocketSession socket) throws Exception {
        ArgumentCaptor<WebSocketMessage<?>> captor = ArgumentCaptor.forClass(WebSocketMessage.class);
        verify(socket, atLeastOnce()).sendMessage(captor.capture());
        return captor.getAllValues();
    }

    private TokenContext tokenContext() {
        return new TokenContext(10, 20, "token", 1000, 0, false, false, "", "default", false,
                null, 0L, false);
    }
}
