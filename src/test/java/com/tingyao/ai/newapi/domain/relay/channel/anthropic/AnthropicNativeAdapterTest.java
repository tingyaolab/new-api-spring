package com.tingyao.ai.newapi.domain.relay.channel.anthropic;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.common.context.TokenContext;
import com.tingyao.ai.newapi.domain.channel.ChannelConstants;
import com.tingyao.ai.newapi.domain.relay.common.RelayContext;
import com.tingyao.ai.newapi.domain.relay.common.RelayStreamUpstreamResponse;
import com.tingyao.ai.newapi.domain.relay.common.ValidatedRelayChatRequest;
import com.tingyao.ai.newapi.domain.relay.helper.ChannelKeyCodec;
import com.tingyao.ai.newapi.domain.relay.override.HeaderOverrideEngine;
import com.tingyao.ai.newapi.domain.relay.override.ParamOverrideEngine;
import com.tingyao.ai.newapi.domain.relay.protocol.anthropic.AnthropicSettingsResolver;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.entity.AbilityEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.entity.ChannelEntity;
import com.tingyao.ai.newapi.web.dto.relay.RelayChatCompletionRequest;
import java.nio.charset.StandardCharsets;
import java.io.ByteArrayInputStream;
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
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.ArgumentMatchers.any;

class AnthropicNativeAdapterTest {

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void usesAnthropicEndpointAndProtocolHeaders() throws Exception {
        AtomicReference<ClientRequest> capturedRequest = new AtomicReference<>();
        WebClient.Builder webClientBuilder = WebClient.builder().exchangeFunction(request -> {
            capturedRequest.set(request);
            return Mono.just(ClientResponse.create(HttpStatus.OK)
                    .header("request-id", "upstream-request")
                    .body("{\"usage\":{\"input_tokens\":10,\"output_tokens\":2}}")
                    .build());
        });
        HeaderOverrideEngine headerOverrideEngine = mock(HeaderOverrideEngine.class);
        when(headerOverrideEngine.resolve(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.anyBoolean()))
                .thenReturn(Map.of());
        AnthropicSettingsResolver settingsResolver = mock(AnthropicSettingsResolver.class);
        when(settingsResolver.resolveDefaultMaxTokens("claude-sonnet-4-upstream")).thenReturn(4096);
        doNothing().when(settingsResolver).appendModelHeaders(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any());
        AnthropicNativeAdapter adapter = new AnthropicNativeAdapter(
                webClientBuilder,
                HttpClient.newHttpClient(),
                objectMapper,
                mock(ChannelKeyCodec.class),
                new ParamOverrideEngine(objectMapper),
                headerOverrideEngine,
                settingsResolver
        );

        var response = adapter.invoke(relayContext());

        assertThat(response.getBody()).contains("input_tokens");
        assertThat(capturedRequest.get().url().toString()).isEqualTo("https://anthropic.example/v1/messages");
        assertThat(capturedRequest.get().headers().getFirst("x-api-key")).isEqualTo("channel-key");
        assertThat(capturedRequest.get().headers().getFirst("anthropic-version")).isEqualTo("2023-06-01");
        assertThat(capturedRequest.get().headers().getFirst("anthropic-beta")).isEqualTo("feature-a");
        verify(settingsResolver).resolveDefaultMaxTokens("claude-sonnet-4-upstream");
    }

    @Test
    void opensAnthropicSseStreamWithProtocolHeaders() throws Exception {
        HttpClient upstreamHttpClient = mock(HttpClient.class);
        @SuppressWarnings("unchecked")
        HttpResponse<java.io.InputStream> upstreamResponse = mock(HttpResponse.class);
        when(upstreamResponse.statusCode()).thenReturn(200);
        when(upstreamResponse.headers()).thenReturn(java.net.http.HttpHeaders.of(Map.of(
                "content-type", List.of("text/event-stream"),
                "request-id", List.of("stream-request")
        ), (name, value) -> true));
        when(upstreamResponse.body()).thenReturn(new ByteArrayInputStream(
                "data: {\"type\":\"message_stop\"}\n".getBytes(StandardCharsets.UTF_8)));
        when(upstreamHttpClient.send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class)))
                .thenReturn(upstreamResponse);

        HeaderOverrideEngine headerOverrideEngine = mock(HeaderOverrideEngine.class);
        when(headerOverrideEngine.resolve(any(), any(), any(), any(), org.mockito.ArgumentMatchers.anyBoolean()))
                .thenReturn(Map.of());
        AnthropicSettingsResolver settingsResolver = mock(AnthropicSettingsResolver.class);
        when(settingsResolver.resolveDefaultMaxTokens("claude-sonnet-4-upstream")).thenReturn(4096);
        doNothing().when(settingsResolver).appendModelHeaders(any(), any());
        AnthropicNativeAdapter adapter = new AnthropicNativeAdapter(
                WebClient.builder(),
                upstreamHttpClient,
                objectMapper,
                mock(ChannelKeyCodec.class),
                new ParamOverrideEngine(objectMapper),
                headerOverrideEngine,
                settingsResolver
        );

        RelayStreamUpstreamResponse response = adapter.openStream(relayContext());

        org.mockito.ArgumentCaptor<HttpRequest> requestCaptor = org.mockito.ArgumentCaptor.forClass(HttpRequest.class);
        verify(upstreamHttpClient).send(requestCaptor.capture(), any(HttpResponse.BodyHandler.class));
        HttpRequest request = requestCaptor.getValue();
        assertThat(request.uri().toString()).isEqualTo("https://anthropic.example/v1/messages");
        assertThat(request.headers().firstValue("x-api-key")).hasValue("channel-key");
        assertThat(request.headers().firstValue("anthropic-version")).hasValue("2023-06-01");
        assertThat(request.headers().firstValue("anthropic-beta")).hasValue("feature-a");
        assertThat(request.headers().firstValue("Accept")).hasValue("text/event-stream");
        assertThat(response.getHeaders().getFirst("Content-Type")).isEqualTo("text/event-stream");
        assertThat(response.getUpstreamRequestId()).isEqualTo("stream-request");
    }

    private RelayContext relayContext() throws Exception {
        String requestBody = "{\"model\":\"claude-sonnet-4\",\"max_tokens\":0,"
                + "\"messages\":[{\"role\":\"user\",\"content\":\"Hello\"}]}";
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
        channel.setType(ChannelConstants.TYPE_ANTHROPIC);
        channel.setBaseUrl("https://anthropic.example/");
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
                "channel-key",
                0,
                false
        );
    }
}
