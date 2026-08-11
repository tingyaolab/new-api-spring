package com.tingyao.ai.newapi.domain.notification.mail;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.tingyao.ai.newapi.domain.notification.model.SmtpSettings;
import com.tingyao.ai.newapi.domain.option.OptionService;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class SmtpSettingsResolverTest {

    private final OptionService optionService = mock(OptionService.class);
    private final SmtpSettingsResolver resolver = new SmtpSettingsResolver(optionService);

    @Test
    void resolvesRuntimeOptionsAndFallsBackFromAddressToAccount() {
        Map<String, String> options = Map.of(
                "SMTPServer", "smtp.example.com",
                "SMTPPort", "465",
                "SMTPAccount", "sender@example.com",
                "SMTPToken", "secret",
                "SMTPSSLEnabled", "true",
                "SMTPStartTLSEnabled", "false",
                "SMTPInsecureSkipVerify", "true",
                "SMTPForceAuthLogin", "true",
                "SystemName", "New API Test"
        );
        when(optionService.getValue(anyString())).thenAnswer(invocation ->
                Optional.ofNullable(options.get(invocation.getArgument(0))));

        SmtpSettings settings = resolver.resolve();

        assertThat(settings.getServer()).isEqualTo("smtp.example.com");
        assertThat(settings.getPort()).isEqualTo(465);
        assertThat(settings.getFrom()).isEqualTo("sender@example.com");
        assertThat(settings.hasAuthentication()).isTrue();
        assertThat(settings.isSslEnabled()).isTrue();
        assertThat(settings.isInsecureSkipVerify()).isTrue();
    }

    @Test
    void rejectsInvalidPortBeforeSendingEmail() {
        when(optionService.getValue(anyString())).thenAnswer(invocation -> {
            String key = invocation.getArgument(0);
            if ("SMTPServer".equals(key)) {
                return Optional.of("smtp.example.com");
            }
            if ("SMTPPort".equals(key)) {
                return Optional.of("not-a-port");
            }
            if ("SMTPFrom".equals(key)) {
                return Optional.of("sender@example.com");
            }
            return Optional.empty();
        });

        assertThatThrownBy(resolver::resolve)
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("SMTP port is invalid");
    }
}
