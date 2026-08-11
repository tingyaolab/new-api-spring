package com.tingyao.ai.newapi.infrastructure.security.ssrf.json;

import com.tingyao.ai.newapi.bootstrap.config.SsrfProperties;
import com.tingyao.ai.newapi.infrastructure.security.ssrf.DefaultHostAddressResolver;
import com.tingyao.ai.newapi.infrastructure.security.ssrf.SsrfAddressPolicy;
import com.tingyao.ai.newapi.infrastructure.security.ssrf.SsrfProtectedDnsResolver;
import com.tingyao.ai.newapi.infrastructure.security.ssrf.SsrfUrlPolicy;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SsrfProtectedJsonClientTest {

    private HttpServer httpServer;
    private SsrfProperties properties;
    private final AtomicReference<String> authorization = new AtomicReference<>();

    @BeforeEach
    void setUp() throws Exception {
        httpServer = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        httpServer.createContext("/identity", exchange -> {
            authorization.set(exchange.getRequestHeaders().getFirst("Authorization"));
            byte[] body = "{\"success\":true,\"data\":\"wx-1\"}".getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        httpServer.createContext("/redirect", exchange -> {
            exchange.getResponseHeaders().add("Location", "/identity");
            exchange.sendResponseHeaders(302, -1);
            exchange.close();
        });
        httpServer.createContext("/external-redirect", exchange -> {
            exchange.getResponseHeaders().add("Location", "https://example.com/identity");
            exchange.sendResponseHeaders(302, -1);
            exchange.close();
        });
        httpServer.start();
        properties = new SsrfProperties();
        properties.setAllowPrivateIp(true);
        properties.setAllowedPorts(List.of(String.valueOf(httpServer.getAddress().getPort())));
    }

    @AfterEach
    void tearDown() {
        httpServer.stop(0);
    }

    @Test
    void followsValidatedRedirectAndKeepsAuthorizationHeader() throws Exception {
        String response = client().get(url("/redirect"), Map.of("Authorization", "relay-token"));

        assertThat(response).contains("wx-1");
        assertThat(authorization.get()).isEqualTo("relay-token");
    }

    @Test
    void rejectsPrivateRelayUnlessExplicitlyAllowed() {
        properties.setAllowPrivateIp(false);

        assertThatThrownBy(() -> client().get(url("/identity"), Map.of()))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void rejectsCrossOriginRedirectToProtectAuthorizationHeader() {
        properties.setAllowedPorts(List.of(String.valueOf(httpServer.getAddress().getPort()), "443"));

        assertThatThrownBy(() -> client().get(
                url("/external-redirect"), Map.of("Authorization", "relay-token")))
                .isInstanceOf(java.io.IOException.class)
                .hasMessageContaining("Cross-origin redirect");
    }

    private SsrfProtectedJsonClient client() {
        SsrfAddressPolicy addressPolicy = new SsrfAddressPolicy(properties);
        SsrfProtectedDnsResolver dnsResolver = new SsrfProtectedDnsResolver(
                properties, addressPolicy, new DefaultHostAddressResolver());
        return new SsrfProtectedJsonClient(new SsrfUrlPolicy(properties, addressPolicy), dnsResolver);
    }

    private String url(String path) {
        return "http://127.0.0.1:" + httpServer.getAddress().getPort() + path;
    }
}
