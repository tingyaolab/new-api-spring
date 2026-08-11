package com.tingyao.ai.newapi.domain.channel.upstream;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.domain.channel.ChannelDefaultBaseUrlResolver;
import com.tingyao.ai.newapi.domain.relay.helper.ChannelKeyCodec;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.entity.ChannelEntity;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.ArgumentMatchers;

import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ChannelUpstreamModelClientTest {

    @Test
    void fetchModelIdsUsesGeminiEndpointAndApiKeyHeader() throws Exception {
        TestContext context = newContext("""
                {
                  "models": [
                    {"name": "models/gemini-2.5-flash"},
                    {"name": "models/gemini-2.5-pro"}
                  ]
                }
                """);
        ChannelEntity channel = channel(24, null);

        List<String> modelIds = context.client().fetchModelIds(channel);

        HttpRequest request = context.captureRequest();
        assertThat(request.uri().toString()).isEqualTo("https://generativelanguage.googleapis.com/v1beta/models");
        assertThat(request.headers().firstValue("x-goog-api-key")).contains("sk-test");
        assertThat(request.headers().firstValue("Authorization")).isEmpty();
        assertThat(modelIds).containsExactly("gemini-2.5-flash", "gemini-2.5-pro");
    }

    @Test
    void fetchModelIdsUsesOllamaTagsEndpoint() throws Exception {
        TestContext context = newContext("""
                {
                  "models": [
                    {"name": "llama3.1"},
                    {"name": "qwen2.5"}
                  ]
                }
                """);
        ChannelEntity channel = channel(4, null);

        List<String> modelIds = context.client().fetchModelIds(channel);

        HttpRequest request = context.captureRequest();
        assertThat(request.uri().toString()).isEqualTo("http://localhost:11434/api/tags");
        assertThat(request.headers().firstValue("Authorization")).contains("Bearer sk-test");
        assertThat(modelIds).containsExactly("llama3.1", "qwen2.5");
    }

    @Test
    void fetchModelIdsUsesDeepSeekDefaultBaseUrl() throws Exception {
        TestContext context = newContext("""
                {
                  "data": [
                    {"id": "deepseek-v3"}
                  ]
                }
                """);
        ChannelEntity channel = channel(43, null);

        List<String> modelIds = context.client().fetchModelIds(channel);

        HttpRequest request = context.captureRequest();
        assertThat(request.uri().toString()).isEqualTo("https://api.deepseek.com/v1/models");
        assertThat(request.headers().firstValue("Authorization")).contains("Bearer sk-test");
        assertThat(modelIds).containsExactly("deepseek-v3");
    }

    @Test
    void fetchModelIdsUsesSpecialOpenAiBaseUrl() throws Exception {
        TestContext context = newContext("""
                {
                  "data": [
                    {"id": "glm-4.5"}
                  ]
                }
                """);
        ChannelEntity channel = channel(26, "glm-coding-plan");

        List<String> modelIds = context.client().fetchModelIds(channel);

        HttpRequest request = context.captureRequest();
        assertThat(request.uri().toString()).isEqualTo("https://open.bigmodel.cn/api/coding/paas/v4/models");
        assertThat(modelIds).containsExactly("glm-4.5");
    }

    @Test
    void fetchModelIdsUsesClaudeHeadersAndHeaderOverride() throws Exception {
        TestContext context = newContext("""
                {
                  "data": [
                    {"id": "claude-sonnet-4"}
                  ]
                }
                """);
        ChannelEntity channel = channel(14, "");
        channel.setHeaderOverride("""
                {
                  "X-Trace-Key": "trace-{api_key}",
                  "regex:^x-client-": "ignored"
                }
                """);

        List<String> modelIds = context.client().fetchModelIds(channel);

        HttpRequest request = context.captureRequest();
        assertThat(request.uri().toString()).isEqualTo("https://api.anthropic.com/v1/models");
        assertThat(request.headers().firstValue("x-api-key")).contains("sk-test");
        assertThat(request.headers().firstValue("anthropic-version")).contains("2023-06-01");
        assertThat(request.headers().firstValue("X-Trace-Key")).contains("trace-sk-test");
        assertThat(request.headers().firstValue("regex:^x-client-")).isEmpty();
        assertThat(modelIds).containsExactly("claude-sonnet-4");
    }

    @Test
    void fetchModelIdsForProbeUsesGenericOpenAiPathForAli() throws Exception {
        TestContext context = newContext("""
                {
                  "data": [
                    {"id": "qwen-plus"}
                  ]
                }
                """);
        ChannelEntity channel = channel(17, null);

        List<String> modelIds = context.client().fetchModelIdsForProbe(channel);

        HttpRequest request = context.captureRequest();
        assertThat(request.uri().toString()).isEqualTo("https://dashscope.aliyuncs.com/v1/models");
        assertThat(request.headers().firstValue("Authorization")).contains("Bearer sk-test");
        assertThat(modelIds).containsExactly("qwen-plus");
    }

    @Test
    void fetchModelIdsForProbeUsesBearerHeaderForClaude() throws Exception {
        TestContext context = newContext("""
                {
                  "data": [
                    {"id": "claude-sonnet-4"}
                  ]
                }
                """);
        ChannelEntity channel = channel(14, null);

        List<String> modelIds = context.client().fetchModelIdsForProbe(channel);

        HttpRequest request = context.captureRequest();
        assertThat(request.uri().toString()).isEqualTo("https://api.anthropic.com/v1/models");
        assertThat(request.headers().firstValue("Authorization")).contains("Bearer sk-test");
        assertThat(request.headers().firstValue("x-api-key")).isEmpty();
        assertThat(request.headers().firstValue("anthropic-version")).isEmpty();
        assertThat(modelIds).containsExactly("claude-sonnet-4");
    }

    private TestContext newContext(String responseBody) throws Exception {
        HttpClient httpClient = mock(HttpClient.class);
        @SuppressWarnings("unchecked")
        HttpResponse<String> response = mock(HttpResponse.class);
        ChannelKeyCodec channelKeyCodec = mock(ChannelKeyCodec.class);
        when(response.statusCode()).thenReturn(200);
        when(response.body()).thenReturn(responseBody);
        when(channelKeyCodec.decode(any(ChannelEntity.class))).thenReturn("sk-test");
        when(httpClient.send(
                any(HttpRequest.class),
                ArgumentMatchers.<HttpResponse.BodyHandler<String>>any()))
                .thenReturn(response);
        ChannelUpstreamModelClient client = new ChannelUpstreamModelClient(
                httpClient,
                new ObjectMapper(),
                channelKeyCodec,
                new ChannelDefaultBaseUrlResolver());
        return new TestContext(client, httpClient);
    }

    private ChannelEntity channel(Integer type, String baseUrl) {
        ChannelEntity channel = new ChannelEntity();
        channel.setId(10);
        channel.setType(type);
        channel.setBaseUrl(baseUrl);
        channel.setKeyCiphertext("sk-test");
        return channel;
    }

    private static class TestContext {

        private final ChannelUpstreamModelClient client;
        private final HttpClient httpClient;

        private TestContext(ChannelUpstreamModelClient client, HttpClient httpClient) {
            this.client = client;
            this.httpClient = httpClient;
        }

        private ChannelUpstreamModelClient client() {
            return client;
        }

        private HttpRequest captureRequest() throws Exception {
            ArgumentCaptor<HttpRequest> requestCaptor = ArgumentCaptor.forClass(HttpRequest.class);
            org.mockito.Mockito.verify(httpClient).send(
                    requestCaptor.capture(),
                    ArgumentMatchers.<HttpResponse.BodyHandler<String>>any());
            return requestCaptor.getValue();
        }
    }
}
