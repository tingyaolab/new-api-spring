package com.tingyao.ai.newapi.domain.relay.realtime.openai.transport;

import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.common.error.I18nBusinessException;
import com.tingyao.ai.newapi.domain.relay.realtime.openai.config.RealtimeRelayProperties;
import com.tingyao.ai.newapi.domain.relay.realtime.openai.model.RealtimeUpstreamTarget;
import com.tingyao.ai.newapi.support.i18n.constant.I18nMessageKeys;
import java.io.ByteArrayOutputStream;
import java.net.http.HttpClient;
import java.net.http.WebSocket;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import org.springframework.stereotype.Component;

/** 使用项目共享 HttpClient 建立 OpenAI Realtime 上游 WebSocket。 */
@Component
public class RealtimeUpstreamClient {

    private final HttpClient upstreamHttpClient;
    private final RealtimeRelayProperties properties;

    public RealtimeUpstreamClient(HttpClient upstreamHttpClient, RealtimeRelayProperties properties) {
        this.upstreamHttpClient = upstreamHttpClient;
        this.properties = properties;
    }

    public RealtimeUpstreamSession open(RealtimeUpstreamTarget target, RealtimeUpstreamListener listener) {
        if (target == null || listener == null) {
            throw new I18nBusinessException(ErrorCode.INVALID_ARGUMENT,
                    I18nMessageKeys.CHANNEL_NO_VALID_UPSTREAM);
        }
        UpstreamWebSocketListener webSocketListener = new UpstreamWebSocketListener(listener,
                properties.getMaxMessageBytes());
        try {
            WebSocket.Builder builder = upstreamHttpClient.newWebSocketBuilder()
                    .connectTimeout(Duration.ofSeconds(Math.max(1, properties.getConnectTimeoutSeconds())));
            target.getHeaders().forEach(builder::header);
            applySubProtocols(builder, target.getSubProtocols());
            WebSocket webSocket = builder.buildAsync(target.getUri(), webSocketListener)
                    .get(Math.max(1, properties.getConnectTimeoutSeconds()), TimeUnit.SECONDS);
            return new JdkRealtimeUpstreamSession(webSocket);
        } catch (Exception exception) {
            throw new I18nBusinessException(ErrorCode.BAD_GATEWAY,
                    I18nMessageKeys.CHANNEL_NO_VALID_UPSTREAM);
        }
    }

    private void applySubProtocols(WebSocket.Builder builder, List<String> protocols) {
        if (protocols == null || protocols.isEmpty()) {
            return;
        }
        String[] remaining = protocols.subList(1, protocols.size()).toArray(String[]::new);
        builder.subprotocols(protocols.getFirst(), remaining);
    }

    private static class JdkRealtimeUpstreamSession implements RealtimeUpstreamSession {

        private final WebSocket webSocket;
        private final AtomicBoolean closed = new AtomicBoolean();

        private JdkRealtimeUpstreamSession(WebSocket webSocket) {
            this.webSocket = webSocket;
        }

        @Override
        public void sendText(String payload) {
            ensureOpen();
            try {
                webSocket.sendText(payload, true).join();
            } catch (RuntimeException exception) {
                throw writeFailed();
            }
        }

        @Override
        public void sendBinary(byte[] payload) {
            ensureOpen();
            try {
                webSocket.sendBinary(ByteBuffer.wrap(payload), true).join();
            } catch (RuntimeException exception) {
                throw writeFailed();
            }
        }

        @Override
        public void close(int statusCode, String reason) {
            if (closed.compareAndSet(false, true)) {
                webSocket.sendClose(statusCode, safeReason(reason));
            }
        }

        @Override
        public void abort() {
            if (closed.compareAndSet(false, true)) {
                webSocket.abort();
            }
        }

        private void ensureOpen() {
            if (closed.get()) {
                throw writeFailed();
            }
        }

        private I18nBusinessException writeFailed() {
            return new I18nBusinessException(ErrorCode.BAD_GATEWAY,
                    I18nMessageKeys.COMMON_OPERATION_FAILED);
        }

        private String safeReason(String reason) {
            if (reason == null || reason.isBlank()) {
                return "session closed";
            }
            byte[] bytes = reason.getBytes(StandardCharsets.UTF_8);
            return bytes.length <= 120 ? reason : "session closed";
        }
    }

    private static class UpstreamWebSocketListener implements WebSocket.Listener {

        private final RealtimeUpstreamListener listener;
        private final int maxMessageBytes;
        private final StringBuilder textBuffer = new StringBuilder();
        private final ByteArrayOutputStream binaryBuffer = new ByteArrayOutputStream();
        private final AtomicBoolean completed = new AtomicBoolean();
        private int textBytes;

        private UpstreamWebSocketListener(RealtimeUpstreamListener listener, int maxMessageBytes) {
            this.listener = listener;
            this.maxMessageBytes = Math.max(1024, maxMessageBytes);
        }

        @Override
        public void onOpen(WebSocket webSocket) {
            webSocket.request(1);
        }

        @Override
        public CompletionStage<?> onText(WebSocket webSocket, CharSequence data, boolean last) {
            String fragment = data.toString();
            textBytes += fragment.getBytes(StandardCharsets.UTF_8).length;
            if (textBytes > maxMessageBytes) {
                fail(webSocket, new IllegalStateException("Realtime upstream text message exceeds limit"));
                return CompletableFuture.completedFuture(null);
            }
            textBuffer.append(fragment);
            if (last) {
                listener.onText(textBuffer.toString());
                textBuffer.setLength(0);
                textBytes = 0;
            }
            webSocket.request(1);
            return CompletableFuture.completedFuture(null);
        }

        @Override
        public CompletionStage<?> onBinary(WebSocket webSocket, ByteBuffer data, boolean last) {
            byte[] fragment = new byte[data.remaining()];
            data.get(fragment);
            if (binaryBuffer.size() + fragment.length > maxMessageBytes) {
                fail(webSocket, new IllegalStateException("Realtime upstream binary message exceeds limit"));
                return CompletableFuture.completedFuture(null);
            }
            binaryBuffer.writeBytes(fragment);
            if (last) {
                listener.onBinary(binaryBuffer.toByteArray());
                binaryBuffer.reset();
            }
            webSocket.request(1);
            return CompletableFuture.completedFuture(null);
        }

        @Override
        public CompletionStage<?> onPing(WebSocket webSocket, ByteBuffer message) {
            webSocket.request(1);
            return WebSocket.Listener.super.onPing(webSocket, message);
        }

        @Override
        public CompletionStage<?> onPong(WebSocket webSocket, ByteBuffer message) {
            webSocket.request(1);
            return CompletableFuture.completedFuture(null);
        }

        @Override
        public CompletionStage<?> onClose(WebSocket webSocket, int statusCode, String reason) {
            if (completed.compareAndSet(false, true)) {
                listener.onClosed(statusCode, reason);
            }
            return CompletableFuture.completedFuture(null);
        }

        @Override
        public void onError(WebSocket webSocket, Throwable error) {
            if (completed.compareAndSet(false, true)) {
                listener.onError(error);
            }
        }

        private void fail(WebSocket webSocket, Throwable error) {
            webSocket.abort();
            if (completed.compareAndSet(false, true)) {
                listener.onError(error);
            }
        }
    }
}
