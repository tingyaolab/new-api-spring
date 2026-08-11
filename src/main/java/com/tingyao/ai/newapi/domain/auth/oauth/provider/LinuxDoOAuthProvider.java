package com.tingyao.ai.newapi.domain.auth.oauth.provider;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.bootstrap.config.LinuxDoOAuthProperties;
import com.tingyao.ai.newapi.domain.auth.oauth.provider.model.OAuthIdentityType;
import com.tingyao.ai.newapi.domain.auth.oauth.provider.model.OAuthUserInfo;
import com.tingyao.ai.newapi.domain.option.OptionService;
import com.tingyao.ai.newapi.support.i18n.constant.I18nMessageKeys;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import java.util.Map;

@Component
public class LinuxDoOAuthProvider implements OAuthProvider {

    private static final Logger log = LoggerFactory.getLogger(LinuxDoOAuthProvider.class);

    private final OptionService optionService;
    private final LinuxDoOAuthProperties properties;
    private final ObjectMapper objectMapper;
    private final HttpClient httpClient;

    public LinuxDoOAuthProvider(OptionService optionService,
                                LinuxDoOAuthProperties properties,
                                ObjectMapper objectMapper,
                                @Qualifier("upstreamHttpClient") HttpClient httpClient) {
        this.optionService = optionService;
        this.properties = properties;
        this.objectMapper = objectMapper;
        this.httpClient = httpClient;
    }

    @Override
    public String slug() {
        return "linuxdo";
    }

    @Override
    public String displayName() {
        return "Linux DO";
    }

    @Override
    public String usernamePrefix() {
        return "linuxdo_";
    }

    @Override
    public OAuthIdentityType identityType() {
        return OAuthIdentityType.LINUX_DO;
    }

    @Override
    public boolean isEnabled() {
        return readBoolean("LinuxDOOAuthEnabled");
    }

    @Override
    public OAuthUserInfo authorize(String code, URI redirectUri) {
        if (code == null || code.isEmpty() || redirectUri == null) {
            throw error(I18nMessageKeys.OAUTH_INVALID_CODE);
        }
        String accessToken = exchangeToken(code, redirectUri);
        return fetchUser(accessToken);
    }

    private String exchangeToken(String code, URI redirectUri) {
        try {
            String credentials = read("LinuxDOClientId") + ":" + read("LinuxDOClientSecret");
            String basicAuth = Base64.getEncoder().encodeToString(credentials.getBytes(StandardCharsets.UTF_8));
            String requestBody = formValue("grant_type", "authorization_code")
                    + "&" + formValue("code", code)
                    + "&" + formValue("redirect_uri", redirectUri.toString());
            HttpRequest request = HttpRequest.newBuilder(URI.create(properties.getTokenEndpoint()))
                    .timeout(timeout())
                    .header("Authorization", "Basic " + basicAuth)
                    .header("Content-Type", "application/x-www-form-urlencoded")
                    .header("Accept", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(requestBody))
                    .build();
            log.debug("LinuxDO OAuth token exchange started, endpoint={}", request.uri());
            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            JsonNode tokenResponse = objectMapper.readTree(response.body());
            String accessToken = tokenResponse.path("access_token").asText("");
            if (accessToken.isEmpty()) {
                throw error(I18nMessageKeys.OAUTH_TOKEN_FAILED);
            }
            return accessToken;
        } catch (OAuthProviderException exception) {
            throw exception;
        } catch (Exception exception) {
            preserveInterrupt(exception);
            log.warn("LinuxDO OAuth token exchange failed, reason={}", exception.getClass().getSimpleName());
            throw connectError(exception);
        }
    }

    private OAuthUserInfo fetchUser(String accessToken) {
        try {
            HttpRequest request = HttpRequest.newBuilder(URI.create(properties.getUserEndpoint()))
                    .timeout(timeout())
                    .header("Authorization", "Bearer " + accessToken)
                    .header("Accept", "application/json")
                    .GET()
                    .build();
            log.debug("LinuxDO OAuth user request started, endpoint={}", request.uri());
            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            JsonNode user = objectMapper.readTree(response.body());
            long userId = user.path("id").asLong(0L);
            if (userId <= 0L) {
                throw error(I18nMessageKeys.OAUTH_USER_INFO_EMPTY);
            }
            int trustLevel = user.path("trust_level").asInt(0);
            if (trustLevel < readInt("LinuxDOMinimumTrustLevel")) {
                throw error(I18nMessageKeys.OAUTH_TRUST_LEVEL_LOW);
            }
            return new OAuthUserInfo(
                    Long.toString(userId),
                    user.path("username").asText(""),
                    user.path("name").asText(""),
                    "",
                    Map.of(
                            "trust_level", trustLevel,
                            "active", user.path("active").asBoolean(false),
                            "silenced", user.path("silenced").asBoolean(false)
                    )
            );
        } catch (OAuthProviderException exception) {
            throw exception;
        } catch (Exception exception) {
            preserveInterrupt(exception);
            log.warn("LinuxDO OAuth user request failed, reason={}", exception.getClass().getSimpleName());
            throw connectError(exception);
        }
    }

    private String formValue(String name, String value) {
        return URLEncoder.encode(name, StandardCharsets.UTF_8)
                + "=" + URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    private Duration timeout() {
        return Duration.ofSeconds(Math.max(1, properties.getTimeoutSeconds()));
    }

    private String read(String key) {
        return optionService.getValue(key).orElse("");
    }

    private boolean readBoolean(String key) {
        return optionService.getValue(key)
                .map(value -> "true".equalsIgnoreCase(value.trim()) || "1".equals(value.trim()))
                .orElse(false);
    }

    private int readInt(String key) {
        try {
            return Integer.parseInt(read(key).trim());
        } catch (NumberFormatException exception) {
            return 0;
        }
    }

    private OAuthProviderException error(String messageKey) {
        return new OAuthProviderException(messageKey, Map.of("Provider", displayName()));
    }

    private OAuthProviderException connectError(Exception cause) {
        return new OAuthProviderException(
                I18nMessageKeys.OAUTH_CONNECT_FAILED,
                Map.of("Provider", displayName()),
                cause
        );
    }

    private void preserveInterrupt(Exception exception) {
        if (exception instanceof InterruptedException) {
            Thread.currentThread().interrupt();
        }
    }
}
