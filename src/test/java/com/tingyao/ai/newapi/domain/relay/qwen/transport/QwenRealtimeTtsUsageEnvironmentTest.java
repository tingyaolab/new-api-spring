package com.tingyao.ai.newapi.domain.relay.qwen.transport;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.WebSocket;
import java.time.Duration;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

/** 验证 Qwen 实时 TTS 终态事件是否提供可用的账务 usage 结构。 */
@EnabledIfEnvironmentVariable(named = "QWEN_API_KEY", matches = ".+")
class QwenRealtimeTtsUsageEnvironmentTest {

    private static final String MODEL = "qwen3-tts-flash-realtime";
    private static final String ENDPOINT = "wss://dashscope.aliyuncs.com/api-ws/v1/realtime?model=" + MODEL;

    @Test
    void shouldReportTerminalUsageShapeWithoutLoggingPayload() throws Exception {
        ObjectMapper objectMapper = new ObjectMapper();
        CountDownLatch completed = new CountDownLatch(1);
        AtomicReference<Throwable> failure = new AtomicReference<>();
        Set<String> eventTypes = new LinkedHashSet<>();
        Set<String> usageFields = new LinkedHashSet<>();
        Set<String> outputUsageDetailFields = new LinkedHashSet<>();
        WebSocket.Listener listener = new UsageProbeListener(objectMapper, completed, failure, eventTypes, usageFields,
                outputUsageDetailFields);
        WebSocket webSocket = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(30)).build()
                .newWebSocketBuilder()
                .connectTimeout(Duration.ofSeconds(30))
                .header("Authorization", "Bearer " + System.getenv("QWEN_API_KEY"))
                .buildAsync(URI.create(ENDPOINT), listener)
                .get(30, TimeUnit.SECONDS);
        try {
            send(webSocket, objectMapper, "session.update", event -> {
                ObjectNode session = event.putObject("session");
                session.put("voice", "Cherry");
                session.put("mode", "server_commit");
                session.put("response_format", "pcm");
                session.put("sample_rate", 24_000);
            });
            send(webSocket, objectMapper, "input_text_buffer.append", event ->
                    event.put("text", "Realtime TTS usage verification."));
            send(webSocket, objectMapper, "session.finish", event -> { });

            assertThat(completed.await(90, TimeUnit.SECONDS)).isTrue();
            assertThat(failure.get()).isNull();
            assertThat(eventTypes).contains("session.finished");
            System.out.println("Qwen TTS event types: " + eventTypes);
            System.out.println("Qwen TTS terminal usage fields: " + usageFields);
            System.out.println("Qwen TTS output usage detail fields: " + outputUsageDetailFields);
        } finally {
            webSocket.sendClose(WebSocket.NORMAL_CLOSURE, "usage probe closed");
        }
    }

    private void send(WebSocket webSocket, ObjectMapper objectMapper, String type, EventCustomizer customizer)
            throws Exception {
        ObjectNode event = objectMapper.createObjectNode();
        event.put("event_id", UUID.randomUUID().toString());
        event.put("type", type);
        customizer.customize(event);
        webSocket.sendText(objectMapper.writeValueAsString(event), true).join();
    }

    @FunctionalInterface
    private interface EventCustomizer {

        void customize(ObjectNode event);
    }

    private static class UsageProbeListener implements WebSocket.Listener {

        private final ObjectMapper objectMapper;
        private final CountDownLatch completed;
        private final AtomicReference<Throwable> failure;
        private final Set<String> eventTypes;
        private final Set<String> usageFields;
        private final Set<String> outputUsageDetailFields;
        private final StringBuilder messageBuffer = new StringBuilder();

        private UsageProbeListener(ObjectMapper objectMapper, CountDownLatch completed, AtomicReference<Throwable> failure,
                                   Set<String> eventTypes, Set<String> usageFields, Set<String> outputUsageDetailFields) {
            this.objectMapper = objectMapper;
            this.completed = completed;
            this.failure = failure;
            this.eventTypes = eventTypes;
            this.usageFields = usageFields;
            this.outputUsageDetailFields = outputUsageDetailFields;
        }

        @Override
        public void onOpen(WebSocket webSocket) {
            webSocket.request(1);
        }

        @Override
        public CompletionStage<?> onText(WebSocket webSocket, CharSequence data, boolean last) {
            messageBuffer.append(data);
            if (last) {
                inspect(messageBuffer.toString());
                messageBuffer.setLength(0);
            }
            webSocket.request(1);
            return CompletableFuture.completedFuture(null);
        }

        @Override
        public void onError(WebSocket webSocket, Throwable error) {
            failure.compareAndSet(null, error);
            completed.countDown();
        }

        private void inspect(String payload) {
            try {
                JsonNode root = objectMapper.readTree(payload);
                String type = root.path("type").asText();
                eventTypes.add(type);
                if ("response.done".equals(type)) {
                    JsonNode usage = root.path("response").path("usage");
                    usage.fieldNames().forEachRemaining(usageFields::add);
                    usage.path("output_tokens_details").fieldNames().forEachRemaining(outputUsageDetailFields::add);
                }
                if ("session.finished".equals(type) || "error".equals(type)) {
                    if ("error".equals(type)) {
                        failure.compareAndSet(null, new IllegalStateException("Qwen realtime TTS returned error"));
                    }
                    completed.countDown();
                }
            } catch (Exception exception) {
                failure.compareAndSet(null, exception);
                completed.countDown();
            }
        }
    }
}
