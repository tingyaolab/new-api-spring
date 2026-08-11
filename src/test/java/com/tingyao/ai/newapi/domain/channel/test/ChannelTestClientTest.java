package com.tingyao.ai.newapi.domain.channel.test;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.domain.channel.multikey.ChannelKeySelection;
import com.tingyao.ai.newapi.domain.channel.multikey.ChannelKeyRuntimeService;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.entity.ChannelEntity;
import org.junit.jupiter.api.Test;

import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLParameters;
import java.io.IOException;
import java.net.Authenticator;
import java.net.CookieHandler;
import java.net.ProxySelector;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpHeaders;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.WebSocket;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.Flow;
import javax.net.ssl.SSLSession;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ChannelTestClientTest {

    private final ChannelTestClient client = new ChannelTestClient(
            mock(HttpClient.class),
            new ObjectMapper(),
            mock(ChannelKeyRuntimeService.class),
            new ChannelTestRequestFactory(new ObjectMapper())
    );

    @Test
    void detectResponseErrorAcceptsValidStreamEvent() {
        String body = "data: {\"choices\":[{\"delta\":{\"content\":\"hi\"}}]}\n\n";

        assertThat(client.detectResponseError(body, true)).isNull();
    }

    @Test
    void detectResponseErrorExtractsStreamErrorMessage() {
        String body = "data: {\"error\":{\"message\":\"bad key\"}}\n\n";

        assertThat(client.detectResponseError(body, true)).isEqualTo("bad key");
    }

    @Test
    void detectResponseErrorRejectsStreamWithoutValidEvent() {
        String body = "event: ping\n\n";

        assertThat(client.detectResponseError(body, true))
                .isEqualTo("stream response body does not contain a valid stream event");
    }

    @Test
    void sendChatCompletionsUsesEmbeddingsEndpointWhenModelLooksLikeEmbedding() throws Exception {
        CapturingHttpClient httpClient = new CapturingHttpClient("{\"data\":[]}");
        ChannelTestClient endpointClient = newClient(httpClient);

        ChannelTestClientResult result = endpointClient.sendChatCompletions(channel(), "text-embedding-3-small", false);

        assertThat(result.getStatusCode()).isEqualTo(200);
        assertThat(httpClient.lastRequest.uri().getPath()).isEqualTo("/v1/embeddings");
        assertThat(httpClient.lastBody()).contains("\"input\":[\"hello world\"]");
    }

    @Test
    void sendChatCompletionsRejectsGoPathBodyMismatchForBgeReranker() throws Exception {
        CapturingHttpClient httpClient = new CapturingHttpClient("{\"results\":[]}");
        ChannelTestClient endpointClient = newClient(httpClient);

        ChannelTestClientResult result = endpointClient.sendChatCompletions(channel(), "bge-reranker-v2", false);

        assertThat(result.isLocalError()).isTrue();
        assertThat(httpClient.lastRequest).isNull();
    }

    @Test
    void sendChatCompletionsUsesResponsesEndpointWhenModelLooksLikeCodex() throws Exception {
        CapturingHttpClient httpClient = new CapturingHttpClient("{\"id\":\"resp_1\"}");
        ChannelTestClient endpointClient = newClient(httpClient);

        ChannelTestClientResult result = endpointClient.sendChatCompletions(channel(), "gpt-5-codex", true);

        assertThat(result.getStatusCode()).isEqualTo(200);
        assertThat(httpClient.lastRequest.uri().getPath()).isEqualTo("/v1/responses");
        assertThat(httpClient.lastBody()).contains("\"input\":[{\"role\":\"user\",\"content\":\"hi\"}]");
        assertThat(httpClient.lastBody()).contains("\"stream\":true");
    }

    @Test
    void sendChatCompletionsUsesResponsesCompactEndpointWhenModelHasCompactSuffix() throws Exception {
        CapturingHttpClient httpClient = new CapturingHttpClient("{\"id\":\"compact_1\"}");
        ChannelTestClient endpointClient = newClient(httpClient);

        ChannelTestClientResult result = endpointClient.sendChatCompletions(
                channel(), "gpt-5-codex-openai-compact", true);

        assertThat(result.getStatusCode()).isEqualTo(200);
        assertThat(httpClient.lastRequest.uri().getPath()).isEqualTo("/v1/responses/compact");
        assertThat(httpClient.lastBody()).contains("\"input\":[{\"role\":\"user\",\"content\":\"hi\"}]");
        assertThat(httpClient.lastBody()).doesNotContain("\"stream\"");
    }

    private ChannelTestClient newClient(HttpClient httpClient) {
        ChannelKeyRuntimeService keyRuntimeService = mock(ChannelKeyRuntimeService.class);
        when(keyRuntimeService.select(org.mockito.ArgumentMatchers.any()))
                .thenReturn(new ChannelKeySelection("sk-test", 0, false));
        ObjectMapper objectMapper = new ObjectMapper();
        return new ChannelTestClient(httpClient, objectMapper, keyRuntimeService,
                new ChannelTestRequestFactory(objectMapper));
    }

    private ChannelEntity channel() {
        ChannelEntity channel = new ChannelEntity();
        channel.setId(1);
        channel.setBaseUrl("https://example.com/");
        return channel;
    }

    private static class CapturingHttpClient extends HttpClient {
        private final String responseBody;
        private HttpRequest lastRequest;

        private CapturingHttpClient(String responseBody) {
            this.responseBody = responseBody;
        }

        @Override
        public <T> HttpResponse<T> send(HttpRequest request, HttpResponse.BodyHandler<T> responseBodyHandler)
                throws IOException, InterruptedException {
            this.lastRequest = request;
            @SuppressWarnings("unchecked")
            T body = (T) responseBody;
            return new SimpleHttpResponse<>(request, body);
        }

        String lastBody() throws Exception {
            StringBuilder builder = new StringBuilder();
            CompletableFuture<Void> completed = new CompletableFuture<>();
            lastRequest.bodyPublisher().orElseThrow().subscribe(new Flow.Subscriber<>() {
                @Override
                public void onSubscribe(Flow.Subscription value) {
                    value.request(Long.MAX_VALUE);
                }

                @Override
                public void onNext(ByteBuffer item) {
                    builder.append(StandardCharsets.UTF_8.decode(item));
                }

                @Override
                public void onError(Throwable throwable) {
                    completed.completeExceptionally(throwable);
                }

                @Override
                public void onComplete() {
                    completed.complete(null);
                }
            });
            completed.get();
            return builder.toString();
        }

        @Override
        public Optional<CookieHandler> cookieHandler() { return Optional.empty(); }

        @Override
        public Optional<Duration> connectTimeout() { return Optional.empty(); }

        @Override
        public Redirect followRedirects() { return Redirect.NEVER; }

        @Override
        public Optional<ProxySelector> proxy() { return Optional.empty(); }

        @Override
        public SSLContext sslContext() { return null; }

        @Override
        public SSLParameters sslParameters() { return null; }

        @Override
        public Optional<Authenticator> authenticator() { return Optional.empty(); }

        @Override
        public HttpClient.Version version() { return HttpClient.Version.HTTP_1_1; }

        @Override
        public Optional<Executor> executor() { return Optional.empty(); }

        @Override
        public <T> CompletableFuture<HttpResponse<T>> sendAsync(HttpRequest request, HttpResponse.BodyHandler<T> responseBodyHandler) {
            throw new UnsupportedOperationException();
        }

        @Override
        public <T> CompletableFuture<HttpResponse<T>> sendAsync(HttpRequest request,
                                                                HttpResponse.BodyHandler<T> responseBodyHandler,
                                                                HttpResponse.PushPromiseHandler<T> pushPromiseHandler) {
            throw new UnsupportedOperationException();
        }

        @Override
        public WebSocket.Builder newWebSocketBuilder() { throw new UnsupportedOperationException(); }
    }

    private record SimpleHttpResponse<T>(HttpRequest request, T body) implements HttpResponse<T> {
        @Override
        public int statusCode() { return 200; }

        @Override
        public HttpHeaders headers() { return HttpHeaders.of(java.util.Map.of(), (a, b) -> true); }

        @Override
        public Optional<HttpResponse<T>> previousResponse() { return Optional.empty(); }

        @Override
        public Optional<SSLSession> sslSession() { return Optional.empty(); }

        @Override
        public URI uri() { return request.uri(); }

        @Override
        public HttpClient.Version version() { return HttpClient.Version.HTTP_1_1; }
    }
}
