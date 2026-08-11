package com.tingyao.ai.newapi.domain.security.passkey;

import com.webauthn4j.WebAuthnManager;
import com.webauthn4j.converter.util.ObjectConverter;
import org.springframework.stereotype.Component;

/** 集中持有 WebAuthn4J 的无状态转换器和验签管理器。 */
@Component
public class PasskeyWebAuthnSupport {

    private final ObjectConverter objectConverter = new ObjectConverter();
    private final WebAuthnManager webAuthnManager = WebAuthnManager.createNonStrictWebAuthnManager(objectConverter);

    public ObjectConverter getObjectConverter() {
        return objectConverter;
    }

    public WebAuthnManager getWebAuthnManager() {
        return webAuthnManager;
    }
}
