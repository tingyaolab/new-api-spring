package com.tingyao.ai.newapi.infrastructure.integration.uptime;

import com.fasterxml.jackson.databind.JsonNode;
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.reactive.function.client.WebClient;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class UptimeKumaHttpClientTest {

    private HttpServer httpServer;
    private UptimeKumaHttpClient client;
    private String baseUrl;

    @BeforeEach
    void setUp() throws Exception {
        httpServer = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        httpServer.start();
        baseUrl = "http://127.0.0.1:" + httpServer.getAddress().getPort();
        client = new UptimeKumaHttpClient(WebClient.builder());
    }

    @AfterEach
    void tearDown() {
        httpServer.stop(0);
    }

    @Test
    void permitsAdminConfiguredPrivateAddressLikeGo() throws Exception {
        httpServer.createContext("/status", exchange -> {
            byte[] body = "{\"ok\":true}".getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });

        JsonNode response = client.getJson(baseUrl + "/status").get(5, TimeUnit.SECONDS);

        assertThat(response.path("ok").asBoolean()).isTrue();
    }

    @Test
    void rejectsNonOkResponse() {
        httpServer.createContext("/failed", exchange -> {
            exchange.sendResponseHeaders(503, -1);
            exchange.close();
        });

        assertThatThrownBy(() -> client.getJson(baseUrl + "/failed").get(5, TimeUnit.SECONDS))
                .isInstanceOf(ExecutionException.class)
                .hasRootCauseMessage("Uptime Kuma endpoint returned HTTP 503");
    }
}
