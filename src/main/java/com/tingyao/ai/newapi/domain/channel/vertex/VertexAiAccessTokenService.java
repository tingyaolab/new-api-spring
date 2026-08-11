package com.tingyao.ai.newapi.domain.channel.vertex;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import java.nio.charset.StandardCharsets;
import java.security.interfaces.RSAPrivateKey;
import java.security.KeyFactory;
import java.security.MessageDigest;
import java.security.PrivateKey;
import java.security.Signature;
import java.security.spec.PKCS8EncodedKeySpec;
import java.time.Clock;
import java.time.Duration;
import java.util.Base64;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.reactive.function.BodyInserters;
import org.springframework.web.reactive.function.client.WebClient;
@Service
public class VertexAiAccessTokenService {

    private static final String TOKEN_ENDPOINT = "https://www.googleapis.com/oauth2/v4/token";
    private static final String GRANT_TYPE = "urn:ietf:params:oauth:grant-type:jwt-bearer";
    private static final String CLOUD_PLATFORM_SCOPE = "https://www.googleapis.com/auth/cloud-platform";
    private static final String TOKEN_AUDIENCE = "https://www.googleapis.com/oauth2/v4/token";
    private static final Duration CACHE_TTL = Duration.ofMinutes(30);
    private static final Duration JWT_TTL = Duration.ofMinutes(35);

    private final ObjectMapper objectMapper;
    private final WebClient webClient;
    private final Clock clock;
    private final String tokenEndpoint;
    private final Cache<String, VertexAiServiceAccountToken> accessTokenCache;

    @Autowired
    public VertexAiAccessTokenService(ObjectMapper objectMapper, WebClient.Builder webClientBuilder) {
        this(objectMapper, webClientBuilder.build(), Clock.systemUTC(), TOKEN_ENDPOINT);
    }

    VertexAiAccessTokenService(ObjectMapper objectMapper, WebClient webClient, Clock clock, String tokenEndpoint) {
        this.objectMapper = objectMapper;
        this.webClient = webClient;
        this.clock = clock;
        this.tokenEndpoint = tokenEndpoint;
        this.accessTokenCache = Caffeine.newBuilder()
                .expireAfterWrite(CACHE_TTL)
                .build();
    }

    public VertexAiServiceAccountToken getAccessToken(Integer channelId, String credentialsJson) {
        VertexAiCredentials credentials = parseCredentials(credentialsJson);
        String cacheKey = buildCacheKey(channelId, credentialsJson);
        VertexAiServiceAccountToken cachedToken = accessTokenCache.getIfPresent(cacheKey);
        if (cachedToken != null) {
            return cachedToken;
        }

        String signedJwt = createSignedJwt(credentials);
        String accessToken = exchangeJwtForAccessToken(signedJwt);
        VertexAiServiceAccountToken token = new VertexAiServiceAccountToken(credentials, accessToken);
        accessTokenCache.put(cacheKey, token);
        return token;
    }

    VertexAiCredentials parseCredentials(String credentialsJson) {
        if (credentialsJson == null || credentialsJson.isBlank()) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Vertex AI service account JSON is required");
        }
        try {
            VertexAiCredentials credentials = objectMapper.readValue(credentialsJson, VertexAiCredentials.class);
            validateCredentials(credentials);
            return credentials;
        } catch (BusinessException exception) {
            throw exception;
        } catch (Exception exception) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Vertex AI service account JSON is invalid");
        }
    }

    String createSignedJwt(VertexAiCredentials credentials) {
        try {
            long nowSeconds = clock.instant().getEpochSecond();
            String headerJson = "{\"alg\":\"RS256\",\"typ\":\"JWT\"}";
            String payloadJson = "{"
                    + "\"iss\":\"" + escapeJson(credentials.getClientEmail()) + "\","
                    + "\"scope\":\"" + CLOUD_PLATFORM_SCOPE + "\","
                    + "\"aud\":\"" + TOKEN_AUDIENCE + "\","
                    + "\"exp\":" + (nowSeconds + JWT_TTL.toSeconds()) + ","
                    + "\"iat\":" + nowSeconds
                    + "}";
            String signingInput = base64UrlEncode(headerJson.getBytes(StandardCharsets.UTF_8))
                    + "." + base64UrlEncode(payloadJson.getBytes(StandardCharsets.UTF_8));

            Signature signature = Signature.getInstance("SHA256withRSA");
            signature.initSign(parsePrivateKey(credentials.getPrivateKey()));
            signature.update(signingInput.getBytes(StandardCharsets.UTF_8));
            return signingInput + "." + base64UrlEncode(signature.sign());
        } catch (BusinessException exception) {
            throw exception;
        } catch (Exception exception) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Vertex AI service account private key is invalid");
        }
    }

    private String exchangeJwtForAccessToken(String signedJwt) {
        MultiValueMap<String, String> formData = new LinkedMultiValueMap<>();
        formData.add("grant_type", GRANT_TYPE);
        formData.add("assertion", signedJwt);
        try {
            JsonNode response = webClient.post()
                    .uri(tokenEndpoint)
                    .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                    .body(BodyInserters.fromFormData(formData))
                    .retrieve()
                    .bodyToMono(JsonNode.class)
                    .block();
            JsonNode accessTokenNode = response == null ? null : response.get("access_token");
            if (accessTokenNode == null || accessTokenNode.asText().isBlank()) {
                throw new BusinessException(ErrorCode.BAD_GATEWAY, "Vertex AI access token response is invalid");
            }
            return accessTokenNode.asText();
        } catch (BusinessException exception) {
            throw exception;
        } catch (Exception exception) {
            throw new BusinessException(ErrorCode.BAD_GATEWAY, "Vertex AI access token request failed");
        }
    }

    private void validateCredentials(VertexAiCredentials credentials) {
        if (credentials == null
                || isBlank(credentials.getProjectId())
                || isBlank(credentials.getClientEmail())
                || isBlank(credentials.getPrivateKey())) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Vertex AI service account JSON is missing required fields");
        }
    }

    private PrivateKey parsePrivateKey(String privateKeyPem) throws Exception {
        String normalizedKey = privateKeyPem
                .replace("-----BEGIN PRIVATE KEY-----", "")
                .replace("-----END PRIVATE KEY-----", "")
                .replace("\r", "")
                .replace("\n", "")
                .replace("\\n", "")
                .trim();
        byte[] keyBytes = Base64.getDecoder().decode(normalizedKey);
        PrivateKey privateKey = KeyFactory.getInstance("RSA")
                .generatePrivate(new PKCS8EncodedKeySpec(keyBytes));
        if (!(privateKey instanceof RSAPrivateKey)) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Vertex AI service account private key must be RSA");
        }
        return privateKey;
    }

    private String buildCacheKey(Integer channelId, String credentialsJson) {
        return "access-token-" + channelId + "-" + sha256(credentialsJson);
    }

    private String sha256(String value) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(digest);
        } catch (Exception exception) {
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "Vertex AI credential cache key failed");
        }
    }

    private String base64UrlEncode(byte[] bytes) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private String escapeJson(String value) {
        return value.replace("\\", "\\\\").replace("\"", "\\\"");
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
