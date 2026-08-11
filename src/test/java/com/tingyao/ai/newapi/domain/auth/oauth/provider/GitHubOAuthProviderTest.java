package com.tingyao.ai.newapi.domain.auth.oauth.provider;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.domain.option.OptionService;
import com.tingyao.ai.newapi.support.i18n.constant.I18nMessageKeys;
import org.junit.jupiter.api.Test;

import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.URI;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class GitHubOAuthProviderTest {

    @Test
    void exchangesCodeAndUsesNumericGithubId() throws Exception {
        OptionService options = options();
        HttpClient client = mock(HttpClient.class);
        HttpResponse<String> tokenResponse = response(200,
                "{\"access_token\":\"gh-token\",\"token_type\":\"bearer\"}");
        HttpResponse<String> userResponse = response(200,
                "{\"id\":42,\"login\":\"octocat\",\"name\":\"The Octocat\",\"email\":\"cat@example.com\"}");
        doReturn(tokenResponse, userResponse).when(client).send(any(HttpRequest.class), any());
        GitHubOAuthProvider provider = new GitHubOAuthProvider(options, new ObjectMapper(), client);

        var user = provider.authorize("authorization-code", URI.create("https://app.example.com/oauth/github"));

        assertThat(user.providerUserId()).isEqualTo("42");
        assertThat(user.username()).isEqualTo("octocat");
        assertThat(user.legacyId()).isEqualTo("octocat");
        verify(client, org.mockito.Mockito.times(2)).send(any(HttpRequest.class), any());
    }

    @Test
    void emptyCodeDoesNotCallGithub() {
        HttpClient client = mock(HttpClient.class);
        GitHubOAuthProvider provider = new GitHubOAuthProvider(options(), new ObjectMapper(), client);

        assertThatThrownBy(() -> provider.authorize("", URI.create("https://app.example.com/oauth/github")))
                .isInstanceOf(OAuthProviderException.class)
                .extracting(exception -> ((OAuthProviderException) exception).getMessageKey())
                .isEqualTo(I18nMessageKeys.OAUTH_INVALID_CODE);
    }

    @Test
    void emptyAccessTokenUsesGoTokenFailureMessage() throws Exception {
        HttpClient client = mock(HttpClient.class);
        doReturn(response(200, "{\"error\":\"bad_verification_code\"}"))
                .when(client).send(any(HttpRequest.class), any());
        GitHubOAuthProvider provider = new GitHubOAuthProvider(options(), new ObjectMapper(), client);

        assertThatThrownBy(() -> provider.authorize("bad-code", URI.create("https://app.example.com/oauth/github")))
                .isInstanceOf(OAuthProviderException.class)
                .extracting(exception -> ((OAuthProviderException) exception).getMessageKey())
                .isEqualTo(I18nMessageKeys.OAUTH_TOKEN_FAILED);
    }

    private OptionService options() {
        OptionService options = mock(OptionService.class);
        when(options.getValue("GitHubOAuthEnabled")).thenReturn(Optional.of("true"));
        when(options.getValue("GitHubClientId")).thenReturn(Optional.of("client-id"));
        when(options.getValue("GitHubClientSecret")).thenReturn(Optional.of("client-secret"));
        return options;
    }

    @SuppressWarnings("unchecked")
    private HttpResponse<String> response(int status, String body) {
        HttpResponse<String> response = mock(HttpResponse.class);
        when(response.statusCode()).thenReturn(status);
        when(response.body()).thenReturn(body);
        return response;
    }
}
