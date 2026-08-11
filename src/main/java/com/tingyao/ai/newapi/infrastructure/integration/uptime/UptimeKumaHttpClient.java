package com.tingyao.ai.newapi.infrastructure.integration.uptime;

import com.fasterxml.jackson.databind.JsonNode;
import io.netty.channel.ChannelOption;
import java.io.IOException;
import java.net.URI;
import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.client.reactive.ReactorClientHttpConnector;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.ClientResponse;
import reactor.core.publisher.Mono;
import reactor.netty.http.client.HttpClient;

/** 复现 Go 普通 HTTP Client 的 Uptime Kuma JSON 调用。 */
@Component
public class UptimeKumaHttpClient {

    /** Go 单次 HTTP 请求超时。 */
    private static final Duration HTTP_TIMEOUT = Duration.ofSeconds(10);

    private final WebClient webClient;

    public UptimeKumaHttpClient(WebClient.Builder webClientBuilder) {
        // Go 允许管理员配置内网实例，因此此处不套用通用 SSRF 拦截策略。
        HttpClient httpClient = HttpClient.create()
                .option(ChannelOption.CONNECT_TIMEOUT_MILLIS, (int) HTTP_TIMEOUT.toMillis())
                .responseTimeout(HTTP_TIMEOUT)
                .followRedirect(true);
        this.webClient = webClientBuilder.clone()
                .clientConnector(new ReactorClientHttpConnector(httpClient))
                .build();
    }

    public CompletableFuture<JsonNode> getJson(String rawUrl) {
        try {
            URI uri = URI.create(rawUrl);
            return webClient.get()
                    .uri(uri)
                    .accept(MediaType.APPLICATION_JSON)
                    .exchangeToMono(this::decodeResponse)
                    .timeout(HTTP_TIMEOUT)
                    .toFuture();
        } catch (RuntimeException exception) {
            return CompletableFuture.failedFuture(exception);
        }
    }

    private Mono<JsonNode> decodeResponse(ClientResponse response) {
        HttpStatusCode statusCode = response.statusCode();
        if (statusCode.value() == 200) {
            return response.bodyToMono(JsonNode.class);
        }
        return response.releaseBody()
                .then(Mono.error(new IOException("Uptime Kuma endpoint returned HTTP " + statusCode.value())));
    }
}
