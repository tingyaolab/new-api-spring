package com.tingyao.ai.newapi.infrastructure.security.ssrf;

import com.tingyao.ai.newapi.bootstrap.config.SsrfProperties;
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** 验证受控客户端在实际连接与跳转时仍经过地址策略。 */
class SsrfProtectedRemoteContentClientTest {

    private HttpServer httpServer;
    private SsrfProperties properties;

    @BeforeEach
    void setUp() throws Exception {
        httpServer = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        httpServer.createContext("/video", exchange -> {
            byte[] content = "video".getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "video/mp4");
            exchange.sendResponseHeaders(200, content.length);
            exchange.getResponseBody().write(content);
            exchange.close();
        });
        httpServer.createContext("/redirect", exchange -> {
            exchange.getResponseHeaders().add("Location", "/video");
            exchange.sendResponseHeaders(302, -1);
            exchange.close();
        });
        httpServer.createContext("/form", exchange -> {
            byte[] content = exchange.getRequestBody().readAllBytes();
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, content.length);
            exchange.getResponseBody().write(content);
            exchange.close();
        });
        httpServer.createContext("/delete", exchange -> {
            byte[] content = exchange.getRequestBody().readAllBytes();
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, content.length);
            exchange.getResponseBody().write(content);
            exchange.close();
        });
        httpServer.start();
        properties = new SsrfProperties();
        properties.setAllowPrivateIp(true);
        properties.setAllowedPorts(java.util.List.of(String.valueOf(httpServer.getAddress().getPort())));
    }

    @AfterEach
    void tearDown() {
        httpServer.stop(0);
    }

    @Test
    void downloadsContentThroughValidatedResolver() throws Exception {
        try (RemoteContentResponse response = client().get(url("/video"))) {
            assertThat(response.getStatusCode()).isEqualTo(200);
            assertThat(response.getContentType()).isEqualTo("video/mp4");
            assertThat(response.getBody().readAllBytes()).isEqualTo("video".getBytes(StandardCharsets.UTF_8));
        }
    }

    @Test
    void validatesEveryRedirectTarget() throws Exception {
        try (RemoteContentResponse response = client().get(url("/redirect"))) {
            assertThat(response.getStatusCode()).isEqualTo(200);
            assertThat(response.getBody().readAllBytes()).isEqualTo("video".getBytes(StandardCharsets.UTF_8));
        }
    }

    @Test
    void rejectsPrivateTargetWhenProtectionDisallowsIt() {
        properties.setAllowPrivateIp(false);

        assertThatThrownBy(() -> client().get(url("/video"))).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void postsContentThroughValidatedResolver() throws Exception {
        byte[] requestBody = "grant_type=refresh_token".getBytes(StandardCharsets.UTF_8);

        try (RemoteContentResponse response = client().post(url("/form"),
                java.util.Map.of("Content-Type", "application/x-www-form-urlencoded"), requestBody, "", null)) {
            assertThat(response.getStatusCode()).isEqualTo(200);
            assertThat(response.getBody().readAllBytes()).isEqualTo(requestBody);
        }
    }

    @Test
    void deletesContentThroughValidatedResolver() throws Exception {
        byte[] requestBody = "{\"name\":\"llama3:8b\"}".getBytes(StandardCharsets.UTF_8);

        try (RemoteContentResponse response = client().delete(url("/delete"),
                java.util.Map.of("Content-Type", "application/json"), requestBody, null)) {
            assertThat(response.getStatusCode()).isEqualTo(200);
            assertThat(response.getBody().readAllBytes()).isEqualTo(requestBody);
        }
    }

    private SsrfProtectedRemoteContentClient client() {
        SsrfAddressPolicy addressPolicy = new SsrfAddressPolicy(properties);
        SsrfProtectedDnsResolver dnsResolver = new SsrfProtectedDnsResolver(properties, addressPolicy,
                new DefaultHostAddressResolver());
        return new SsrfProtectedRemoteContentClient(new SsrfUrlPolicy(properties, addressPolicy), dnsResolver);
    }

    private String url(String path) {
        return "http://127.0.0.1:" + httpServer.getAddress().getPort() + path;
    }
}
