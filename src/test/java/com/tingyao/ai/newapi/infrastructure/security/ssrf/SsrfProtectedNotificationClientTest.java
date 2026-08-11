package com.tingyao.ai.newapi.infrastructure.security.ssrf;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.tingyao.ai.newapi.bootstrap.config.SsrfProperties;
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** 验证通知 POST 请求同样使用 SSRF 受控 DNS 解析和跳转校验。 */
class SsrfProtectedNotificationClientTest {

    private HttpServer httpServer;
    private SsrfProperties properties;
    private final AtomicReference<String> requestMethod = new AtomicReference<>();
    private final AtomicReference<String> requestBody = new AtomicReference<>();

    @BeforeEach
    void setUp() throws Exception {
        httpServer = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        httpServer.createContext("/webhook", exchange -> {
            requestMethod.set(exchange.getRequestMethod());
            requestBody.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            exchange.sendResponseHeaders(204, -1);
            exchange.close();
        });
        httpServer.createContext("/redirect", exchange -> {
            exchange.getResponseHeaders().add("Location", "/webhook");
            exchange.sendResponseHeaders(307, -1);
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
    void postsPayloadThroughValidatedResolver() throws Exception {
        client().post(url("/webhook"), Map.of("X-Notification-Test", "true"),
                "payload".getBytes(StandardCharsets.UTF_8));

        assertThat(requestMethod.get()).isEqualTo("POST");
        assertThat(requestBody.get()).isEqualTo("payload");
    }

    @Test
    void keepsPostMethodFor307RedirectAfterValidatingTarget() throws Exception {
        client().post(url("/redirect"), Map.of(), "payload".getBytes(StandardCharsets.UTF_8));

        assertThat(requestMethod.get()).isEqualTo("POST");
        assertThat(requestBody.get()).isEqualTo("payload");
    }

    @Test
    void rejectsPrivateTargetWhenProtectionDisallowsIt() {
        properties.setAllowPrivateIp(false);

        assertThatThrownBy(() -> client().post(url("/webhook"), Map.of(), new byte[0]))
                .isInstanceOf(IllegalArgumentException.class);
    }

    private SsrfProtectedNotificationClient client() {
        SsrfAddressPolicy addressPolicy = new SsrfAddressPolicy(properties);
        SsrfProtectedDnsResolver dnsResolver = new SsrfProtectedDnsResolver(properties, addressPolicy,
                new DefaultHostAddressResolver());
        return new SsrfProtectedNotificationClient(new SsrfUrlPolicy(properties, addressPolicy), dnsResolver);
    }

    private String url(String path) {
        return "http://127.0.0.1:" + httpServer.getAddress().getPort() + path;
    }
}
