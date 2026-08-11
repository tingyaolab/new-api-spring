package com.tingyao.ai.newapi.domain.security.passkey;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.infrastructure.persistence.security.entity.PasskeyCredentialEntity;
import com.webauthn4j.credential.CredentialRecordImpl;
import com.webauthn4j.data.AuthenticationData;
import com.webauthn4j.data.AuthenticatorTransport;
import com.webauthn4j.data.RegistrationData;
import com.webauthn4j.data.attestation.AttestationObject;
import com.webauthn4j.data.attestation.authenticator.AAGUID;
import com.webauthn4j.data.attestation.authenticator.AttestedCredentialData;
import com.webauthn4j.data.attestation.authenticator.AuthenticatorData;
import com.webauthn4j.data.attestation.authenticator.COSEKey;
import org.springframework.stereotype.Component;

import java.util.Base64;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** 在 WebAuthn4J credential 与 Go 对应的 passkey_credentials 表之间转换。 */
@Component
public class PasskeyCredentialConverter {

    private final PasskeyWebAuthnSupport webAuthnSupport;
    private final ObjectMapper objectMapper;

    public PasskeyCredentialConverter(PasskeyWebAuthnSupport webAuthnSupport,
                                      ObjectMapper objectMapper) {
        this.webAuthnSupport = webAuthnSupport;
        this.objectMapper = objectMapper;
    }

    public PasskeyCredentialEntity fromRegistration(Integer userId,
                                                     RegistrationData registrationData,
                                                     String attachment) {
        AttestationObject attestationObject = registrationData.getAttestationObject();
        AuthenticatorData<?> authenticatorData = attestationObject.getAuthenticatorData();
        AttestedCredentialData credentialData = authenticatorData.getAttestedCredentialData();
        if (credentialData == null) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "无法创建 Passkey 凭证");
        }

        PasskeyCredentialEntity credential = new PasskeyCredentialEntity();
        credential.setUserId(userId);
        credential.setCredentialId(encodeBase64(credentialData.getCredentialId()));
        credential.setPublicKey(encodeBase64(webAuthnSupport.getObjectConverter().getCborConverter()
                .writeValueAsBytes(credentialData.getCOSEKey())));
        credential.setAttestationType(attestationObject.getFormat());
        credential.setAaguid(encodeBase64(credentialData.getAaguid().getBytes()));
        credential.setSignCount(authenticatorData.getSignCount());
        credential.setCloneWarning(false);
        credential.setUserPresent(authenticatorData.isFlagUP());
        credential.setUserVerified(authenticatorData.isFlagUV());
        credential.setBackupEligible(authenticatorData.isFlagBE());
        credential.setBackupState(authenticatorData.isFlagBS());
        credential.setTransports(serializeTransports(registrationData.getTransports()));
        credential.setAttachment(normalizeAttachment(attachment));
        return credential;
    }

    public CredentialRecordImpl toAuthenticator(PasskeyCredentialEntity credential) {
        try {
            byte[] credentialId = decodeBase64(credential.getCredentialId());
            byte[] publicKey = decodeBase64(credential.getPublicKey());
            byte[] aaguid = decodeBase64(credential.getAaguid());
            COSEKey coseKey = webAuthnSupport.getObjectConverter().getCborConverter()
                    .readValue(publicKey, COSEKey.class);
            AttestedCredentialData credentialData = new AttestedCredentialData(
                    new AAGUID(aaguid), credentialId, coseKey);
            return new CredentialRecordImpl(
                    null,
                    Boolean.TRUE.equals(credential.getUserVerified()),
                    Boolean.TRUE.equals(credential.getBackupEligible()),
                    Boolean.TRUE.equals(credential.getBackupState()),
                    credential.getSignCount() == null ? 0L : credential.getSignCount(),
                    credentialData,
                    null,
                    null,
                    null,
                    deserializeTransports(credential.getTransports())
            );
        } catch (RuntimeException exception) {
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "Passkey 凭证数据无效");
        }
    }

    public void applyAuthenticationResult(PasskeyCredentialEntity credential,
                                          AuthenticationData authenticationData) {
        AuthenticatorData<?> authenticatorData = authenticationData.getAuthenticatorData();
        credential.setSignCount(authenticatorData.getSignCount());
        credential.setUserPresent(authenticatorData.isFlagUP());
        credential.setUserVerified(authenticatorData.isFlagUV());
        credential.setBackupEligible(authenticatorData.isFlagBE());
        credential.setBackupState(authenticatorData.isFlagBS());
    }

    public String encodeBase64(byte[] value) {
        return Base64.getEncoder().encodeToString(value);
    }

    public byte[] decodeBase64(String value) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("Passkey base64 value is required");
        }
        return Base64.getDecoder().decode(value);
    }

    private String serializeTransports(Set<AuthenticatorTransport> transports) {
        if (transports == null || transports.isEmpty()) {
            return "";
        }
        List<String> values = transports.stream().map(AuthenticatorTransport::getValue).toList();
        try {
            return objectMapper.writeValueAsString(values);
        } catch (JsonProcessingException exception) {
            return "";
        }
    }

    private Set<AuthenticatorTransport> deserializeTransports(String serializedTransports) {
        if (serializedTransports == null || serializedTransports.isBlank()) {
            return Set.of();
        }
        try {
            List<String> values = objectMapper.readValue(serializedTransports,
                    objectMapper.getTypeFactory().constructCollectionType(List.class, String.class));
            Set<AuthenticatorTransport> transports = new LinkedHashSet<>();
            for (String value : values) {
                transports.add(AuthenticatorTransport.create(value));
            }
            return transports;
        } catch (Exception exception) {
            return Set.of();
        }
    }

    private String normalizeAttachment(String attachment) {
        return attachment == null || attachment.isBlank() ? "" : attachment.trim();
    }
}
