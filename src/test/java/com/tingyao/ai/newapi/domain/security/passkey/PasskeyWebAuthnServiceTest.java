package com.tingyao.ai.newapi.domain.security.passkey;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.domain.security.passkey.model.PasskeyCeremonySession;
import com.tingyao.ai.newapi.domain.security.passkey.model.PasskeyCeremonyType;
import com.tingyao.ai.newapi.domain.security.passkey.model.PasskeySettings;
import com.tingyao.ai.newapi.infrastructure.persistence.user.entity.UserEntity;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpSession;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

class PasskeyWebAuthnServiceTest {

    @Test
    void shouldBuildGoCompatibleRegistrationOptionsAndSession() {
        ObjectMapper objectMapper = new ObjectMapper();
        PasskeyCeremonySessionService sessionService = new PasskeyCeremonySessionService(objectMapper);
        PasskeyWebAuthnService service = new PasskeyWebAuthnService(
                new PasskeyWebAuthnSupport(),
                mock(PasskeyCredentialConverter.class),
                sessionService,
                objectMapper
        );
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setSession(new MockHttpSession());
        UserEntity user = new UserEntity();
        user.setId(7);
        user.setUsername("alice");
        user.setDisplayName("Alice");

        JsonNode options = service.beginRegistration(
                request,
                new PasskeySettings("New API", "example.com", List.of("https://example.com"), "preferred", ""),
                user,
                null
        );

        assertThat(options.at("/publicKey/rp/id").asText()).isEqualTo("example.com");
        assertThat(options.at("/publicKey/rp/name").asText()).isEqualTo("New API");
        assertThat(options.at("/publicKey/timeout").asLong()).isEqualTo(120_000L);
        assertThat(options.at("/publicKey/authenticatorSelection/residentKey").asText()).isEqualTo("required");
        assertThat(options.at("/publicKey/challenge").asText()).isNotBlank();

        PasskeyCeremonySession ceremonySession = sessionService.pop(request, PasskeyCeremonyType.REGISTRATION);
        assertThat(ceremonySession.getUserId()).isEqualTo(7);
        assertThat(ceremonySession.getAllowedCredentialIds()).isEmpty();
    }

    @Test
    void shouldUseGoCompatibleUserNameFallbackForBlankUserName() {
        ObjectMapper objectMapper = new ObjectMapper();
        PasskeyWebAuthnService service = new PasskeyWebAuthnService(
                new PasskeyWebAuthnSupport(),
                mock(PasskeyCredentialConverter.class),
                new PasskeyCeremonySessionService(objectMapper),
                objectMapper
        );
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setSession(new MockHttpSession());
        UserEntity user = new UserEntity();
        user.setId(7);
        user.setUsername(" ");

        JsonNode options = service.beginRegistration(
                request,
                new PasskeySettings("New API", "example.com", List.of("https://example.com"), "preferred", ""),
                user,
                null
        );

        assertThat(options.at("/publicKey/user/name").asText()).isEqualTo("user-7");
        assertThat(options.at("/publicKey/user/displayName").asText()).isEqualTo("user-7");
    }
}
