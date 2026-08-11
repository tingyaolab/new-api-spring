package com.tingyao.ai.newapi.domain.security.passkey;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.domain.security.passkey.model.PasskeyCeremonySession;
import com.tingyao.ai.newapi.domain.security.passkey.model.PasskeyCeremonyType;
import com.tingyao.ai.newapi.domain.security.passkey.model.PasskeySettings;
import com.tingyao.ai.newapi.infrastructure.persistence.security.entity.PasskeyCredentialEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.user.entity.UserEntity;
import com.webauthn4j.data.AttestationConveyancePreference;
import com.webauthn4j.data.AuthenticationData;
import com.webauthn4j.data.AuthenticationParameters;
import com.webauthn4j.data.AuthenticatorAttachment;
import com.webauthn4j.data.AuthenticatorSelectionCriteria;
import com.webauthn4j.data.PublicKeyCredentialCreationOptions;
import com.webauthn4j.data.PublicKeyCredentialDescriptor;
import com.webauthn4j.data.PublicKeyCredentialParameters;
import com.webauthn4j.data.PublicKeyCredentialRequestOptions;
import com.webauthn4j.data.PublicKeyCredentialRpEntity;
import com.webauthn4j.data.PublicKeyCredentialType;
import com.webauthn4j.data.PublicKeyCredentialUserEntity;
import com.webauthn4j.data.RegistrationData;
import com.webauthn4j.data.RegistrationParameters;
import com.webauthn4j.data.ResidentKeyRequirement;
import com.webauthn4j.data.UserVerificationRequirement;
import com.webauthn4j.data.attestation.statement.COSEAlgorithmIdentifier;
import com.webauthn4j.data.client.Origin;
import com.webauthn4j.data.client.challenge.DefaultChallenge;
import com.webauthn4j.server.ServerProperty;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** 生成 Go 兼容的 WebAuthn options，并执行注册及断言签名验证。 */
@Service
public class PasskeyWebAuthnService {

    private static final long CEREMONY_TIMEOUT_MILLIS = 120_000L;

    private final PasskeyWebAuthnSupport webAuthnSupport;
    private final PasskeyCredentialConverter credentialConverter;
    private final PasskeyCeremonySessionService ceremonySessionService;
    private final ObjectMapper objectMapper;

    public PasskeyWebAuthnService(PasskeyWebAuthnSupport webAuthnSupport,
                                  PasskeyCredentialConverter credentialConverter,
                                  PasskeyCeremonySessionService ceremonySessionService,
                                  ObjectMapper objectMapper) {
        this.webAuthnSupport = webAuthnSupport;
        this.credentialConverter = credentialConverter;
        this.ceremonySessionService = ceremonySessionService;
        this.objectMapper = objectMapper;
    }

    public JsonNode beginRegistration(HttpServletRequest request,
                                      PasskeySettings settings,
                                      UserEntity user,
                                      PasskeyCredentialEntity existingCredential) {
        DefaultChallenge challenge = new DefaultChallenge();
        List<PublicKeyCredentialDescriptor> exclusions = existingCredential == null
                ? List.of() : List.of(toDescriptor(existingCredential));
        AuthenticatorSelectionCriteria selectionCriteria = new AuthenticatorSelectionCriteria(
                resolveAttachment(settings),
                true,
                ResidentKeyRequirement.REQUIRED,
                resolveUserVerification(settings)
        );
        PublicKeyCredentialCreationOptions options = new PublicKeyCredentialCreationOptions(
                new PublicKeyCredentialRpEntity(settings.getRelyingPartyId(), settings.getDisplayName()),
                new PublicKeyCredentialUserEntity(
                        String.valueOf(user.getId()).getBytes(StandardCharsets.UTF_8),
                        resolveUserName(user),
                        resolveDisplayName(user)
                ),
                challenge,
                supportedCredentialParameters(),
                CEREMONY_TIMEOUT_MILLIS,
                exclusions,
                selectionCriteria,
                AttestationConveyancePreference.NONE,
                null
        );
        saveSession(request, PasskeyCeremonyType.REGISTRATION, challenge, settings, user.getId(), List.of());
        return wrapPublicKey(options);
    }

    public PasskeyCredentialEntity finishRegistration(HttpServletRequest request,
                                                       PasskeySettings settings,
                                                       UserEntity user,
                                                       JsonNode payload) {
        PasskeyCeremonySession ceremonySession = ceremonySessionService.pop(request, PasskeyCeremonyType.REGISTRATION);
        requireSessionUser(ceremonySession, user.getId());
        try {
            RegistrationParameters parameters = new RegistrationParameters(
                    serverProperty(settings, ceremonySession),
                    supportedCredentialParameters(),
                    isUserVerificationRequired(ceremonySession),
                    true
            );
            RegistrationData registrationData = webAuthnSupport.getWebAuthnManager()
                    .verifyRegistrationResponseJSON(serializePayload(payload), parameters);
            return credentialConverter.fromRegistration(user.getId(), registrationData,
                    payload.path("authenticatorAttachment").asText(""));
        } catch (BusinessException exception) {
            throw exception;
        } catch (Exception exception) {
            throw verificationFailure(exception);
        }
    }

    public JsonNode beginDiscoverableLogin(HttpServletRequest request, PasskeySettings settings) {
        DefaultChallenge challenge = new DefaultChallenge();
        PublicKeyCredentialRequestOptions options = new PublicKeyCredentialRequestOptions(
                challenge,
                CEREMONY_TIMEOUT_MILLIS,
                settings.getRelyingPartyId(),
                List.of(),
                resolveUserVerification(settings),
                null
        );
        saveSession(request, PasskeyCeremonyType.LOGIN, challenge, settings, null, List.of());
        return wrapPublicKey(options);
    }

    public JsonNode beginVerification(HttpServletRequest request,
                                      PasskeySettings settings,
                                      UserEntity user,
                                      PasskeyCredentialEntity credential) {
        DefaultChallenge challenge = new DefaultChallenge();
        PublicKeyCredentialDescriptor descriptor = toDescriptor(credential);
        PublicKeyCredentialRequestOptions options = new PublicKeyCredentialRequestOptions(
                challenge,
                CEREMONY_TIMEOUT_MILLIS,
                settings.getRelyingPartyId(),
                List.of(descriptor),
                resolveUserVerification(settings),
                null
        );
        saveSession(request, PasskeyCeremonyType.VERIFICATION, challenge, settings, user.getId(),
                List.of(credential.getCredentialId()));
        return wrapPublicKey(options);
    }

    public AuthenticationData parseAuthentication(JsonNode payload) {
        try {
            return webAuthnSupport.getWebAuthnManager().parseAuthenticationResponseJSON(serializePayload(payload));
        } catch (Exception exception) {
            throw verificationFailure(exception);
        }
    }

    public AuthenticationData finishLogin(HttpServletRequest request,
                                          PasskeySettings settings,
                                          PasskeyCredentialEntity credential,
                                          AuthenticationData authenticationData) {
        return verifyLoginAssertion(settings, consumeLoginSession(request), credential, authenticationData);
    }

    /** 发现凭证登录要先消费 session，再解析断言，保持 Go FinishPasskeyLogin 的一次性语义。 */
    public PasskeyCeremonySession consumeLoginSession(HttpServletRequest request) {
        return ceremonySessionService.pop(request, PasskeyCeremonyType.LOGIN);
    }

    public AuthenticationData verifyLoginAssertion(PasskeySettings settings,
                                                    PasskeyCeremonySession ceremonySession,
                                                    PasskeyCredentialEntity credential,
                                                    AuthenticationData authenticationData) {
        return verifyAuthentication(settings, ceremonySession, credential, authenticationData);
    }

    public AuthenticationData finishVerification(HttpServletRequest request,
                                                 PasskeySettings settings,
                                                 UserEntity user,
                                                 PasskeyCredentialEntity credential,
                                                 JsonNode payload) {
        PasskeyCeremonySession ceremonySession = ceremonySessionService.pop(request, PasskeyCeremonyType.VERIFICATION);
        requireSessionUser(ceremonySession, user.getId());
        AuthenticationData authenticationData = parseAuthentication(payload);
        return verifyAuthentication(settings, ceremonySession, credential, authenticationData);
    }

    private AuthenticationData verifyAuthentication(PasskeySettings settings,
                                                     PasskeyCeremonySession ceremonySession,
                                                     PasskeyCredentialEntity credential,
                                                     AuthenticationData authenticationData) {
        try {
            AuthenticationParameters parameters = new AuthenticationParameters(
                    serverProperty(settings, ceremonySession),
                    credentialConverter.toAuthenticator(credential),
                    decodeCredentialIds(ceremonySession.getAllowedCredentialIds()),
                    isUserVerificationRequired(ceremonySession),
                    true
            );
            return webAuthnSupport.getWebAuthnManager().verify(authenticationData, parameters);
        } catch (BusinessException exception) {
            throw exception;
        } catch (Exception exception) {
            throw verificationFailure(exception);
        }
    }

    private void saveSession(HttpServletRequest request,
                             PasskeyCeremonyType ceremonyType,
                             DefaultChallenge challenge,
                             PasskeySettings settings,
                             Integer userId,
                             List<String> allowedCredentialIds) {
        PasskeyCeremonySession ceremonySession = new PasskeyCeremonySession();
        ceremonySession.setChallenge(Base64.getUrlEncoder().withoutPadding().encodeToString(challenge.getValue()));
        ceremonySession.setRelyingPartyId(settings.getRelyingPartyId());
        ceremonySession.setUserId(userId);
        ceremonySession.setAllowedCredentialIds(allowedCredentialIds);
        ceremonySession.setUserVerification(settings.getUserVerification());
        ceremonySession.setExpiresAtMillis(System.currentTimeMillis() + CEREMONY_TIMEOUT_MILLIS);
        ceremonySessionService.save(request, ceremonyType, ceremonySession);
    }

    private ServerProperty serverProperty(PasskeySettings settings, PasskeyCeremonySession ceremonySession) {
        Set<Origin> origins = new LinkedHashSet<>();
        for (String origin : settings.getOrigins()) {
            origins.add(new Origin(origin));
        }
        // 完成阶段按当前配置重建 WebAuthn，与 Go 每次调用 BuildWebAuthn 的行为一致。
        String relyingPartyId = settings.getRelyingPartyId();
        return new ServerProperty(origins, relyingPartyId,
                new DefaultChallenge(Base64.getUrlDecoder().decode(ceremonySession.getChallenge())));
    }

    private List<byte[]> decodeCredentialIds(List<String> credentialIds) {
        if (credentialIds == null || credentialIds.isEmpty()) {
            return null;
        }
        return credentialIds.stream().map(credentialConverter::decodeBase64).toList();
    }

    private void requireSessionUser(PasskeyCeremonySession ceremonySession, Integer userId) {
        if (ceremonySession.getUserId() == null || !ceremonySession.getUserId().equals(userId)) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Passkey 会话用户不匹配");
        }
    }

    private PublicKeyCredentialDescriptor toDescriptor(PasskeyCredentialEntity credential) {
        return new PublicKeyCredentialDescriptor(
                PublicKeyCredentialType.PUBLIC_KEY,
                credentialConverter.decodeBase64(credential.getCredentialId()),
                credentialConverter.toAuthenticator(credential).getTransports()
        );
    }

    private List<PublicKeyCredentialParameters> supportedCredentialParameters() {
        return List.of(
                credentialParameter(COSEAlgorithmIdentifier.ES256),
                credentialParameter(COSEAlgorithmIdentifier.ES384),
                credentialParameter(COSEAlgorithmIdentifier.ES512),
                credentialParameter(COSEAlgorithmIdentifier.RS256),
                credentialParameter(COSEAlgorithmIdentifier.RS384),
                credentialParameter(COSEAlgorithmIdentifier.RS512),
                credentialParameter(COSEAlgorithmIdentifier.PS256),
                credentialParameter(COSEAlgorithmIdentifier.PS384),
                credentialParameter(COSEAlgorithmIdentifier.PS512),
                credentialParameter(COSEAlgorithmIdentifier.EdDSA)
        );
    }

    private PublicKeyCredentialParameters credentialParameter(COSEAlgorithmIdentifier algorithm) {
        return new PublicKeyCredentialParameters(PublicKeyCredentialType.PUBLIC_KEY, algorithm);
    }

    private AuthenticatorAttachment resolveAttachment(PasskeySettings settings) {
        String attachment = settings.getAttachmentPreference();
        return attachment == null || attachment.isBlank() ? null : AuthenticatorAttachment.create(attachment);
    }

    private UserVerificationRequirement resolveUserVerification(PasskeySettings settings) {
        return UserVerificationRequirement.create(settings.getUserVerification());
    }

    private boolean isUserVerificationRequired(PasskeyCeremonySession ceremonySession) {
        return "required".equals(ceremonySession.getUserVerification());
    }

    private JsonNode wrapPublicKey(Object publicKeyOptions) {
        try {
            JsonNode publicKey = objectMapper.readTree(webAuthnSupport.getObjectConverter()
                    .getJsonConverter().writeValueAsString(publicKeyOptions));
            return objectMapper.createObjectNode().set("publicKey", publicKey);
        } catch (Exception exception) {
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "生成 Passkey 选项失败");
        }
    }

    private String serializePayload(JsonNode payload) {
        if (payload == null || payload.isNull()) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Passkey 响应不能为空");
        }
        try {
            return objectMapper.writeValueAsString(payload);
        } catch (Exception exception) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Passkey 响应格式无效");
        }
    }

    private String resolveDisplayName(UserEntity user) {
        return user.getDisplayName() == null || user.getDisplayName().isBlank()
                ? resolveUserName(user) : user.getDisplayName();
    }

    private String resolveUserName(UserEntity user) {
        return user.getUsername() == null || user.getUsername().isBlank()
                ? "user-" + user.getId() : user.getUsername();
    }

    private BusinessException verificationFailure(Exception exception) {
        String message = exception.getMessage();
        return new BusinessException(ErrorCode.INVALID_ARGUMENT,
                message == null || message.isBlank() ? "Passkey 验证失败" : message);
    }
}
