package com.tingyao.ai.newapi.domain.relay.image.replicate;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.common.error.I18nBusinessException;
import com.tingyao.ai.newapi.domain.channel.ChannelConstants;
import com.tingyao.ai.newapi.domain.relay.common.RelayHttpResponse;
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
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ReplicateImageRelayClientTest {

    @Test
    void shouldConvertFluxRequestAndTreatCreatedResponseAsSuccess() throws Exception {
        ObjectMapper objectMapper = new ObjectMapper();
        HttpClient httpClient = mock(HttpClient.class);
        HttpResponse<String> upstreamResponse = stringResponse(201, """
                {"status":"succeeded","output":[
                  "https://image.example/one.png","https://image.example/two.png"
                ]}
                """);
        when(httpClient.send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class)))
                .thenReturn(upstreamResponse);
        ReplicateImageRelayClient client = client(objectMapper, httpClient);
        ImageRelayContext context = context(objectMapper, """
                {
                  "model":"black-forest-labs/flux-1.1-pro",
                  "prompt":"a cat",
                  "n":2,
                  "size":"1792x1024",
                  "quality":"hd",
                  "output_format":"webp",
                  "extra_fields":{"seed":7},
                  "input":{"guidance":3.5},
                  "safety_tolerance":2
                }
                """);

        PreparedNativeImageRequest preparedRequest = client.prepareRequest(context);
        RelayHttpResponse relayResponse = client.invoke(context);

        JsonNode inputNode = objectMapper.readTree(preparedRequest.getBody()).path("input");
        assertThat(preparedRequest.getUrl()).isEqualTo(
                "https://replicate.example/v1/models/black-forest-labs/flux-1.1-pro/predictions");
        assertThat(inputNode.path("prompt").asText()).isEqualTo("a cat");
        assertThat(inputNode.path("aspect_ratio").asText()).isEqualTo("16:9");
        assertThat(inputNode.path("num_outputs").asInt()).isEqualTo(2);
        assertThat(inputNode.path("prompt_upsampling").asBoolean()).isTrue();
        assertThat(inputNode.path("output_format").asText()).isEqualTo("webp");
        assertThat(inputNode.path("seed").asInt()).isEqualTo(7);
        assertThat(inputNode.path("guidance").asDouble()).isEqualTo(3.5);
        assertThat(inputNode.path("safety_tolerance").asInt()).isEqualTo(2);

        ArgumentCaptor<HttpRequest> requestCaptor = ArgumentCaptor.forClass(HttpRequest.class);
        verify(httpClient).send(requestCaptor.capture(), any(HttpResponse.BodyHandler.class));
        assertThat(requestCaptor.getValue().headers().firstValue("Authorization"))
                .contains("Bearer replicate-key");
        assertThat(requestCaptor.getValue().headers().firstValue("Prefer")).contains("wait");
        JsonNode responseBody = objectMapper.readTree(relayResponse.getBody());
        assertThat(relayResponse.getStatusCode().value()).isEqualTo(200);
        assertThat(responseBody.path("data")).hasSize(2);
    }

    @Test
    @SuppressWarnings({"rawtypes", "unchecked"})
    void shouldDownloadReplicateOutputForBase64Response() throws Exception {
        ObjectMapper objectMapper = new ObjectMapper();
        HttpClient httpClient = mock(HttpClient.class);
        HttpResponse<String> predictionResponse = stringResponse(
                201, "{\"status\":\"succeeded\",\"output\":\"https://image.example/base64.png\"}"
        );
        HttpResponse<byte[]> imageResponse = mock(HttpResponse.class);
        when(imageResponse.statusCode()).thenReturn(200);
        when(imageResponse.body()).thenReturn("image-content".getBytes(StandardCharsets.UTF_8));
        when(httpClient.send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class)))
                .thenAnswer(invocation -> {
                    HttpRequest request = invocation.getArgument(0);
                    return request.uri().getHost().equals("image.example") ? imageResponse : predictionResponse;
                });
        ReplicateImageRelayClient client = client(objectMapper, httpClient);
        ImageRelayContext context = context(objectMapper, """
                {
                  "model":"black-forest-labs/flux-1.1-pro",
                  "prompt":"a cat",
                  "response_format":"b64_json"
                }
                """);

        RelayHttpResponse relayResponse = client.invoke(context);

        String expectedBase64 = Base64.getEncoder().encodeToString(
                "image-content".getBytes(StandardCharsets.UTF_8)
        );
        assertThat(objectMapper.readTree(relayResponse.getBody()).path("data").get(0)
                .path("b64_json").asText()).isEqualTo(expectedBase64);
    }

    @Test
    void shouldRejectNonObjectNativeInput() throws Exception {
        ObjectMapper objectMapper = new ObjectMapper();
        ReplicateImageRelayClient client = client(objectMapper, mock(HttpClient.class));
        ImageRelayContext context = context(objectMapper, """
                {
                  "model":"black-forest-labs/flux-1.1-pro",
                  "prompt":"a cat",
                  "input":["invalid"]
                }
                """);

        assertThatThrownBy(() -> client.prepareRequest(context))
                .isInstanceOf(I18nBusinessException.class);
    }

    private ReplicateImageRelayClient client(ObjectMapper objectMapper, HttpClient httpClient) {
        return new ReplicateImageRelayClient(
                objectMapper,
                new ParamOverrideEngine(objectMapper),
                new HeaderOverrideEngine(objectMapper),
                httpClient
        );
    }

    private ImageRelayContext context(ObjectMapper objectMapper, String body) throws Exception {
        JsonNode rootNode = objectMapper.readTree(body);
        ImageGenerationRequest request = new ImageGenerationRequest();
        request.setModel(rootNode.path("model").asText());
        request.setPrompt(rootNode.path("prompt").asText());
        request.setN(rootNode.has("n") ? rootNode.path("n").asInt() : 1);
        request.setSize(rootNode.path("size").asText(null));
        request.setQuality(rootNode.path("quality").asText(null));
        ValidatedImageRelayRequest validatedRequest = new ValidatedImageRelayRequest(
                request, rootNode, body.getBytes(StandardCharsets.UTF_8)
        ).withRequestContext("/v1/images/generations", Map.of());
        ChannelEntity channel = new ChannelEntity();
        channel.setType(ChannelConstants.TYPE_REPLICATE);
        channel.setBaseUrl("https://replicate.example");
        return new ImageRelayContext(
                null, validatedRequest, "default", request.getModel(), request.getModel(),
                null, channel, "replicate-key"
        );
    }

    @SuppressWarnings("unchecked")
    private HttpResponse<String> stringResponse(int statusCode, String body) {
        HttpResponse<String> response = mock(HttpResponse.class);
        when(response.statusCode()).thenReturn(statusCode);
        when(response.body()).thenReturn(body);
        when(response.headers()).thenReturn(java.net.http.HttpHeaders.of(
                Map.of("x-request-id", List.of("replicate-request")), (name, value) -> true
        ));
        return response;
    }
}
