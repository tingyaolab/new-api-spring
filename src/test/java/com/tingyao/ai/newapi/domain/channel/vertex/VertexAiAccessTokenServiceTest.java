package com.tingyao.ai.newapi.domain.channel.vertex;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.common.error.BusinessException;
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.security.interfaces.RSAPrivateKey;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.springframework.web.reactive.function.client.WebClient;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class VertexAiAccessTokenServiceTest {

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void getAccessTokenSignsJwtAndCachesToken() throws Exception {
        AtomicInteger requestCount = new AtomicInteger();
        HttpServer server = HttpServer.create(new InetSocketAddress(0), 0);
        server.createContext("/token", exchange -> {
            requestCount.incrementAndGet();
            byte[] requestBody = exchange.getRequestBody().readAllBytes();
            assertThat(new String(requestBody, StandardCharsets.UTF_8)).contains("grant_type=urn%3Aietf%3Aparams%3Aoauth%3Agrant-type%3Ajwt-bearer");
            byte[] responseBody = "{\"access_token\":\"vertex-access-token\"}".getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, responseBody.length);
            exchange.getResponseBody().write(responseBody);
            exchange.close();
        });
        server.start();
        try {
            VertexAiAccessTokenService service = new VertexAiAccessTokenService(
                    objectMapper,
                    WebClient.builder().build(),
                    Clock.fixed(Instant.parse("2026-07-15T00:00:00Z"), ZoneOffset.UTC),
                    "http://127.0.0.1:" + server.getAddress().getPort() + "/token"
            );
            String credentialsJson = credentialsJson(generatePrivateKeyPem());

            VertexAiServiceAccountToken firstToken = service.getAccessToken(41, credentialsJson);
            VertexAiServiceAccountToken secondToken = service.getAccessToken(41, credentialsJson);

            assertThat(firstToken.getAccessToken()).isEqualTo("vertex-access-token");
            assertThat(firstToken.getCredentials().getProjectId()).isEqualTo("vertex-project");
            assertThat(secondToken.getAccessToken()).isEqualTo("vertex-access-token");
            assertThat(requestCount).hasValue(1);
        } finally {
            server.stop(0);
        }
    }

    @Test
    void createSignedJwtUsesGoogleClaims() throws Exception {
        VertexAiAccessTokenService service = new VertexAiAccessTokenService(
                objectMapper,
                WebClient.builder().build(),
                Clock.fixed(Instant.parse("2026-07-15T00:00:00Z"), ZoneOffset.UTC),
                "http://127.0.0.1/token"
        );
        VertexAiCredentials credentials = service.parseCredentials(credentialsJson(generatePrivateKeyPem()));

        String signedJwt = service.createSignedJwt(credentials);
        String[] parts = signedJwt.split("\\.");

        assertThat(parts).hasSize(3);
        JsonNode header = objectMapper.readTree(Base64.getUrlDecoder().decode(parts[0]));
        JsonNode payload = objectMapper.readTree(Base64.getUrlDecoder().decode(parts[1]));
        assertThat(header.get("alg").asText()).isEqualTo("RS256");
        assertThat(payload.get("iss").asText()).isEqualTo("vertex@example.iam.gserviceaccount.com");
        assertThat(payload.get("scope").asText()).isEqualTo("https://www.googleapis.com/auth/cloud-platform");
        assertThat(payload.get("aud").asText()).isEqualTo("https://www.googleapis.com/oauth2/v4/token");
        assertThat(payload.get("exp").asLong() - payload.get("iat").asLong()).isEqualTo(2100L);
    }

    @Test
    void parseCredentialsRejectsMissingRequiredFields() {
        VertexAiAccessTokenService service = new VertexAiAccessTokenService(
                objectMapper,
                WebClient.builder().build(),
                Clock.systemUTC(),
                "http://127.0.0.1/token"
        );

        assertThatThrownBy(() -> service.parseCredentials("{}"))
                .isInstanceOf(BusinessException.class)
                .hasMessage("Vertex AI service account JSON is missing required fields");
    }

    private String credentialsJson(String privateKeyPem) throws Exception {
        JsonNode node = objectMapper.createObjectNode()
                .put("project_id", "vertex-project")
                .put("private_key_id", "private-key-id")
                .put("private_key", privateKeyPem)
                .put("client_email", "vertex@example.iam.gserviceaccount.com")
                .put("client_id", "client-id");
        return objectMapper.writeValueAsString(node);
    }

    private String generatePrivateKeyPem() throws Exception {
        KeyPairGenerator keyPairGenerator = KeyPairGenerator.getInstance("RSA");
        keyPairGenerator.initialize(2048);
        KeyPair keyPair = keyPairGenerator.generateKeyPair();
        RSAPrivateKey privateKey = (RSAPrivateKey) keyPair.getPrivate();
        String encodedKey = Base64.getMimeEncoder(64, "\n".getBytes(StandardCharsets.UTF_8))
                .encodeToString(privateKey.getEncoded());
        return "-----BEGIN PRIVATE KEY-----\n" + encodedKey + "\n-----END PRIVATE KEY-----\n";
    }
}
