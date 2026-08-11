package com.tingyao.ai.newapi.domain.auth.oauth.provider;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.bootstrap.config.LinuxDoOAuthProperties;
import com.tingyao.ai.newapi.domain.option.OptionService;
import com.tingyao.ai.newapi.support.i18n.constant.I18nMessageKeys;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.Base64;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class LinuxDoOAuthProviderTest {

    @Test
    void exchangesCodeWithBasicAuthAndUsesNumericIdentity() throws Exception {
        OptionService options = options("2");
        HttpClient client = mock(HttpClient.class);
        doReturn(response("{\"access_token\":\"linuxdo-token\"}"), response("""
                {"id":88,"username":"member","name":"Member","active":true,
                 "trust_level":2,"silenced":false}
                """))
                .when(client).send(any(HttpRequest.class), any());
        LinuxDoOAuthProvider provider = provider(options, client);
        URI redirectUri = URI.create("https://app.example.com/oauth/linuxdo");

        var user = provider.authorize("authorization-code", redirectUri);

        assertThat(user.providerUserId()).isEqualTo("88");
        assertThat(user.username()).isEqualTo("member");
        assertThat(user.extra()).containsEntry("trust_level", 2);
        ArgumentCaptor<HttpRequest> captor = ArgumentCaptor.forClass(HttpRequest.class);
        verify(client, times(2)).send(captor.capture(), any());
        HttpRequest tokenRequest = captor.getAllValues().get(0);
        String expectedBasic = Base64.getEncoder().encodeToString("client-id:client-secret".getBytes());
        assertThat(tokenRequest.headers().firstValue("Authorization")).contains("Basic " + expectedBasic);
        assertThat(tokenRequest.bodyPublisher()).isPresent();
    }

    @Test
    void rejectsUserBelowConfiguredTrustLevel() throws Exception {
        HttpClient client = mock(HttpClient.class);
        doReturn(response("{\"access_token\":\"linuxdo-token\"}"),
                response("{\"id\":88,\"username\":\"member\",\"trust_level\":1}"))
                .when(client).send(any(HttpRequest.class), any());
        LinuxDoOAuthProvider provider = provider(options("2"), client);

        assertThatThrownBy(() -> provider.authorize(
                "authorization-code", URI.create("https://app.example.com/oauth/linuxdo")))
                .isInstanceOf(OAuthProviderException.class)
                .extracting(exception -> ((OAuthProviderException) exception).getMessageKey())
                .isEqualTo(I18nMessageKeys.OAUTH_TRUST_LEVEL_LOW);
    }

    private LinuxDoOAuthProvider provider(OptionService options, HttpClient client) {
        LinuxDoOAuthProperties properties = new LinuxDoOAuthProperties();
        properties.setTokenEndpoint("https://connect.example.com/oauth2/token");
        properties.setUserEndpoint("https://connect.example.com/api/user");
        return new LinuxDoOAuthProvider(options, properties, new ObjectMapper(), client);
    }

    private OptionService options(String minimumTrustLevel) {
        OptionService options = mock(OptionService.class);
        when(options.getValue("LinuxDOOAuthEnabled")).thenReturn(Optional.of("true"));
        when(options.getValue("LinuxDOClientId")).thenReturn(Optional.of("client-id"));
        when(options.getValue("LinuxDOClientSecret")).thenReturn(Optional.of("client-secret"));
        when(options.getValue("LinuxDOMinimumTrustLevel")).thenReturn(Optional.of(minimumTrustLevel));
        return options;
    }

    @SuppressWarnings("unchecked")
    private HttpResponse<String> response(String body) {
        HttpResponse<String> response = mock(HttpResponse.class);
        when(response.statusCode()).thenReturn(200);
        when(response.body()).thenReturn(body);
        return response;
    }
}
