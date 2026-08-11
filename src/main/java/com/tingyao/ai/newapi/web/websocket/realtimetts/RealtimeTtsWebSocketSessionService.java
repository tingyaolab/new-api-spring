package com.tingyao.ai.newapi.web.websocket.realtimetts;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.tingyao.ai.newapi.common.context.TokenContext;
import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.domain.relay.realtime.model.RealtimeRouteRequest;
import com.tingyao.ai.newapi.domain.relay.realtime.session.RealtimeTtsAudioListener;
import com.tingyao.ai.newapi.domain.relay.realtime.session.RealtimeTtsRelaySession;
import com.tingyao.ai.newapi.domain.relay.realtime.session.RealtimeTtsSessionRouter;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import org.springframework.stereotype.Service;
import org.springframework.web.socket.BinaryMessage;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;

/** 编排流式 TTS 文本输入、二进制 PCM 输出和连接关闭收尾。 */
@Service
public class RealtimeTtsWebSocketSessionService {

    private static final String REQUEST_PATH = "/v1/audio/speech/realtime";
    private final ObjectMapper objectMapper;
    private final RealtimeTtsSessionRouter sessionRouter;
    private final ConcurrentMap<String, RealtimeTtsWebSocketSessionState> sessions = new ConcurrentHashMap<>();

    public RealtimeTtsWebSocketSessionService(ObjectMapper objectMapper,
                                              RealtimeTtsSessionRouter sessionRouter) {
        this.objectMapper = objectMapper;
        this.sessionRouter = sessionRouter;
    }

    public void open(WebSocketSession socket, TokenContext tokenContext) {
        RealtimeTtsWebSocketSessionState state = new RealtimeTtsWebSocketSessionState(socket, tokenContext);
        sessions.put(socket.getId(), state);
        ObjectNode event = event("session.created");
        event.putObject("session").put("id", socket.getId()).put("type", "tts");
        sendText(state, event);
    }

    public void handleTextMessage(WebSocketSession socket, String payload) {
        RealtimeTtsWebSocketSessionState state = sessions.get(socket.getId());
        if (state == null) return;
        try {
            JsonNode event = objectMapper.readTree(payload);
            switch (requiredText(event, "type")) {
                case "session.update" -> initialize(state, event.path("session"));
                case "input_text_buffer.append" -> requireSession(state).appendText(requiredText(event, "text"));
                case "session.finish" -> requireSession(state).endInput();
                default -> throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Unsupported realtime event");
            }
        } catch (BusinessException exception) {
            sendError(state, "invalid_request_error", exception.getMessage());
        } catch (Exception exception) {
            sendError(state, "invalid_request_error", "Realtime TTS event is invalid");
        }
    }

    public void close(WebSocketSession socket) {
        RealtimeTtsWebSocketSessionState state = sessions.remove(socket.getId());
        if (state != null) state.close();
    }

    private void initialize(RealtimeTtsWebSocketSessionState state, JsonNode session) {
        if (state.getRelaySession() != null) throw new BusinessException(ErrorCode.BUSINESS_ERROR, "Realtime TTS session is already initialized");
        if (!"tts".equals(readText(session, "type", "tts"))) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Realtime TTS only supports tts sessions");
        }
        String model = requiredText(session, "model");
        RealtimeRouteRequest request = new RealtimeRouteRequest(model, REQUEST_PATH, session, Map.of(), 0, null);
        RealtimeTtsRelaySession relaySession = sessionRouter.open(state.getTokenContext(), request,
                state.getSocket().getId(), listener(state));
        state.setRelaySession(relaySession);
        ObjectNode response = event("session.updated");
        response.putObject("session").put("id", state.getSocket().getId()).put("type", "tts").put("model", model)
                .put("audio_format", "pcm16").put("sample_rate_hz", 24_000);
        sendText(state, response);
    }

    private RealtimeTtsAudioListener listener(RealtimeTtsWebSocketSessionState state) {
        return new RealtimeTtsAudioListener() {
            @Override public void onAudioChunk(byte[] audioBytes) { sendBinary(state, audioBytes); }
            @Override public void onError(Throwable throwable) { sendError(state, "upstream_error", "Realtime TTS upstream failed"); close(state.getSocket()); }
            @Override public void onCompleted() { sendText(state, event("session.finished")); close(state.getSocket()); }
        };
    }

    private RealtimeTtsRelaySession requireSession(RealtimeTtsWebSocketSessionState state) {
        if (state.getRelaySession() == null) throw new BusinessException(ErrorCode.BUSINESS_ERROR, "Realtime TTS session.update is required first");
        return state.getRelaySession();
    }

    private String requiredText(JsonNode node, String field) {
        String value = readText(node, field, null);
        if (value == null) throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Realtime TTS " + field + " is required");
        return value;
    }

    private String readText(JsonNode node, String field, String defaultValue) {
        JsonNode value = node.get(field);
        return value == null || value.isNull() || value.asText().isBlank() ? defaultValue : value.asText().trim();
    }

    private ObjectNode event(String type) { ObjectNode event = objectMapper.createObjectNode(); event.put("type", type); return event; }
    private void sendError(RealtimeTtsWebSocketSessionState state, String code, String message) { ObjectNode event = event("error"); event.putObject("error").put("type", "invalid_request_error").put("code", code).put("message", message); sendText(state, event); }
    private void sendText(RealtimeTtsWebSocketSessionState state, ObjectNode event) { try { synchronized (state.getSocket()) { if (state.getSocket().isOpen()) state.getSocket().sendMessage(new TextMessage(objectMapper.writeValueAsString(event))); } } catch (IOException exception) { close(state.getSocket()); } }
    private void sendBinary(RealtimeTtsWebSocketSessionState state, byte[] audioBytes) {
        try {
            synchronized (state.getSocket()) {
                if (!state.getSocket().isOpen()) {
                    throw new BusinessException(ErrorCode.BAD_GATEWAY, "Realtime TTS client connection is closed");
                }
                state.getSocket().sendMessage(new BinaryMessage(ByteBuffer.wrap(audioBytes)));
            }
        } catch (IOException exception) {
            close(state.getSocket());
            throw new BusinessException(ErrorCode.BAD_GATEWAY, "Realtime TTS audio delivery failed");
        }
    }
}
