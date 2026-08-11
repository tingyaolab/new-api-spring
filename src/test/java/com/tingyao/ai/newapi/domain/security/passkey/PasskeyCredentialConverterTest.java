package com.tingyao.ai.newapi.domain.security.passkey;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.infrastructure.persistence.security.entity.PasskeyCredentialEntity;
import com.webauthn4j.data.attestation.authenticator.EC2COSEKey;
import org.junit.jupiter.api.Test;

import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.interfaces.ECPublicKey;
import java.util.Base64;

import static org.assertj.core.api.Assertions.assertThat;

class PasskeyCredentialConverterTest {

    @Test
    void shouldRestorePersistedCosePublicKeyForAuthentication() throws Exception {
        PasskeyWebAuthnSupport webAuthnSupport = new PasskeyWebAuthnSupport();
        PasskeyCredentialConverter converter = new PasskeyCredentialConverter(webAuthnSupport, new ObjectMapper());
        KeyPairGenerator keyPairGenerator = KeyPairGenerator.getInstance("EC");
        keyPairGenerator.initialize(256);
        KeyPair keyPair = keyPairGenerator.generateKeyPair();
        EC2COSEKey coseKey = EC2COSEKey.create((ECPublicKey) keyPair.getPublic());
        PasskeyCredentialEntity credential = new PasskeyCredentialEntity();
        credential.setCredentialId(Base64.getEncoder().encodeToString(new byte[]{1, 2, 3}));
        credential.setPublicKey(Base64.getEncoder().encodeToString(
                webAuthnSupport.getObjectConverter().getCborConverter().writeValueAsBytes(coseKey)));
        credential.setAaguid(Base64.getEncoder().encodeToString(new byte[16]));
        credential.setSignCount(1L);
        credential.setUserVerified(true);
        credential.setBackupEligible(false);
        credential.setBackupState(false);
        credential.setTransports("[\"internal\"]");

        var authenticator = converter.toAuthenticator(credential);

        assertThat(authenticator.getAttestedCredentialData().getCredentialId()).containsExactly(1, 2, 3);
        assertThat(authenticator.getAttestedCredentialData().getCOSEKey().getPublicKey())
                .isEqualTo(keyPair.getPublic());
        assertThat(authenticator.getTransports()).hasSize(1);
    }
}
