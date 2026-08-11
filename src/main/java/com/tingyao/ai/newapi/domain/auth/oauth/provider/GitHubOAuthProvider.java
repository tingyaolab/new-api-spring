package com.tingyao.ai.newapi.domain.auth.oauth.provider;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.domain.auth.oauth.provider.model.OAuthUserInfo;
import com.tingyao.ai.newapi.domain.auth.oauth.provider.model.OAuthIdentityType;
import com.tingyao.ai.newapi.domain.option.OptionService;
import com.tingyao.ai.newapi.support.i18n.constant.I18nMessageKeys;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Map;

@Component
public class GitHubOAuthProvider implements OAuthProvider {

    static final URI TOKEN_ENDPOINT = URI.create("https://github.com/login/oauth/access_token");
    static final URI USER_ENDPOINT = URI.create("https://api.github.com/user");
    private static final Duration TIMEOUT = Duration.ofSeconds(20);

    private final OptionService optionService;
    private final ObjectMapper objectMapper;
    private final HttpClient httpClient;

    public GitHubOAuthProvider(OptionService optionService,
                               ObjectMapper objectMapper,
                               @Qualifier("upstreamHttpClient") HttpClient httpClient) {
        this.optionService = optionService;
        this.objectMapper = objectMapper;
        this.httpClient = httpClient;
    }

    @Override
    public String slug() {
        return "github";
    }

    @Override
    public String displayName() {
        return "GitHub";
    }

    @Override
    public String usernamePrefix() {
        return "github_";
    }

    @Override
    public OAuthIdentityType identityType() {
        return OAuthIdentityType.GITHUB;
    }

    @Override
    public boolean isEnabled() {
        return readBoolean("GitHubOAuthEnabled");
    }

    @Override
    public OAuthUserInfo authorize(String code, URI redirectUri) {
        if (code == null || code.isEmpty()) {
            throw error(I18nMessageKeys.OAUTH_INVALID_CODE);
        }
        String accessToken = exchangeToken(code);
        return fetchUser(accessToken);
    }

    private String exchangeToken(String code) {
        try {
            String body = objectMapper.writeValueAsString(Map.of(
                    "client_id", read("GitHubClientId"),
                    "client_secret", read("GitHubClientSecret"),
                    "code", code
            ));
            HttpRequest request = HttpRequest.newBuilder(TOKEN_ENDPOINT)
                    .timeout(TIMEOUT)
                    .header("Content-Type", "application/json")
                    .header("Accept", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(body))
                    .build();
            JsonNode response = readJson(httpClient.send(request, HttpResponse.BodyHandlers.ofString()));
            String token = response.path("access_token").asText("");
            if (token.isEmpty()) {
                throw error(I18nMessageKeys.OAUTH_TOKEN_FAILED);
            }
            return token;
        } catch (OAuthProviderException exception) {
            throw exception;
        } catch (Exception exception) {
            preserveInterrupt(exception);
            throw connectError(exception);
        }
    }

    private OAuthUserInfo fetchUser(String accessToken) {
        try {
            HttpRequest request = HttpRequest.newBuilder(USER_ENDPOINT)
                    .timeout(TIMEOUT)
                    .header("Authorization", "Bearer " + accessToken)
                    .GET()
                    .build();
            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 200) {
                throw error(I18nMessageKeys.OAUTH_GET_USER_ERROR);
            }
            JsonNode user = readJson(response);
            long id = user.path("id").asLong(0);
            String login = user.path("login").asText("");
            if (id == 0 || login.isEmpty()) {
                throw error(I18nMessageKeys.OAUTH_USER_INFO_EMPTY);
            }
            return new OAuthUserInfo(
                    Long.toString(id),
                    login,
                    user.path("name").asText(""),
                    user.path("email").asText(""),
                    Map.of("legacy_id", login)
            );
        } catch (OAuthProviderException exception) {
            throw exception;
        } catch (Exception exception) {
            preserveInterrupt(exception);
            throw connectError(exception);
        }
    }

    private JsonNode readJson(HttpResponse<String> response) throws Exception {
        return objectMapper.readTree(response.body());
    }

    private String read(String key) {
        return optionService.getValue(key).orElse("");
    }

    private boolean readBoolean(String key) {
        return optionService.getValue(key)
                .map(value -> "true".equalsIgnoreCase(value.trim()) || "1".equals(value.trim()))
                .orElse(false);
    }

    private OAuthProviderException error(String key) {
        return new OAuthProviderException(key, Map.of("Provider", displayName()));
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
