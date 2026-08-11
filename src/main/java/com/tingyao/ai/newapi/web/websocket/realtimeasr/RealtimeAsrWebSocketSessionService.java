package com.tingyao.ai.newapi.web.websocket.realtimeasr;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.tingyao.ai.newapi.common.context.TokenContext;
import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.domain.relay.realtime.event.RealtimeAsrEvent;
import com.tingyao.ai.newapi.domain.relay.realtime.event.RealtimeAsrEventListener;
import com.tingyao.ai.newapi.domain.relay.realtime.event.RealtimeAsrEventType;
import com.tingyao.ai.newapi.domain.relay.realtime.model.RealtimeRouteRequest;
import com.tingyao.ai.newapi.domain.relay.realtime.session.RealtimeAsrRelaySession;
import com.tingyao.ai.newapi.domain.relay.realtime.session.RealtimeAsrSessionRouter;
import java.io.IOException;
import java.util.Base64;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import org.springframework.stereotype.Service;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;

/** 编排流式 ASR WebSocket 的客户端事件、Google 会话与终态收尾。 */
@Service
public class RealtimeAsrWebSocketSessionService {

    private static final String REQUEST_PATH = "/v1/audio/transcriptions/realtime";
    private static final int PCM16_SAMPLE_RATE_HERTZ = 16_000;
    private static final int MAX_GOOGLE_AUDIO_BYTES = 15_360;

    private final ObjectMapper objectMapper;
    private final RealtimeAsrSessionRouter sessionRouter;
    private final ConcurrentMap<String, RealtimeAsrWebSocketSessionState> sessions = new ConcurrentHashMap<>();

    public RealtimeAsrWebSocketSessionService(ObjectMapper objectMapper,
                                               RealtimeAsrSessionRouter sessionRouter) {
        this.objectMapper = objectMapper;
        this.sessionRouter = sessionRouter;
    }

    public void open(WebSocketSession webSocketSession, TokenContext tokenContext) {
        RealtimeAsrWebSocketSessionState state = new RealtimeAsrWebSocketSessionState(webSocketSession, tokenContext);
        sessions.put(webSocketSession.getId(), state);
        ObjectNode event = event("session.created");
        ObjectNode sessionNode = event.putObject("session");
        sessionNode.put("id", webSocketSession.getId());
        sessionNode.put("type", "transcription");
        send(state, event);
    }

    public void handleTextMessage(WebSocketSession webSocketSession, String payload) {
        RealtimeAsrWebSocketSessionState state = sessions.get(webSocketSession.getId());
        if (state == null) {
            return;
        }
        try {
            JsonNode event = objectMapper.readTree(payload);
            String eventType = requiredText(event, "type");
            switch (eventType) {
                case "session.update" -> initializeSession(state, event);
                case "input_audio_buffer.append" -> appendAudio(state, event);
                case "session.finish" -> finishInput(state);
                case "input_audio_buffer.commit" -> sendError(state, "unsupported_realtime_event",
                        "input_audio_buffer.commit is not supported when server VAD is enabled");
                default -> sendError(state, "unsupported_realtime_event", "Unsupported realtime event: " + eventType);
            }
        } catch (BusinessException exception) {
            sendError(state, "invalid_request_error", exception.getMessage());
        } catch (Exception exception) {
            sendError(state, "invalid_request_error", "Realtime ASR event is invalid");
        }
    }

    public void close(WebSocketSession webSocketSession) {
        RealtimeAsrWebSocketSessionState state = sessions.remove(webSocketSession.getId());
        if (state != null) {
            state.close();
        }
    }

    private void initializeSession(RealtimeAsrWebSocketSessionState state, JsonNode event) {
        if (state.getRelaySession() != null) {
            throw new BusinessException(ErrorCode.BUSINESS_ERROR, "Realtime ASR session is already initialized");
        }
        JsonNode sessionNode = event.path("session");
        if (!"transcription".equals(readText(sessionNode, "type", "transcription"))) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Realtime ASR only supports transcription sessions");
        }
        JsonNode audioInputNode = sessionNode.path("audio").path("input");
        String model = resolveModel(sessionNode, audioInputNode);
        validateAudioFormat(audioInputNode.path("format"));
        RealtimeRouteRequest routeRequest = new RealtimeRouteRequest(model, REQUEST_PATH, sessionNode, Map.of(), 0, null);
        String language = readText(audioInputNode.path("input_audio_transcription"), "language", null);
        RealtimeAsrRelaySession relaySession = sessionRouter.open(state.getTokenContext(), routeRequest,
                state.getWebSocketSession().getId(), language, listener(state));
        try {
            state.attachRelaySession(relaySession, routeRequest);
        } catch (RuntimeException exception) {
            relaySession.close();
            throw exception;
        }
        ObjectNode response = event("session.updated");
        ObjectNode responseSession = response.putObject("session");
        responseSession.put("id", state.getWebSocketSession().getId());
        responseSession.put("type", "transcription");
        responseSession.put("model", model);
        send(state, response);
    }

    private void appendAudio(RealtimeAsrWebSocketSessionState state, JsonNode event) {
        RealtimeAsrRelaySession relaySession = requireRelaySession(state);
        if (state.isRetrying()) {
            throw new BusinessException(ErrorCode.BUSINESS_ERROR, "Realtime ASR upstream is reconnecting");
        }
        if (state.isInputFinished()) {
            throw new BusinessException(ErrorCode.BUSINESS_ERROR, "Realtime ASR input is already finished");
        }
        String encodedAudio = requiredText(event, "audio");
        byte[] audioBytes;
        try {
            audioBytes = Base64.getDecoder().decode(encodedAudio);
        } catch (IllegalArgumentException exception) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Realtime ASR audio must be valid base64 PCM16");
        }
        if (audioBytes.length > MAX_GOOGLE_AUDIO_BYTES) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Realtime ASR audio chunk exceeds 15360 bytes");
        }
        relaySession.appendAudio(audioBytes, PCM16_SAMPLE_RATE_HERTZ, 1);
    }

    private void finishInput(RealtimeAsrWebSocketSessionState state) {
        RealtimeAsrRelaySession relaySession = requireRelaySession(state);
        if (!state.markInputFinished()) {
            throw new BusinessException(ErrorCode.BUSINESS_ERROR, "Realtime ASR input is already finished");
        }
        relaySession.endInput();
    }

    private RealtimeAsrEventListener listener(RealtimeAsrWebSocketSessionState state) {
        return new RealtimeAsrEventListener() {
            @Override
            public void onEvent(RealtimeAsrEvent asrEvent) {
                sendAsrEvent(state, asrEvent);
            }

            @Override
            public void onError(Throwable throwable) {
                retryOrReportUpstreamFailure(state);
            }

            @Override
            public void onCompleted() {
                send(state, event("session.finished"));
                close(state);
            }
        };
    }

    private void sendAsrEvent(RealtimeAsrWebSocketSessionState state, RealtimeAsrEvent asrEvent) {
        ObjectNode event;
        if (RealtimeAsrEventType.SPEECH_STARTED.equals(asrEvent.getType())) {
            state.beginTranscriptItem();
            event = event("input_audio_buffer.speech_started");
            event.put("audio_start_ms", asrEvent.getOffsetMillis());
        } else if (RealtimeAsrEventType.SPEECH_STOPPED.equals(asrEvent.getType())) {
            event = event("input_audio_buffer.speech_stopped");
            event.put("audio_end_ms", asrEvent.getOffsetMillis());
        } else if (RealtimeAsrEventType.TRANSCRIPT_PARTIAL.equals(asrEvent.getType())) {
            event = transcriptEvent(state, "conversation.item.input_audio_transcription.delta");
            event.put("delta", asrEvent.getTranscript());
        } else {
            event = transcriptEvent(state, "conversation.item.input_audio_transcription.completed");
            event.put("transcript", asrEvent.getTranscript());
            state.completeTranscriptItem();
        }
        send(state, event);
    }

    private ObjectNode transcriptEvent(RealtimeAsrWebSocketSessionState state, String type) {
        ObjectNode event = event(type);
        event.put("item_id", state.currentTranscriptItemId());
        event.put("content_index", 0);
        return event;
    }

    private RealtimeAsrRelaySession requireRelaySession(RealtimeAsrWebSocketSessionState state) {
        RealtimeAsrRelaySession relaySession = state.getRelaySession();
        if (relaySession == null) {
            throw new BusinessException(ErrorCode.BUSINESS_ERROR, "Realtime ASR session.update is required first");
        }
        return relaySession;
    }

    private void retryOrReportUpstreamFailure(RealtimeAsrWebSocketSessionState state) {
        RealtimeAsrRelaySession failedSession = state.beginAsynchronousRetry();
        if (failedSession == null) {
            sendError(state, "upstream_error", "Realtime ASR upstream connection failed");
            close(state);
            return;
        }
        try {
            RealtimeRouteRequest routeRequest = state.getRouteRequest();
            RealtimeAsrRelaySession replacementSession = sessionRouter.open(state.getTokenContext(), routeRequest,
                    state.getWebSocketSession().getId(), null, listener(state));
            state.replaceRelaySession(failedSession, replacementSession);
            failedSession.close();
            ObjectNode event = event("session.updated");
            event.put("reconnected", true);
            send(state, event);
        } catch (RuntimeException exception) {
            sendError(state, "upstream_error", "Realtime ASR upstream connection failed");
            close(state);
        } finally {
            state.completeAsynchronousRetry();
        }
    }

    private String resolveModel(JsonNode sessionNode, JsonNode audioInputNode) {
        String model = readText(sessionNode, "model", null);
        if (model != null) {
            return model;
        }
        return requiredText(audioInputNode.path("transcription"), "model");
    }

    private void validateAudioFormat(JsonNode formatNode) {
        String formatType = readText(formatNode, "type", "pcm16");
        int sampleRate = formatNode.path("rate").asInt(PCM16_SAMPLE_RATE_HERTZ);
        int channelCount = formatNode.path("channels").asInt(1);
        if (!("pcm16".equals(formatType) || "audio/pcm".equals(formatType))
                || sampleRate != PCM16_SAMPLE_RATE_HERTZ || channelCount != 1) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT,
                    "Realtime ASR only supports 16kHz mono PCM16 input");
        }
    }

    private String requiredText(JsonNode node, String fieldName) {
        String value = readText(node, fieldName, null);
        if (value == null || value.isBlank()) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Realtime ASR " + fieldName + " is required");
        }
        return value;
    }

    private String readText(JsonNode node, String fieldName, String defaultValue) {
        JsonNode fieldNode = node.get(fieldName);
        if (fieldNode == null || fieldNode.isNull() || fieldNode.asText().isBlank()) {
            return defaultValue;
        }
        return fieldNode.asText().trim();
    }

    private ObjectNode event(String type) {
        ObjectNode event = objectMapper.createObjectNode();
        event.put("type", type);
        return event;
    }

    private void sendError(RealtimeAsrWebSocketSessionState state, String code, String message) {
        ObjectNode event = event("error");
        ObjectNode error = event.putObject("error");
        error.put("type", "invalid_request_error");
        error.put("code", code);
        error.put("message", message);
        send(state, event);
    }

    private void close(RealtimeAsrWebSocketSessionState state) {
        sessions.remove(state.getWebSocketSession().getId(), state);
        state.close();
    }

    private void send(RealtimeAsrWebSocketSessionState state, ObjectNode event) {
        WebSocketSession webSocketSession = state.getWebSocketSession();
        if (!webSocketSession.isOpen()) {
            return;
        }
        try {
            synchronized (webSocketSession) {
                if (webSocketSession.isOpen()) {
                    webSocketSession.sendMessage(new TextMessage(objectMapper.writeValueAsString(event)));
                }
            }
        } catch (IOException exception) {
            close(state);
        }
    }
}
