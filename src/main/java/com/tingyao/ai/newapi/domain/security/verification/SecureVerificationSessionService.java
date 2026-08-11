package com.tingyao.ai.newapi.domain.security.verification;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import org.springframework.stereotype.Service;

import java.time.Clock;

/** 维护 Go secure_verified_at 对应的短时安全验证 session。 */
@Service
public class SecureVerificationSessionService {

    public static final String VERIFIED_AT_SESSION_KEY = "secure_verified_at";
    public static final String VERIFIED_METHOD_SESSION_KEY = "secure_verified_method";
    public static final String PASSKEY_READY_AT_SESSION_KEY = "secure_passkey_ready_at";
    public static final long VERIFICATION_TIMEOUT_SECONDS = 300L;
    public static final long PASSKEY_READY_TIMEOUT_SECONDS = 60L;

    private final Clock clock;

    public SecureVerificationSessionService(Clock clock) {
        this.clock = clock;
    }

    /** 按 Go 中间件规则判定验证时间戳，不检查验证方式。 */
    public VerificationSessionState readState(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        if (session == null || session.getAttribute(VERIFIED_AT_SESSION_KEY) == null) {
            return VerificationSessionState.REQUIRED;
        }
        Object verifiedAtValue = session.getAttribute(VERIFIED_AT_SESSION_KEY);
        if (!(verifiedAtValue instanceof Long verifiedAt)) {
            clearVerification(session);
            return VerificationSessionState.INVALID;
        }
        if (clock.instant().getEpochSecond() - verifiedAt >= VERIFICATION_TIMEOUT_SECONDS) {
            clearVerification(session);
            return VerificationSessionState.EXPIRED;
        }
        return VerificationSessionState.VERIFIED;
    }

    /** 设置成功验证状态，并清理仅供 Passkey 使用的一次性标记。 */
    public long markVerified(HttpServletRequest request, String method) {
        HttpSession session = request.getSession(true);
        long now = clock.instant().getEpochSecond();
        session.removeAttribute(PASSKEY_READY_AT_SESSION_KEY);
        session.setAttribute(VERIFIED_AT_SESSION_KEY, now);
        session.setAttribute(VERIFIED_METHOD_SESSION_KEY, method);
        return now;
    }

    /** 消费 Passkey finish 写入的一次性短时标记。 */
    public boolean consumePasskeyReady(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        if (session == null) {
            return false;
        }
        Object readyAtValue = session.getAttribute(PASSKEY_READY_AT_SESSION_KEY);
        if (readyAtValue == null) {
            return false;
        }
        session.removeAttribute(PASSKEY_READY_AT_SESSION_KEY);
        if (!(readyAtValue instanceof Long readyAt)) {
            throw new IllegalStateException("Invalid passkey verification state");
        }
        return clock.instant().getEpochSecond() - readyAt < PASSKEY_READY_TIMEOUT_SECONDS;
    }

    public boolean hasVerifiedMethod(HttpServletRequest request, String method) {
        HttpSession session = request.getSession(false);
        return session != null && method != null
                && method.equals(session.getAttribute(VERIFIED_METHOD_SESSION_KEY));
    }

    /** 供后续 Passkey verify finish 接口写入短时标记。 */
    public void markPasskeyReady(HttpServletRequest request) {
        HttpSession session = request.getSession(true);
        // Go 在 Passkey finish 成功后清除旧验证，避免沿用不同方式的安全状态。
        clearVerification(session);
        session.setAttribute(PASSKEY_READY_AT_SESSION_KEY, clock.instant().getEpochSecond());
    }

    public void clearVerification(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        if (session != null) {
            clearVerification(session);
        }
    }

    private void clearVerification(HttpSession session) {
        session.removeAttribute(VERIFIED_AT_SESSION_KEY);
        session.removeAttribute(VERIFIED_METHOD_SESSION_KEY);
    }
}
