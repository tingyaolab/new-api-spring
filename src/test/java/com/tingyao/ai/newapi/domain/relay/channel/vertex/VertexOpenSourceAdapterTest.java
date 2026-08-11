package com.tingyao.ai.newapi.domain.relay.channel.vertex;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.common.context.TokenContext;
import com.tingyao.ai.newapi.common.error.BusinessException;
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
import com.tingyao.ai.newapi.infrastructure.persistence.channel.entity.AbilityEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.entity.ChannelEntity;
import com.tingyao.ai.newapi.web.dto.relay.RelayChatCompletionRequest;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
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
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isA;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class VertexOpenSourceAdapterTest {

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void invokesOpenSourceEndpointWithServiceAccountCredentials() {
        // 捕获真实发出的请求以验证 URL 与认证头。
        AtomicReference<ClientRequest> capturedRequest = new AtomicReference<>();
        WebClient.Builder webClientBuilder = responseCapturingBuilder(capturedRequest);
        // 该分支模拟服务账号 JSON 配置。
        VertexAiSettingsResolver settingsResolver = settingsResolver(false);
        VertexAiUrlBuilder urlBuilder = mock(VertexAiUrlBuilder.class);
        // URL 必须落在 Vertex OpenAI-compatible 固定端点。
        when(urlBuilder.buildOpenSourceChatCompletionsUrlWithServiceAccount(
                any(), eq("meta/llama-3.1-405b-instruct-maas"), eq("vertex-project")))
                .thenReturn("https://vertex.example/v1beta1/projects/vertex-project/endpoints/openapi/chat/completions");
        VertexAiAccessTokenService accessTokenService = mock(VertexAiAccessTokenService.class);
        // OAuth token 同时提供计费项目与 Bearer 凭据。
        when(accessTokenService.getAccessToken(eq(101), eq("service-account-json")))
                .thenReturn(serviceAccountToken());
        AtomicReference<JsonNode> capturedBody = new AtomicReference<>();
        VertexOpenSourceAdapter adapter = newAdapter(
                webClientBuilder, settingsResolver, urlBuilder, accessTokenService, capturedBody);

        var response = adapter.invoke(relayContext("service-account-json"));

        // 响应保持 OpenAI usage 结构，由既有结算链继续处理。
        assertThat(response.getBody()).contains("prompt_tokens");
        assertThat(capturedRequest.get().url().toString()).isEqualTo(
                "https://vertex.example/v1beta1/projects/vertex-project/endpoints/openapi/chat/completions");
        assertThat(capturedRequest.get().headers().getFirst("Authorization")).isEqualTo("Bearer access-token");
        assertThat(capturedRequest.get().headers().getFirst("x-goog-user-project")).isEqualTo("vertex-project");
        assertThat(capturedRequest.get().headers().getFirst("x-api-key")).isNull();
        assertThat(capturedBody.get().path("model").asText()).isEqualTo("meta/llama-3.1-405b-instruct-maas");
        verify(accessTokenService).getAccessToken(101, "service-account-json");
    }

    @Test
    void rejectsApiKeyModeBeforeRequestingAccessToken() {
        // Go OpenSource 模式不允许回退为 API Key 鉴权。
        VertexAiAccessTokenService accessTokenService = mock(VertexAiAccessTokenService.class);
        VertexOpenSourceAdapter adapter = newAdapter(
                WebClient.builder(),
                settingsResolver(true),
                mock(VertexAiUrlBuilder.class),
                accessTokenService,
                new AtomicReference<>()
        );

        assertThatThrownBy(() -> adapter.invoke(relayContext("vertex-api-key")))
                .isInstanceOf(BusinessException.class)
                .hasMessage("Vertex AI OpenSource mode does not support API key authentication");
        verify(accessTokenService, org.mockito.Mockito.never()).getAccessToken(any(), any());
    }

    @Test
    void opensSseStreamWithServiceAccountCredentials() throws Exception {
        HttpClient upstreamHttpClient = mock(HttpClient.class);
        // 模拟成功协商 SSE 的 Vertex 上游响应。
        @SuppressWarnings("unchecked")
        HttpResponse<java.io.InputStream> upstreamResponse = mock(HttpResponse.class);
        when(upstreamResponse.statusCode()).thenReturn(200);
        when(upstreamResponse.headers()).thenReturn(java.net.http.HttpHeaders.of(Map.of(
                "content-type", List.of("text/event-stream"),
                "x-goog-request-id", List.of("vertex-open-source-stream-request")
        ), (name, value) -> true));
        when(upstreamResponse.body()).thenReturn(new ByteArrayInputStream(
                "data: {\"choices\":[{\"delta\":{\"content\":\"Hello\"}}]}\n"
                .getBytes(StandardCharsets.UTF_8)));
        when(upstreamHttpClient.send(any(HttpRequest.class), isA(HttpResponse.BodyHandler.class)))
                .thenReturn(upstreamResponse);
        // 流式不应改变 OpenSource 的固定上游地址。
        VertexAiUrlBuilder urlBuilder = mock(VertexAiUrlBuilder.class);
        when(urlBuilder.buildOpenSourceChatCompletionsUrlWithServiceAccount(
                any(), eq("meta/llama-3.1-405b-instruct-maas"), eq("vertex-project")))
                .thenReturn("https://vertex.example/v1beta1/projects/vertex-project/endpoints/openapi/chat/completions");
        // 服务账号 token 同时用于 OAuth 与项目计费头。
        VertexAiAccessTokenService accessTokenService = mock(VertexAiAccessTokenService.class);
        when(accessTokenService.getAccessToken(eq(101), eq("service-account-json")))
                .thenReturn(serviceAccountToken());
        VertexOpenSourceAdapter adapter = newAdapter(
                WebClient.builder(),
                upstreamHttpClient,
                settingsResolver(false),
                urlBuilder,
                accessTokenService,
                new AtomicReference<>()
        );

        RelayStreamUpstreamResponse response = adapter.openStream(relayContext("service-account-json"));

        // 捕获底层请求，确认流式路径不退回普通 OpenAI base URL。
        org.mockito.ArgumentCaptor<HttpRequest> requestCaptor = org.mockito.ArgumentCaptor.forClass(HttpRequest.class);
        verify(upstreamHttpClient).send(requestCaptor.capture(), isA(HttpResponse.BodyHandler.class));
        HttpRequest request = requestCaptor.getValue();
        assertThat(request.uri().toString()).isEqualTo(
                "https://vertex.example/v1beta1/projects/vertex-project/endpoints/openapi/chat/completions");
        assertThat(request.headers().firstValue("Accept")).hasValue("text/event-stream");
        assertThat(request.headers().firstValue("Authorization")).hasValue("Bearer access-token");
        assertThat(request.headers().firstValue("x-goog-user-project")).hasValue("vertex-project");
        assertThat(response.hasBufferedBody()).isFalse();
        assertThat(response.getHeaders().getFirst("Content-Type")).isEqualTo("text/event-stream");
        assertThat(response.getUpstreamRequestId()).isEqualTo("vertex-open-source-stream-request");
        response.close();
    }

    @Test
    void buffersNonSseResponseBeforeOpenSourceStreamStarts() throws Exception {
        HttpClient upstreamHttpClient = mock(HttpClient.class);
        // 即使 HTTP 成功，JSON 响应也不能被当作 SSE 透传。
        @SuppressWarnings("unchecked")
        HttpResponse<java.io.InputStream> upstreamResponse = mock(HttpResponse.class);
        when(upstreamResponse.statusCode()).thenReturn(200);
        when(upstreamResponse.headers()).thenReturn(java.net.http.HttpHeaders.of(
                Map.of("content-type", List.of("application/json")), (name, value) -> true));
        when(upstreamResponse.body()).thenReturn(new ByteArrayInputStream(
                "{\"error\":{\"message\":\"unexpected content type\"}}".getBytes(StandardCharsets.UTF_8)));
        when(upstreamHttpClient.send(any(HttpRequest.class), isA(HttpResponse.BodyHandler.class)))
                .thenReturn(upstreamResponse);
        VertexAiUrlBuilder urlBuilder = mock(VertexAiUrlBuilder.class);
        when(urlBuilder.buildOpenSourceChatCompletionsUrlWithServiceAccount(
                any(), eq("meta/llama-3.1-405b-instruct-maas"), eq("vertex-project")))
                .thenReturn("https://vertex.example/v1beta1/projects/vertex-project/endpoints/openapi/chat/completions");
        VertexAiAccessTokenService accessTokenService = mock(VertexAiAccessTokenService.class);
        when(accessTokenService.getAccessToken(eq(101), eq("service-account-json")))
                .thenReturn(serviceAccountToken());
        VertexOpenSourceAdapter adapter = newAdapter(
                WebClient.builder(),
                upstreamHttpClient,
                settingsResolver(false),
                urlBuilder,
                accessTokenService,
                new AtomicReference<>()
        );

        RelayStreamUpstreamResponse response = adapter.openStream(relayContext("service-account-json"));

        // 成功状态但非 SSE 必须进入统一的缓冲错误路径。
        assertThat(response.hasBufferedBody()).isTrue();
        assertThat(response.getBufferedBody()).contains("unexpected content type");
        assertThat(response.getBufferedReason()).contains("non-sse content-type");
    }

    @Test
    void rejectsApiKeyModeBeforeOpeningOpenSourceStream() {
        HttpClient upstreamHttpClient = mock(HttpClient.class);
        VertexAiAccessTokenService accessTokenService = mock(VertexAiAccessTokenService.class);
        VertexOpenSourceAdapter adapter = newAdapter(
                WebClient.builder(),
                upstreamHttpClient,
                settingsResolver(true),
                mock(VertexAiUrlBuilder.class),
                accessTokenService,
                new AtomicReference<>()
        );

        // API Key 禁止在创建 HTTP 连接前失败，不能泄露为 Bearer。
        assertThatThrownBy(() -> adapter.openStream(relayContext("vertex-api-key")))
                .isInstanceOf(BusinessException.class)
                .hasMessage("Vertex AI OpenSource mode does not support API key authentication");
        verifyNoInteractions(upstreamHttpClient);
        verify(accessTokenService, org.mockito.Mockito.never()).getAccessToken(any(), any());
    }

    private WebClient.Builder responseCapturingBuilder(AtomicReference<ClientRequest> capturedRequest) {
        return WebClient.builder().exchangeFunction(request -> {
            // 交换函数替代网络调用，并保留待断言的请求对象。
            capturedRequest.set(request);
            return Mono.just(ClientResponse.create(HttpStatus.OK)
                    .header("x-goog-request-id", "vertex-open-source-request")
                    .body("{\"usage\":{\"prompt_tokens\":10,\"completion_tokens\":2}}")
                    .build());
        });
    }

    private VertexAiSettingsResolver settingsResolver(boolean apiKeyMode) {
        // 按上游模型解析，确保覆盖渠道模型映射后的判定。
        VertexAiSettingsResolver settingsResolver = mock(VertexAiSettingsResolver.class);
        when(settingsResolver.isVertexChannel(any())).thenReturn(true);
        when(settingsResolver.resolveRequestMode("meta/llama-3.1-405b-instruct-maas"))
                .thenReturn(VertexAiRequestMode.OPEN_SOURCE);
        when(settingsResolver.resolve(any(), eq("meta/llama-3.1-405b-instruct-maas")))
                .thenReturn(new VertexAiChannelSettings(apiKeyMode ? "api_key" : "json", "us-central1"));
        return settingsResolver;
    }

    private VertexOpenSourceAdapter newAdapter(WebClient.Builder webClientBuilder,
                                               VertexAiSettingsResolver settingsResolver,
                                               VertexAiUrlBuilder urlBuilder,
                                               VertexAiAccessTokenService accessTokenService,
                                               AtomicReference<JsonNode> capturedBody) {
        return newAdapter(
                webClientBuilder,
                HttpClient.newHttpClient(),
                settingsResolver,
                urlBuilder,
                accessTokenService,
                capturedBody
        );
    }

    private VertexOpenSourceAdapter newAdapter(WebClient.Builder webClientBuilder,
                                               HttpClient upstreamHttpClient,
                                               VertexAiSettingsResolver settingsResolver,
                                               VertexAiUrlBuilder urlBuilder,
                                               VertexAiAccessTokenService accessTokenService,
                                               AtomicReference<JsonNode> capturedBody) {
        HeaderOverrideEngine headerOverrideEngine = mock(HeaderOverrideEngine.class);
        // 未配置覆盖时仍走统一请求头覆盖接口。
        when(headerOverrideEngine.resolve(any(), any(), any(), any(), eq(false))).thenReturn(Map.of());
        ParamOverrideEngine paramOverrideEngine = mock(ParamOverrideEngine.class);
        when(paramOverrideEngine.apply(any(), any())).thenAnswer(invocation -> {
            JsonNode requestBody = invocation.getArgument(1);
            capturedBody.set(requestBody.deepCopy());
            return new RelayOverrideResult(requestBody, Map.of());
        });
        return new VertexOpenSourceAdapter(
                webClientBuilder,
                upstreamHttpClient,
                objectMapper,
                mock(ChannelKeyCodec.class),
                accessTokenService,
                settingsResolver,
                urlBuilder,
                paramOverrideEngine,
                headerOverrideEngine
        );
    }

    private VertexAiServiceAccountToken serviceAccountToken() {
        VertexAiCredentials credentials = new VertexAiCredentials();
        credentials.setProjectId("vertex-project");
        return new VertexAiServiceAccountToken(credentials, "access-token");
    }

    private RelayContext relayContext(String usingKey) {
        String requestBody = "{\"model\":\"llama-3.1-405b-instruct-maas\","
                + "\"messages\":[{\"role\":\"user\",\"content\":\"Hello\"}]}";
        try {
            JsonNode rootNode = objectMapper.readTree(requestBody);
            RelayChatCompletionRequest request = new RelayChatCompletionRequest();
            request.setModel("llama-3.1-405b-instruct-maas");
            ValidatedRelayChatRequest validatedRequest = new ValidatedRelayChatRequest(
                    request, rootNode, requestBody.getBytes(StandardCharsets.UTF_8)
            ).withRequestContext("/v1/chat/completions", Map.of());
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
                    "llama-3.1-405b-instruct-maas",
                    "meta/llama-3.1-405b-instruct-maas",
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
