package com.tingyao.ai.newapi.domain.channel.test;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.domain.channel.multikey.ChannelKeyRuntimeService;
import com.tingyao.ai.newapi.domain.channel.test.model.ChannelTestPreparedRequest;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.entity.ChannelEntity;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

/**
 * 渠道测试用最小上游 HTTP 客户端
 * 对齐 Go channel-test.go 的上游调用与响应体校验；协议构造委托给请求工厂。
 */
@Component
public class ChannelTestClient {

    private static final Logger log = LoggerFactory.getLogger(ChannelTestClient.class);

    /** 测试请求上游超时，避免管理端假死 */
    private static final Duration UPSTREAM_TIMEOUT = Duration.ofSeconds(30);

    private final HttpClient httpClient;
    private final ObjectMapper objectMapper;
    private final ChannelKeyRuntimeService channelKeyRuntimeService;
    private final ChannelTestRequestFactory channelTestRequestFactory;

    public ChannelTestClient(HttpClient upstreamHttpClient,
                             ObjectMapper objectMapper,
                             ChannelKeyRuntimeService channelKeyRuntimeService,
                             ChannelTestRequestFactory channelTestRequestFactory) {
        this.httpClient = upstreamHttpClient;
        this.objectMapper = objectMapper;
        this.channelKeyRuntimeService = channelKeyRuntimeService;
        this.channelTestRequestFactory = channelTestRequestFactory;
    }

    /**
     * 执行一次同步的 chat/completions 请求
     * 返回结果包含 HTTP 状态码、响应体、耗时；上层负责判定成功与否
     */
    public ChannelTestClientResult sendChatCompletions(ChannelEntity channel, String testModel) {
        return sendChatCompletions(channel, testModel, false);
    }

    public ChannelTestClientResult sendChatCompletions(ChannelEntity channel, String testModel, boolean stream) {
        return send(channel, testModel, null, stream);
    }

    /** 按 Go endpoint_type 和渠道协议发送测试请求。 */
    public ChannelTestClientResult send(ChannelEntity channel,
                                        String testModel,
                                        String endpointType,
        boolean stream) {
        long startNanos = System.nanoTime();
        String apiKey = null;

        try {
            apiKey = channelKeyRuntimeService.select(channel).getKey();
            ChannelTestPreparedRequest preparedRequest = channelTestRequestFactory.prepare(
                    channel, testModel, endpointType, stream, apiKey);
            HttpRequest.Builder requestBuilder = HttpRequest.newBuilder()
                    .uri(preparedRequest.getUri())
                    .timeout(UPSTREAM_TIMEOUT)
                    .header("Content-Type", "application/json")
                    .header("Accept", stream ? "text/event-stream" : "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(preparedRequest.getBody()));
            preparedRequest.getHeaders().forEach(requestBuilder::header);
            HttpRequest request = requestBuilder.build();
            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            long elapsedMs = elapsedMillis(startNanos);
            return ChannelTestClientResult.upstream(response.statusCode(), response.body(), elapsedMs).withUsingKey(apiKey);
        } catch (IOException exception) {
            long elapsedMs = elapsedMillis(startNanos);
            log.warn("Channel test upstream io failure, channelId={}, reason={}",
                    channel.getId(), exception.getMessage());
            return ChannelTestClientResult.localError(exception.getMessage(), elapsedMs).withUsingKey(apiKey);
        } catch (InterruptedException exception) {
            long elapsedMs = elapsedMillis(startNanos);
            Thread.currentThread().interrupt();
            log.warn("Channel test upstream interrupted, channelId={}", channel.getId());
            return ChannelTestClientResult.localError("Channel test interrupted", elapsedMs).withUsingKey(apiKey);
        } catch (RuntimeException exception) {
            long elapsedMs = elapsedMillis(startNanos);
            log.warn("Channel test request preparation failed, channelId={}, reason={}",
                    channel.getId(), exception.getMessage());
            return ChannelTestClientResult.localError(exception.getMessage(), elapsedMs).withUsingKey(apiKey);
        }
    }

    /**
     * 校验响应体是否包含错误结构
     * 对齐 Go detectErrorFromTestResponseBody：形如 {"error":{...}} 视为上游错误
     */
    public String detectResponseError(String responseBody) {
        return detectResponseError(responseBody, false);
    }

    public String detectResponseError(String responseBody, boolean stream) {
        if (responseBody == null || responseBody.isBlank()) {
            return "empty upstream response body";
        }
        String sseError = detectSseError(responseBody);
        if (sseError != null) {
            return sseError;
        }
        if (stream) {
            return containsValidSseEvent(responseBody)
                    ? null
                    : "stream response body does not contain a valid stream event";
        }
        try {
            JsonNode root = objectMapper.readTree(responseBody);
            JsonNode error = root.get("error");
            if (error != null && !error.isNull()) {
                JsonNode message = error.get("message");
                if (message != null && message.isTextual() && !message.asText().isBlank()) {
                    return message.asText();
                }
                return "upstream returned error object";
            }
            return null;
        } catch (Exception exception) {
            return "upstream response is not valid JSON";
        }
    }

    /** Go 非流式测试必须取得 usage；流式允许用请求估算值兜底。 */
    public boolean hasRequiredUsage(String responseBody, boolean stream) {
        if (stream) {
            return true;
        }
        if (responseBody == null || responseBody.isBlank()) {
            return false;
        }
        try {
            JsonNode root = objectMapper.readTree(responseBody);
            return root.path("usage").isObject() || root.path("usageMetadata").isObject();
        } catch (Exception exception) {
            return false;
        }
    }

    private String detectSseError(String responseBody) {
        for (String line : responseBody.split("\\R")) {
            String trimmed = line == null ? "" : line.trim();
            if (!trimmed.startsWith("data:")) {
                continue;
            }
            String payload = trimmed.substring("data:".length()).trim();
            if (payload.isEmpty() || "[DONE]".equals(payload)) {
                continue;
            }
            try {
                JsonNode root = objectMapper.readTree(payload);
                JsonNode error = root.get("error");
                if (error != null && !error.isNull()) {
                    JsonNode message = error.get("message");
                    return message != null && message.isTextual() && !message.asText().isBlank()
                            ? message.asText()
                            : "upstream returned error object";
                }
            } catch (Exception ignored) {
                // 非 JSON SSE 片段只参与首块事件有效性校验，不当作错误。
            }
        }
        return null;
    }

    private boolean containsValidSseEvent(String responseBody) {
        for (String line : responseBody.split("\\R")) {
            String trimmed = line == null ? "" : line.trim();
            if (!trimmed.startsWith("data:")) {
                continue;
            }
            String payload = trimmed.substring("data:".length()).trim();
            if (!payload.isEmpty() && !"[DONE]".equals(payload)) {
                return true;
            }
        }
        return false;
    }

    private long elapsedMillis(long startNanos) {
        return (System.nanoTime() - startNanos) / 1_000_000L;
    }

}
