package com.tingyao.ai.newapi.domain.security.passkey;

import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.domain.option.OptionService;
import com.tingyao.ai.newapi.domain.option.constant.PasskeyOptionKeys;
import com.tingyao.ai.newapi.domain.security.passkey.model.PasskeySettings;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class PasskeySettingsResolverTest {

    @Test
    void shouldPreferServerAddressWhenOriginsAreNotConfigured() {
        PasskeySettingsResolver resolver = resolverWith(Map.of(
                "ServerAddress", "https://passkey.example.com",
                PasskeyOptionKeys.ORIGINS, "",
                PasskeyOptionKeys.RP_ID, ""
        ));
        MockHttpServletRequest request = request("http", "request.example.com");

        PasskeySettings settings = resolver.resolve(request);

        assertThat(settings.getOrigins()).containsExactly("https://passkey.example.com");
        assertThat(settings.getRelyingPartyId()).isEqualTo("passkey.example.com");
    }

    @Test
    void shouldUseConfiguredCommaSeparatedOriginsAndRelyingPartyId() {
        PasskeySettingsResolver resolver = resolverWith(Map.of(
                PasskeyOptionKeys.ORIGINS, "https://one.example.com, https://two.example.com",
                PasskeyOptionKeys.RP_ID, "example.com",
                PasskeyOptionKeys.USER_VERIFICATION, "required"
        ));

        PasskeySettings settings = resolver.resolve(request("https", "request.example.com"));

        assertThat(settings.getOrigins()).containsExactly("https://one.example.com", "https://two.example.com");
        assertThat(settings.getRelyingPartyId()).isEqualTo("example.com");
        assertThat(settings.getUserVerification()).isEqualTo("required");
    }

    @Test
    void shouldRejectExternalHttpFallbackWhenInsecureOriginIsDisabled() {
        PasskeySettingsResolver resolver = resolverWith(Map.of());

        assertThatThrownBy(() -> resolver.resolve(request("http", "example.com")))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("Passkey 仅支持 HTTPS");
    }

    private PasskeySettingsResolver resolverWith(Map<String, String> values) {
        OptionService optionService = mock(OptionService.class);
        when(optionService.getValue(anyString())).thenAnswer(invocation ->
                Optional.ofNullable(values.get(invocation.getArgument(0))));
        return new PasskeySettingsResolver(optionService);
    }

    private MockHttpServletRequest request(String scheme, String host) {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/user/passkey/login/begin");
        request.setScheme(scheme);
        request.addHeader("Host", host);
        return request;
    }
}
