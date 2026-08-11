package com.tingyao.ai.newapi.domain.auth.wechat.transport;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.domain.auth.oauth.provider.OAuthProviderException;
import com.tingyao.ai.newapi.domain.option.OptionService;
import com.tingyao.ai.newapi.infrastructure.security.ssrf.json.SsrfProtectedJsonClient;
import com.tingyao.ai.newapi.support.i18n.constant.I18nMessageKeys;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class WeChatIdentityClientTest {

    @Test
    void sendsRawAuthorizationHeaderAndReturnsIdentity() throws Exception {
        OptionService options = options();
        SsrfProtectedJsonClient jsonClient = mock(SsrfProtectedJsonClient.class);
        when(jsonClient.get("https://wechat.example.com/api/wechat/user?code=a+b",
                Map.of("Authorization", "relay-token")))
                .thenReturn("{\"success\":true,\"message\":\"\",\"data\":\"wx-100\"}");
        WeChatIdentityClient client = new WeChatIdentityClient(options, jsonClient, new ObjectMapper());

        String identity = client.exchangeCode("a b");

        assertThat(identity).isEqualTo("wx-100");
        verify(jsonClient).get("https://wechat.example.com/api/wechat/user?code=a+b",
                Map.of("Authorization", "relay-token"));
    }

    @Test
    void doesNotExposeRelayFailureMessage() throws Exception {
        SsrfProtectedJsonClient jsonClient = mock(SsrfProtectedJsonClient.class);
        when(jsonClient.get(org.mockito.ArgumentMatchers.anyString(), org.mockito.ArgumentMatchers.anyMap()))
                .thenReturn("{\"success\":false,\"message\":\"upstream private detail\",\"data\":\"\"}");
        WeChatIdentityClient client = new WeChatIdentityClient(options(), jsonClient, new ObjectMapper());

        assertThatThrownBy(() -> client.exchangeCode("code"))
                .isInstanceOf(OAuthProviderException.class)
                .extracting(exception -> ((OAuthProviderException) exception).getMessageKey())
                .isEqualTo(I18nMessageKeys.OAUTH_INVALID_CODE);
    }

    private OptionService options() {
        OptionService options = mock(OptionService.class);
        when(options.getValue("WeChatServerAddress")).thenReturn(Optional.of("https://wechat.example.com/"));
        when(options.getValue("WeChatServerToken")).thenReturn(Optional.of("relay-token"));
        return options;
    }
}
