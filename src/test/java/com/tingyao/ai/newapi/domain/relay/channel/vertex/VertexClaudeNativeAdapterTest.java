package com.tingyao.ai.newapi.domain.relay.channel.vertex;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.common.context.TokenContext;
import com.tingyao.ai.newapi.domain.channel.ChannelConstants;
import com.tingyao.ai.newapi.domain.channel.vertex.VertexAiAccessTokenService;
import com.tingyao.ai.newapi.domain.channel.vertex.VertexAiChannelSettings;
import com.tingyao.ai.newapi.domain.channel.vertex.VertexAiCredentials;
import com.tingyao.ai.newapi.domain.channel.vertex.VertexAiRequestMode;
import com.tingyao.ai.newapi.domain.channel.vertex.VertexAiServiceAccountToken;
import com.tingyao.ai.newapi.domain.channel.vertex.VertexAiSettingsResolver;
import com.tingyao.ai.newapi.domain.channel.vertex.VertexAiUrlBuilder;
import com.tingyao.ai.newapi.domain.relay.common.RelayContext;
import com.tingyao.ai.newapi.domain.relay.common.RelayStreamUpstreamResponse;
import com.tingyao.ai.newapi.domain.relay.common.ValidatedRelayChatRequest;
import com.tingyao.ai.newapi.domain.relay.helper.ChannelKeyCodec;
import com.tingyao.ai.newapi.domain.relay.override.HeaderOverrideEngine;
import com.tingyao.ai.newapi.domain.relay.override.ParamOverrideEngine;
import com.tingyao.ai.newapi.domain.relay.override.RelayOverrideResult;
import com.tingyao.ai.newapi.domain.relay.protocol.anthropic.AnthropicSettingsResolver;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.entity.AbilityEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.entity.ChannelEntity;
import com.tingyao.ai.newapi.web.dto.relay.RelayChatCompletionRequest;
import java.io.ByteArrayInputStream;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.reactive.function.client.ClientRequest;
import org.springframework.web.reactive.function.client.ClientResponse;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isA;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class VertexClaudeNativeAdapterTest {

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void invokesRawPredictWithApiKeyAndVertexClaudeBody() throws Exception {
        AtomicReference<ClientRequest> capturedRequest = new AtomicReference<>();
        WebClient.Builder webClientBuilder = responseCapturingBuilder(capturedRequest);
        VertexAiSettingsResolver vertexAiSettingsResolver = vertexAiSettingsResolver(true);
        VertexAiUrlBuilder vertexAiUrlBuilder = mock(VertexAiUrlBuilder.class);
        when(vertexAiUrlBuilder.buildClaudeRawPredictUrl(any(), eq("claude-sonnet-4-upstream"), eq(false),
                eq("vertex-api-key"))).thenReturn("https://vertex.example/v1/rawPredict?key=vertex-api-key");

        AtomicReference<JsonNode> capturedBody = new AtomicReference<>();
        VertexClaudeNativeAdapter adapter = newAdapter(
                webClientBuilder,
                vertexAiSettingsResolver,
                vertexAiUrlBuilder,
                mock(VertexAiAccessTokenService.class),
                capturedBody
        );

        var response = adapter.invoke(relayContext("vertex-api-key"));
        JsonNode requestBody = capturedBody.get();

        assertThat(response.getBody()).contains("input_tokens");
        assertThat(capturedRequest.get().url().toString())
                .isEqualTo("https://vertex.example/v1/rawPredict?key=vertex-api-key");
        assertThat(requestBody.has("model")).isFalse();
        assertThat(requestBody.path("anthropic_version").asText()).isEqualTo("vertex-2023-10-16");
        assertThat(requestBody.path("max_tokens").asInt()).isEqualTo(4096);
        assertThat(capturedRequest.get().headers().getFirst("anthropic-beta")).isEqualTo("feature-a");
        assertThat(capturedRequest.get().headers().getFirst("anthropic-version")).isNull();
        assertThat(capturedRequest.get().headers().getFirst("x-api-key")).isNull();
        verify(vertexAiUrlBuilder).buildClaudeRawPredictUrl(
                any(), eq("claude-sonnet-4-upstream"), eq(false), eq("vertex-api-key"));
    }

    @Test
    void invokesRawPredictWithServiceAccountCredentials() {
        AtomicReference<ClientRequest> capturedRequest = new AtomicReference<>();
        WebClient.Builder webClientBuilder = responseCapturingBuilder(capturedRequest);
        VertexAiSettingsResolver vertexAiSettingsResolver = vertexAiSettingsResolver(false);
        VertexAiUrlBuilder vertexAiUrlBuilder = mock(VertexAiUrlBuilder.class);
        when(vertexAiUrlBuilder.buildClaudeRawPredictUrlWithServiceAccount(
                any(), eq("claude-sonnet-4-upstream"), eq(false), eq("vertex-project")))
                .thenReturn("https://vertex.example/v1/projects/vertex-project/rawPredict");
        VertexAiAccessTokenService accessTokenService = mock(VertexAiAccessTokenService.class);
        when(accessTokenService.getAccessToken(eq(101), eq("service-account-json")))
                .thenReturn(serviceAccountToken());

        VertexClaudeNativeAdapter adapter = newAdapter(
                webClientBuilder,
                vertexAiSettingsResolver,
                vertexAiUrlBuilder,
                accessTokenService,
                new AtomicReference<>()
        );

        adapter.invoke(relayContext("service-account-json"));

        assertThat(capturedRequest.get().url().toString())
                .isEqualTo("https://vertex.example/v1/projects/vertex-project/rawPredict");
        assertThat(capturedRequest.get().headers().getFirst("Authorization"))
                .isEqualTo("Bearer access-token");
        assertThat(capturedRequest.get().headers().getFirst("x-goog-user-project")).isEqualTo("vertex-project");
        assertThat(capturedRequest.get().headers().getFirst("x-api-key")).isNull();
        verify(accessTokenService).getAccessToken(101, "service-account-json");
    }

    @Test
    void opensSseStreamWithVertexRawPredictEndpoint() throws Exception {
        HttpClient upstreamHttpClient = mock(HttpClient.class);
        @SuppressWarnings("unchecked")
        HttpResponse<java.io.InputStream> upstreamResponse = mock(HttpResponse.class);
        when(upstreamResponse.statusCode()).thenReturn(200);
        when(upstreamResponse.headers()).thenReturn(java.net.http.HttpHeaders.of(Map.of(
                "content-type", List.of("text/event-stream"),
                "x-goog-request-id", List.of("vertex-stream-request")
        ), (name, value) -> true));
        when(upstreamResponse.body()).thenReturn(new ByteArrayInputStream(
                "data: {\"type\":\"message_stop\"}\n".getBytes(StandardCharsets.UTF_8)));
        when(upstreamHttpClient.send(any(HttpRequest.class), isA(HttpResponse.BodyHandler.class)))
                .thenReturn(upstreamResponse);
        VertexAiSettingsResolver vertexAiSettingsResolver = vertexAiSettingsResolver(true);
        VertexAiUrlBuilder vertexAiUrlBuilder = mock(VertexAiUrlBuilder.class);
        when(vertexAiUrlBuilder.buildClaudeRawPredictUrl(any(), eq("claude-sonnet-4-upstream"), eq(true),
                eq("vertex-api-key"))).thenReturn(
                        "https://vertex.example/v1/rawPredict:streamRawPredict?alt=sse&key=vertex-api-key");
        VertexClaudeNativeAdapter adapter = newAdapter(
                WebClient.builder(),
                upstreamHttpClient,
                vertexAiSettingsResolver,
                vertexAiUrlBuilder,
                mock(VertexAiAccessTokenService.class),
                new AtomicReference<>()
        );

        RelayStreamUpstreamResponse response = adapter.openStream(relayContext("vertex-api-key"));

        org.mockito.ArgumentCaptor<HttpRequest> requestCaptor = org.mockito.ArgumentCaptor.forClass(HttpRequest.class);
        verify(upstreamHttpClient).send(requestCaptor.capture(), isA(HttpResponse.BodyHandler.class));
        HttpRequest request = requestCaptor.getValue();
        assertThat(request.uri().toString())
                .isEqualTo("https://vertex.example/v1/rawPredict:streamRawPredict?alt=sse&key=vertex-api-key");
        assertThat(request.headers().firstValue("Accept")).hasValue("text/event-stream");
        assertThat(request.headers().firstValue("anthropic-beta")).hasValue("feature-a");
        assertThat(request.headers().firstValue("x-api-key")).isEmpty();
        assertThat(response.hasBufferedBody()).isFalse();
        assertThat(response.getHeaders().getFirst("Content-Type")).isEqualTo("text/event-stream");
        assertThat(response.getUpstreamRequestId()).isEqualTo("vertex-stream-request");
        response.close();
    }

    @Test
    void buffersNonSseResponseBeforeStreamStarts() throws Exception {
        HttpClient upstreamHttpClient = mock(HttpClient.class);
        @SuppressWarnings("unchecked")
        HttpResponse<java.io.InputStream> upstreamResponse = mock(HttpResponse.class);
        when(upstreamResponse.statusCode()).thenReturn(200);
        when(upstreamResponse.headers()).thenReturn(java.net.http.HttpHeaders.of(
                Map.of("content-type", List.of("application/json")), (name, value) -> true));
        when(upstreamResponse.body()).thenReturn(new ByteArrayInputStream(
                "{\"error\":{\"message\":\"unexpected content type\"}}".getBytes(StandardCharsets.UTF_8)));
        when(upstreamHttpClient.send(any(HttpRequest.class), isA(HttpResponse.BodyHandler.class)))
                .thenReturn(upstreamResponse);
        VertexAiUrlBuilder vertexAiUrlBuilder = mock(VertexAiUrlBuilder.class);
        when(vertexAiUrlBuilder.buildClaudeRawPredictUrl(any(), eq("claude-sonnet-4-upstream"), eq(true),
                eq("vertex-api-key"))).thenReturn("https://vertex.example/v1/rawPredict?alt=sse&key=vertex-api-key");
        VertexClaudeNativeAdapter adapter = newAdapter(
                WebClient.builder(),
                upstreamHttpClient,
                vertexAiSettingsResolver(true),
                vertexAiUrlBuilder,
                mock(VertexAiAccessTokenService.class),
                new AtomicReference<>()
        );

        RelayStreamUpstreamResponse response = adapter.openStream(relayContext("vertex-api-key"));

        assertThat(response.hasBufferedBody()).isTrue();
        assertThat(response.getBufferedBody()).contains("unexpected content type");
        assertThat(response.getBufferedReason()).contains("non-sse content-type");
    }

    private WebClient.Builder responseCapturingBuilder(AtomicReference<ClientRequest> capturedRequest) {
        return WebClient.builder().exchangeFunction(request -> {
            capturedRequest.set(request);
            return Mono.just(ClientResponse.create(HttpStatus.OK)
                    .header("x-goog-request-id", "vertex-request")
                    .body("{\"usage\":{\"input_tokens\":10,\"output_tokens\":2}}")
                    .build());
        });
    }

    private VertexAiSettingsResolver vertexAiSettingsResolver(boolean apiKeyMode) {
        VertexAiSettingsResolver settingsResolver = mock(VertexAiSettingsResolver.class);
        when(settingsResolver.isVertexChannel(any())).thenReturn(true);
        when(settingsResolver.resolveRequestMode("claude-sonnet-4-upstream"))
                .thenReturn(VertexAiRequestMode.CLAUDE);
        when(settingsResolver.resolve(any(), eq("claude-sonnet-4-upstream")))
                .thenReturn(new VertexAiChannelSettings(apiKeyMode ? "api_key" : "json", "us-central1"));
        return settingsResolver;
    }

    private VertexClaudeNativeAdapter newAdapter(WebClient.Builder webClientBuilder,
                                                 VertexAiSettingsResolver vertexAiSettingsResolver,
                                                 VertexAiUrlBuilder vertexAiUrlBuilder,
                                                 VertexAiAccessTokenService accessTokenService,
                                                 AtomicReference<JsonNode> capturedBody) {
        return newAdapter(
                webClientBuilder,
                HttpClient.newHttpClient(),
                vertexAiSettingsResolver,
                vertexAiUrlBuilder,
                accessTokenService,
                capturedBody
        );
    }

    private VertexClaudeNativeAdapter newAdapter(WebClient.Builder webClientBuilder,
                                                 HttpClient upstreamHttpClient,
                                                 VertexAiSettingsResolver vertexAiSettingsResolver,
                                                 VertexAiUrlBuilder vertexAiUrlBuilder,
                                                 VertexAiAccessTokenService accessTokenService,
                                                 AtomicReference<JsonNode> capturedBody) {
        HeaderOverrideEngine headerOverrideEngine = mock(HeaderOverrideEngine.class);
        when(headerOverrideEngine.resolve(any(), any(), any(), any(), eq(false))).thenReturn(Map.of());
        AnthropicSettingsResolver anthropicSettingsResolver = mock(AnthropicSettingsResolver.class);
        when(anthropicSettingsResolver.resolveDefaultMaxTokens("claude-sonnet-4-upstream")).thenReturn(4096);
        doNothing().when(anthropicSettingsResolver).appendModelHeaders(any(), any());
        ParamOverrideEngine paramOverrideEngine = mock(ParamOverrideEngine.class);
        when(paramOverrideEngine.apply(any(), any())).thenAnswer(invocation -> {
            JsonNode requestBody = invocation.getArgument(1);
            capturedBody.set(requestBody.deepCopy());
            return new RelayOverrideResult(requestBody, Map.of());
        });
        return new VertexClaudeNativeAdapter(
                webClientBuilder,
                upstreamHttpClient,
                objectMapper,
                mock(ChannelKeyCodec.class),
                accessTokenService,
                vertexAiSettingsResolver,
                vertexAiUrlBuilder,
                paramOverrideEngine,
                headerOverrideEngine,
                anthropicSettingsResolver
        );
    }

    private VertexAiServiceAccountToken serviceAccountToken() {
        VertexAiCredentials credentials = new VertexAiCredentials();
        credentials.setProjectId("vertex-project");
        return new VertexAiServiceAccountToken(credentials, "access-token");
    }

    private RelayContext relayContext(String usingKey) {
        String requestBody = "{\"model\":\"claude-sonnet-4\",\"max_tokens\":0,"
                + "\"messages\":[{\"role\":\"user\",\"content\":\"Hello\"}]}";
        try {
            JsonNode rootNode = objectMapper.readTree(requestBody);
            RelayChatCompletionRequest request = new RelayChatCompletionRequest();
            request.setModel("claude-sonnet-4");
            request.setMaxTokens(256);
            ValidatedRelayChatRequest validatedRequest = new ValidatedRelayChatRequest(
                    request, rootNode, requestBody.getBytes(StandardCharsets.UTF_8)
            ).withRequestContext("/v1/messages", Map.of(
                    "anthropic-version", "2023-06-01",
                    "anthropic-beta", "feature-a"
            ));
            ChannelEntity channel = new ChannelEntity();
            channel.setId(101);
            channel.setType(ChannelConstants.TYPE_VERTEX_AI);
            channel.setParamOverride("{}");
            channel.setHeaderOverride("{}");
            return new RelayContext(
                    new TokenContext(1, 2, "token", 1000, 0, false, false,
                            null, "default", false, null, -1L, false),
                    validatedRequest,
                    "default",
                    "claude-sonnet-4",
                    "claude-sonnet-4-upstream",
                    0,
                    new AbilityEntity(),
                    channel,
                    com.tingyao.ai.newapi.domain.channel.affinity.ChannelAffinityPreselectResult.empty(),
                    usingKey,
                    0,
                    false
            );
        } catch (Exception exception) {
            throw new IllegalStateException(exception);
        }
    }
}
