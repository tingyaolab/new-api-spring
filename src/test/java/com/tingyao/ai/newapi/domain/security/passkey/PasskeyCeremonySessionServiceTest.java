package com.tingyao.ai.newapi.domain.security.passkey;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.domain.security.passkey.model.PasskeyCeremonySession;
import com.tingyao.ai.newapi.domain.security.passkey.model.PasskeyCeremonyType;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpSession;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PasskeyCeremonySessionServiceTest {

    @Test
    void shouldStoreAndConsumeCeremonySessionOnce() {
        PasskeyCeremonySessionService service = new PasskeyCeremonySessionService(new ObjectMapper());
        MockHttpServletRequest request = request();
        PasskeyCeremonySession ceremonySession = session(System.currentTimeMillis() + 60_000L);

        service.save(request, PasskeyCeremonyType.REGISTRATION, ceremonySession);
        PasskeyCeremonySession restoredSession = service.pop(request, PasskeyCeremonyType.REGISTRATION);

        assertThat(restoredSession.getChallenge()).isEqualTo("challenge");
        assertThat(restoredSession.getUserId()).isEqualTo(7);
        assertThatThrownBy(() -> service.pop(request, PasskeyCeremonyType.REGISTRATION))
                .isInstanceOf(BusinessException.class)
                .hasMessage("Passkey 会话不存在或已过期");
    }

    @Test
    void shouldRejectExpiredCeremonySession() {
        PasskeyCeremonySessionService service = new PasskeyCeremonySessionService(new ObjectMapper());
        MockHttpServletRequest request = request();

        service.save(request, PasskeyCeremonyType.LOGIN, session(System.currentTimeMillis() - 1L));

        assertThatThrownBy(() -> service.pop(request, PasskeyCeremonyType.LOGIN))
                .isInstanceOf(BusinessException.class)
                .hasMessage("Passkey 会话不存在或已过期");
    }

    private MockHttpServletRequest request() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setSession(new MockHttpSession());
        return request;
    }

    private PasskeyCeremonySession session(long expiresAtMillis) {
        PasskeyCeremonySession ceremonySession = new PasskeyCeremonySession();
        ceremonySession.setChallenge("challenge");
        ceremonySession.setRelyingPartyId("example.com");
        ceremonySession.setUserId(7);
        ceremonySession.setExpiresAtMillis(expiresAtMillis);
        return ceremonySession;
    }
}
