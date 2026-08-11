package com.tingyao.ai.newapi.domain.relay.image.ali;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.common.error.I18nBusinessException;
import com.tingyao.ai.newapi.domain.channel.ChannelConstants;
import com.tingyao.ai.newapi.domain.relay.common.RelayHttpResponse;
import com.tingyao.ai.newapi.domain.relay.image.ali.config.AliImageRelayProperties;
import com.tingyao.ai.newapi.domain.relay.image.model.ImageRelayContext;
import com.tingyao.ai.newapi.domain.relay.image.model.PreparedNativeImageRequest;
import com.tingyao.ai.newapi.domain.relay.image.model.ValidatedImageRelayRequest;
import com.tingyao.ai.newapi.domain.relay.override.HeaderOverrideEngine;
import com.tingyao.ai.newapi.domain.relay.override.ParamOverrideEngine;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.entity.ChannelEntity;
import com.tingyao.ai.newapi.web.dto.relay.ImageGenerationRequest;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AliImageRelayClientTest {

    @Test
    void shouldConvertSyncRequestAndNormalizeChoicesResponse() throws Exception {
        ObjectMapper objectMapper = new ObjectMapper();
        HttpClient httpClient = mock(HttpClient.class);
        HttpResponse<String> upstreamResponse = response(200, """
                {"output":{"choices":[{"message":{"content":[
                  {"image":"https://image.example/one.png"},{"text":"expanded prompt"}
                ]}}]}}
                """);
        when(httpClient.send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class)))
                .thenReturn(upstreamResponse);
        AliImageRelayClient client = client(objectMapper, httpClient, properties(0, 0, 1));
        ImageRelayContext context = context(objectMapper, "qwen-image-plus", "qwen-image-plus", """
                {
                  "model":"qwen-image-plus",
                  "prompt":"a cat",
                  "n":2,
                  "size":"1024x1024",
                  "watermark":true
                }
                """);

        PreparedNativeImageRequest preparedRequest = client.prepareRequest(context, true);
        RelayHttpResponse relayResponse = client.invoke(context);

        JsonNode preparedBody = objectMapper.readTree(preparedRequest.getBody());
        assertThat(preparedRequest.getUrl()).isEqualTo(
                "https://dashscope.example/api/v1/services/aigc/multimodal-generation/generation");
        assertThat(preparedBody.path("model").asText()).isEqualTo("qwen-image-plus");
        assertThat(preparedBody.path("input").path("messages").get(0)
                .path("content").get(0).path("text").asText()).isEqualTo("a cat");
        assertThat(preparedBody.path("parameters").path("size").asText()).isEqualTo("1024*1024");
        assertThat(preparedBody.path("parameters").path("n").asInt()).isEqualTo(2);
        assertThat(preparedBody.path("parameters").path("watermark").asBoolean()).isTrue();

        ArgumentCaptor<HttpRequest> requestCaptor = ArgumentCaptor.forClass(HttpRequest.class);
        verify(httpClient).send(requestCaptor.capture(), any(HttpResponse.BodyHandler.class));
        assertThat(requestCaptor.getValue().headers().firstValue("Authorization"))
                .contains("Bearer ali-key");
        assertThat(requestCaptor.getValue().headers().firstValue("X-DashScope-Async")).isEmpty();
        JsonNode responseBody = objectMapper.readTree(relayResponse.getBody());
        assertThat(responseBody.path("data").get(0).path("url").asText())
                .isEqualTo("https://image.example/one.png");
        assertThat(responseBody.path("data").get(0).path("revised_prompt").asText())
                .isEqualTo("expanded prompt");
    }

    @Test
    void shouldPollAsyncTaskAndNormalizeResultsResponse() throws Exception {
        ObjectMapper objectMapper = new ObjectMapper();
        HttpClient httpClient = mock(HttpClient.class);
        HttpResponse<String> initialResponse = response(
                200, "{\"output\":{\"task_id\":\"task-1\"}}"
        );
        HttpResponse<String> succeededResponse = response(200, """
                {"output":{"task_status":"SUCCEEDED","results":[
                  {"url":"https://image.example/result.png"}
                ]}}
                """);
        when(httpClient.send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class)))
                .thenReturn(initialResponse, succeededResponse);
        AliImageRelayClient client = client(objectMapper, httpClient, properties(0, 0, 2));
        ImageRelayContext context = context(objectMapper, "wanx-v1", "wanx-v1", """
                {"model":"wanx-v1","prompt":"a lake","n":1}
                """);

        RelayHttpResponse relayResponse = client.invoke(context);

        ArgumentCaptor<HttpRequest> requestCaptor = ArgumentCaptor.forClass(HttpRequest.class);
        verify(httpClient, times(2)).send(requestCaptor.capture(), any(HttpResponse.BodyHandler.class));
        List<HttpRequest> requests = requestCaptor.getAllValues();
        assertThat(requests.get(0).uri().toString()).endsWith(
                "/api/v1/services/aigc/text2image/image-synthesis");
        assertThat(requests.get(0).headers().firstValue("X-DashScope-Async")).contains("enable");
        assertThat(requests.get(1).uri().toString()).endsWith("/api/v1/tasks/task-1");
        assertThat(requests.get(1).headers().firstValue("Authorization")).contains("Bearer ali-key");
        assertThat(objectMapper.readTree(relayResponse.getBody()).path("data").get(0).path("url").asText())
                .isEqualTo("https://image.example/result.png");
    }

    @Test
    void shouldStopPollingImmediatelyWhenAsyncTaskFails() throws Exception {
        ObjectMapper objectMapper = new ObjectMapper();
        HttpClient httpClient = mock(HttpClient.class);
        HttpResponse<String> initialResponse = response(
                200, "{\"output\":{\"task_id\":\"task-2\"}}"
        );
        HttpResponse<String> failedResponse = response(
                200, "{\"output\":{\"task_status\":\"FAILED\",\"message\":\"failed\"}}"
        );
        when(httpClient.send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class)))
                .thenReturn(initialResponse, failedResponse);
        AliImageRelayClient client = client(objectMapper, httpClient, properties(0, 0, 20));
        ImageRelayContext context = context(objectMapper, "wanx-v1", "wanx-v1",
                "{\"model\":\"wanx-v1\",\"prompt\":\"a lake\"}");

        assertThatThrownBy(() -> client.invoke(context)).isInstanceOf(I18nBusinessException.class);

        verify(httpClient, times(2)).send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class));
    }

    @Test
    void shouldKeepExplicitInputAndNullParametersShape() throws Exception {
        ObjectMapper objectMapper = new ObjectMapper();
        AliImageRelayClient client = client(
                objectMapper, mock(HttpClient.class), properties(0, 0, 1)
        );
        ImageRelayContext context = context(objectMapper, "qwen-image-plus", "qwen-image-plus", """
                {
                  "model":"qwen-image-plus",
                  "prompt":"a cat",
                  "input":[{"custom":"value"}],
                  "parameters":null
                }
                """);

        JsonNode preparedBody = objectMapper.readTree(client.prepareRequest(context, true).getBody());

        assertThat(preparedBody.path("input").isArray()).isTrue();
        assertThat(preparedBody.path("input").get(0).path("custom").asText()).isEqualTo("value");
        assertThat(preparedBody.has("parameters")).isFalse();
    }

    private AliImageRelayClient client(ObjectMapper objectMapper,
                                       HttpClient httpClient,
                                       AliImageRelayProperties properties) {
        return new AliImageRelayClient(
                objectMapper,
                new ParamOverrideEngine(objectMapper),
                new HeaderOverrideEngine(objectMapper),
                properties,
                httpClient
        );
    }

    private AliImageRelayProperties properties(long initialDelay, long pollInterval, int attempts) {
        AliImageRelayProperties properties = new AliImageRelayProperties();
        properties.setInitialPollDelayMillis(initialDelay);
        properties.setPollIntervalMillis(pollInterval);
        properties.setMaxPollAttempts(attempts);
        return properties;
    }

    private ImageRelayContext context(ObjectMapper objectMapper,
                                      String requestModel,
                                      String upstreamModel,
                                      String body) throws Exception {
        ImageGenerationRequest request = new ImageGenerationRequest();
        JsonNode rootNode = objectMapper.readTree(body);
        request.setModel(requestModel);
        request.setPrompt(rootNode.path("prompt").asText());
        request.setN(rootNode.has("n") ? rootNode.path("n").asInt() : 1);
        request.setSize(rootNode.path("size").asText(null));
        ValidatedImageRelayRequest validatedRequest = new ValidatedImageRelayRequest(
                request, rootNode, body.getBytes(java.nio.charset.StandardCharsets.UTF_8)
        ).withRequestContext("/v1/images/generations", Map.of());
        ChannelEntity channel = new ChannelEntity();
        channel.setType(ChannelConstants.TYPE_ALI);
        channel.setBaseUrl("https://dashscope.example");
        return new ImageRelayContext(
                null, validatedRequest, "default", requestModel, upstreamModel, null, channel, "ali-key"
        );
    }

    @SuppressWarnings("unchecked")
    private HttpResponse<String> response(int statusCode, String body) {
        HttpResponse<String> response = mock(HttpResponse.class);
        when(response.statusCode()).thenReturn(statusCode);
        when(response.body()).thenReturn(body);
        when(response.headers()).thenReturn(java.net.http.HttpHeaders.of(
                Map.of("x-request-id", List.of("ali-request")), (name, value) -> true
        ));
        return response;
    }
}
