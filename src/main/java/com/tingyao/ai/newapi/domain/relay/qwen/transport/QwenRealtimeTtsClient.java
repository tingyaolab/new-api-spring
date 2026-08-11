package com.tingyao.ai.newapi.domain.relay.qwen.transport;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.domain.channel.ali.realtime.tts.config.QwenRealtimeTtsChannelConfig;
import com.tingyao.ai.newapi.domain.relay.realtime.session.RealtimeTtsAudioListener;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.WebSocket;
import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import org.springframework.stereotype.Component;

/** Qwen-TTS-Realtime 的 JDK 原生 WebSocket 客户端，不依赖 DashScope SDK。 */
@Component
public class QwenRealtimeTtsClient {

    private static final int CONNECT_TIMEOUT_SECONDS = 30;

    private final HttpClient upstreamHttpClient;
    private final ObjectMapper objectMapper;
    private final QwenRealtimeTtsResponseMapper responseMapper;

    public QwenRealtimeTtsClient(HttpClient upstreamHttpClient, ObjectMapper objectMapper,
                                 QwenRealtimeTtsResponseMapper responseMapper) {
        this.upstreamHttpClient = upstreamHttpClient;
        this.objectMapper = objectMapper;
        this.responseMapper = responseMapper;
    }

    public QwenRealtimeTtsSession open(QwenRealtimeTtsChannelConfig config, RealtimeTtsAudioListener listener) {
        validate(config, listener);
        try {
            WebSocket.Builder builder = upstreamHttpClient.newWebSocketBuilder()
                    .connectTimeout(Duration.ofSeconds(CONNECT_TIMEOUT_SECONDS))
                    .header("Authorization", "Bearer " + config.getApiKey());
            if (config.getWorkspaceId() != null && !config.getWorkspaceId().isBlank()) {
                builder.header("X-DashScope-WorkSpace", config.getWorkspaceId());
            }
            WebSocket webSocket = builder.buildAsync(URI.create(config.getEndpoint()), new ResponseListener(listener))
                    .get(CONNECT_TIMEOUT_SECONDS, TimeUnit.SECONDS);
            return new Session(webSocket, config, listener);
        } catch (Exception exception) {
            throw new BusinessException(ErrorCode.BAD_GATEWAY, "Qwen realtime TTS upstream connection failed");
        }
    }

    private void validate(QwenRealtimeTtsChannelConfig config, RealtimeTtsAudioListener listener) {
        if (config == null || isBlank(config.getEndpoint()) || isBlank(config.getApiKey()) || isBlank(config.getVoice())) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Qwen realtime TTS config is incomplete");
        }
        if (listener == null) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Qwen realtime TTS listener is required");
        }
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private class Session implements QwenRealtimeTtsSession {

        private final WebSocket webSocket;
        private final QwenRealtimeTtsChannelConfig config;
        private final RealtimeTtsAudioListener listener;
        private final AtomicBoolean started = new AtomicBoolean();
        private final AtomicBoolean closed = new AtomicBoolean();

        private Session(WebSocket webSocket, QwenRealtimeTtsChannelConfig config, RealtimeTtsAudioListener listener) {
            this.webSocket = webSocket;
            this.config = config;
            this.listener = listener;
        }

        @Override
        public void start() {
            if (!started.compareAndSet(false, true)) {
                throw new BusinessException(ErrorCode.BUSINESS_ERROR, "Qwen realtime TTS session is already started");
            }
            ObjectNode event = event("session.update");
            ObjectNode session = event.putObject("session");
            session.put("voice", config.getVoice());
            session.put("mode", "server_commit");
            session.put("response_format", "pcm");
            session.put("sample_rate", 24_000);
            send(event);
        }

        @Override
        public void appendText(String text) {
            ensureActive();
            if (isBlank(text)) return;
            ObjectNode event = event("input_text_buffer.append");
            event.put("text", text);
            send(event);
        }

        @Override
        public void endInput() {
            ensureActive();
            send(event("session.finish"));
        }

        @Override
        public void close() {
            if (closed.compareAndSet(false, true)) {
                webSocket.sendClose(WebSocket.NORMAL_CLOSURE, "session closed");
            }
        }

        private ObjectNode event(String type) {
            ObjectNode event = objectMapper.createObjectNode();
            event.put("event_id", UUID.randomUUID().toString());
            event.put("type", type);
            return event;
        }

        private void send(ObjectNode event) {
            try {
                webSocket.sendText(objectMapper.writeValueAsString(event), true).join();
            } catch (Exception exception) {
                BusinessException failure = new BusinessException(ErrorCode.BAD_GATEWAY,
                        "Qwen realtime TTS upstream write failed");
                listener.onError(failure);
                throw failure;
            }
        }

        private void ensureActive() {
            if (!started.get() || closed.get()) {
                throw new BusinessException(ErrorCode.BUSINESS_ERROR, "Qwen realtime TTS session is closed");
            }
        }
    }

    private class ResponseListener implements WebSocket.Listener {

        private final RealtimeTtsAudioListener listener;
        private final StringBuilder messageBuffer = new StringBuilder();
        private final AtomicBoolean completed = new AtomicBoolean();

        private ResponseListener(RealtimeTtsAudioListener listener) {
            this.listener = listener;
        }

        @Override
        public void onOpen(WebSocket webSocket) {
            webSocket.request(1);
        }

        @Override
        public CompletionStage<?> onText(WebSocket webSocket, CharSequence data, boolean last) {
            messageBuffer.append(data);
            if (last) {
                handleMessage(messageBuffer.toString());
                messageBuffer.setLength(0);
            }
            webSocket.request(1);
            return CompletableFuture.completedFuture(null);
        }

        @Override
        public CompletionStage<?> onClose(WebSocket webSocket, int statusCode, String reason) {
            complete();
            return CompletableFuture.completedFuture(null);
        }

        @Override
        public void onError(WebSocket webSocket, Throwable error) {
            if (completed.compareAndSet(false, true)) listener.onError(error);
        }

        private void handleMessage(String payload) {
            try {
                JsonNode response = objectMapper.readTree(payload);
                if ("session.finished".equals(response.path("type").asText())) {
                    complete();
                } else {
                    responseMapper.map(payload, listener);
                }
            } catch (BusinessException exception) {
                listener.onError(exception);
            } catch (Exception exception) {
                listener.onError(new BusinessException(ErrorCode.BAD_GATEWAY,
                        "Qwen realtime TTS upstream response is invalid"));
            }
        }


        private void complete() {
            if (completed.compareAndSet(false, true)) listener.onCompleted();
        }
    }
}
