package com.tingyao.ai.newapi.domain.relay.qwen.transport;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.domain.channel.ali.realtime.config.QwenRealtimeAsrChannelConfig;
import com.tingyao.ai.newapi.domain.relay.realtime.event.RealtimeAsrEvent;
import com.tingyao.ai.newapi.domain.relay.realtime.event.RealtimeAsrEventListener;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.WebSocket;
import java.nio.ByteBuffer;
import java.time.Duration;
import java.util.Base64;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import org.springframework.stereotype.Component;

/** Qwen-ASR 的 JDK 原生 WebSocket 客户端，不依赖 DashScope SDK。 */
@Component
public class QwenRealtimeAsrClient {

    private static final int CONNECT_TIMEOUT_SECONDS = 30;
    private static final int SAMPLE_RATE_HERTZ = 16_000;

    private final HttpClient upstreamHttpClient;
    private final ObjectMapper objectMapper;
    private final QwenRealtimeAsrResponseMapper responseMapper;

    public QwenRealtimeAsrClient(HttpClient upstreamHttpClient, ObjectMapper objectMapper,
                                 QwenRealtimeAsrResponseMapper responseMapper) {
        this.upstreamHttpClient = upstreamHttpClient;
        this.objectMapper = objectMapper;
        this.responseMapper = responseMapper;
    }

    public QwenRealtimeAsrSession open(QwenRealtimeAsrChannelConfig config, RealtimeAsrEventListener listener) {
        validate(config, listener);
        ResponseListener responseListener = new ResponseListener(listener);
        try {
            WebSocket webSocket = upstreamHttpClient.newWebSocketBuilder()
                    .connectTimeout(Duration.ofSeconds(CONNECT_TIMEOUT_SECONDS))
                    .header("Authorization", "Bearer " + config.getApiKey())
                    .buildAsync(URI.create(config.getEndpoint()), responseListener)
                    .get(CONNECT_TIMEOUT_SECONDS, TimeUnit.SECONDS);
            return new Session(webSocket, config, listener);
        } catch (Exception exception) {
            throw new BusinessException(ErrorCode.BAD_GATEWAY, "Qwen realtime ASR upstream connection failed");
        }
    }

    private void validate(QwenRealtimeAsrChannelConfig config, RealtimeAsrEventListener listener) {
        if (config == null || isBlank(config.getEndpoint()) || isBlank(config.getApiKey()) || isBlank(config.getModel())) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Qwen realtime ASR config is incomplete");
        }
        if (listener == null) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Qwen realtime ASR listener is required");
        }
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private class Session implements QwenRealtimeAsrSession {

        private final WebSocket webSocket;
        private final QwenRealtimeAsrChannelConfig config;
        private final RealtimeAsrEventListener listener;
        private final AtomicBoolean started = new AtomicBoolean();
        private final AtomicBoolean closed = new AtomicBoolean();

        private Session(WebSocket webSocket, QwenRealtimeAsrChannelConfig config, RealtimeAsrEventListener listener) {
            this.webSocket = webSocket;
            this.config = config;
            this.listener = listener;
        }

        @Override
        public void start() {
            if (!started.compareAndSet(false, true)) {
                throw new BusinessException(ErrorCode.BUSINESS_ERROR, "Qwen realtime ASR session is already started");
            }
            ObjectNode event = event("session.update");
            ObjectNode session = event.putObject("session");
            session.put("input_audio_format", "pcm");
            session.put("sample_rate", SAMPLE_RATE_HERTZ);
            if (!isBlank(config.getLanguage())) {
                session.putObject("input_audio_transcription").put("language", config.getLanguage());
            }
            session.putObject("turn_detection").put("type", "server_vad");
            send(event);
        }

        @Override
        public void appendAudio(byte[] audioBytes) {
            ensureActive();
            if (audioBytes == null || audioBytes.length == 0) {
                return;
            }
            ObjectNode event = event("input_audio_buffer.append");
            event.put("audio", Base64.getEncoder().encodeToString(audioBytes));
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
                listener.onError(new BusinessException(ErrorCode.BAD_GATEWAY,
                        "Qwen realtime ASR upstream write failed"));
                throw new BusinessException(ErrorCode.BAD_GATEWAY, "Qwen realtime ASR upstream write failed");
            }
        }

        private void ensureActive() {
            if (!started.get() || closed.get()) {
                throw new BusinessException(ErrorCode.BUSINESS_ERROR, "Qwen realtime ASR session is closed");
            }
        }
    }

    private class ResponseListener implements WebSocket.Listener {

        private final RealtimeAsrEventListener listener;
        private final StringBuilder messageBuffer = new StringBuilder();
        private final AtomicBoolean completed = new AtomicBoolean();

        private ResponseListener(RealtimeAsrEventListener listener) {
            this.listener = listener;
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
        public void onOpen(WebSocket webSocket) {
            webSocket.request(1);
        }

        @Override
        public CompletionStage<?> onClose(WebSocket webSocket, int statusCode, String reason) {
            if (completed.compareAndSet(false, true)) {
                listener.onCompleted();
            }
            return CompletableFuture.completedFuture(null);
        }

        @Override
        public void onError(WebSocket webSocket, Throwable error) {
            if (completed.compareAndSet(false, true)) {
                listener.onError(error);
            }
        }

        private void handleMessage(String payload) {
            try {
                JsonNode response = objectMapper.readTree(payload);
                List<RealtimeAsrEvent> events = responseMapper.map(response);
                for (RealtimeAsrEvent event : events) {
                    listener.onEvent(event);
                }
                if (responseMapper.isCompleted(response) && completed.compareAndSet(false, true)) {
                    listener.onCompleted();
                }
            } catch (BusinessException exception) {
                listener.onError(exception);
            } catch (Exception exception) {
                listener.onError(new BusinessException(ErrorCode.BAD_GATEWAY,
                        "Qwen realtime ASR upstream response is invalid"));
            }
        }
    }
}
