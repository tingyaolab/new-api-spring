package com.tingyao.ai.newapi.support.auth;

import com.tingyao.ai.newapi.infrastructure.persistence.user.entity.UserEntity;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import org.springframework.stereotype.Service;

import java.util.Optional;

@Service
public class UserSessionService {

    public Optional<Integer> readUserId(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        if (session == null) {
            return Optional.empty();
        }
        return resolveInteger(session.getAttribute(AuthConstants.SESSION_USER_ID));
    }

    public Optional<Integer> readEnabledUserId(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        if (session == null || !isEnabled(session)) {
            return Optional.empty();
        }
        return resolveInteger(session.getAttribute(AuthConstants.SESSION_USER_ID));
    }

    public Optional<String> readUsername(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        if (session == null) {
            return Optional.empty();
        }
        Object username = session.getAttribute(AuthConstants.SESSION_USERNAME);
        return username instanceof String stringValue
                ? Optional.of(stringValue)
                : Optional.empty();
    }

    public void writeLoginSession(HttpServletRequest request, UserEntity userEntity) {
        HttpSession session = request.getSession(true);
        session.setAttribute(AuthConstants.SESSION_USER_ID, userEntity.getId());
        session.setAttribute(AuthConstants.SESSION_USERNAME, userEntity.getUsername());
        session.setAttribute(AuthConstants.SESSION_ROLE, userEntity.getRole());
        session.setAttribute(AuthConstants.SESSION_STATUS, userEntity.getStatus());
        session.setAttribute(AuthConstants.SESSION_GROUP, userEntity.getUserGroup());
    }

    /** 密码校验通过后仅保存待验证身份，不建立正式登录态。 */
    public void writePendingLoginSession(HttpServletRequest request, UserEntity userEntity) {
        HttpSession session = request.getSession(true);
        session.setAttribute(AuthConstants.SESSION_PENDING_USER_ID, userEntity.getId());
        session.setAttribute(AuthConstants.SESSION_PENDING_USERNAME, userEntity.getUsername());
    }

    public Optional<Integer> readPendingUserId(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        if (session == null) {
            return Optional.empty();
        }
        return resolveInteger(session.getAttribute(AuthConstants.SESSION_PENDING_USER_ID));
    }

    public void clearPendingLoginSession(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        if (session == null) {
            return;
        }
        session.removeAttribute(AuthConstants.SESSION_PENDING_USER_ID);
        session.removeAttribute(AuthConstants.SESSION_PENDING_USERNAME);
    }

    /** aff 为空时保留已有值，与 Go GenerateOAuthCode 一致。 */
    public void writeOAuthState(HttpServletRequest request, String state, String affiliateCode) {
        HttpSession session = request.getSession(true);
        if (affiliateCode != null && !affiliateCode.isEmpty()) {
            session.setAttribute(AuthConstants.SESSION_AFFILIATE_CODE, affiliateCode);
        }
        session.setAttribute(AuthConstants.SESSION_OAUTH_STATE, state);
    }

    public Optional<String> readOAuthState(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        if (session == null) {
            return Optional.empty();
        }
        Object state = session.getAttribute(AuthConstants.SESSION_OAUTH_STATE);
        return state instanceof String stringState && !stringState.isEmpty()
                ? Optional.of(stringState)
                : Optional.empty();
    }

    public Optional<String> readAffiliateCode(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        if (session == null) {
            return Optional.empty();
        }
        Object affiliateCode = session.getAttribute(AuthConstants.SESSION_AFFILIATE_CODE);
        return affiliateCode instanceof String stringValue && !stringValue.isEmpty()
                ? Optional.of(stringValue)
                : Optional.empty();
    }

    public void clearSession(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        if (session != null) {
            session.invalidate();
        }
    }

    private Optional<Integer> resolveInteger(Object value) {
        if (value instanceof Integer integerValue) {
            return Optional.of(integerValue);
        }
        if (value instanceof Number numberValue) {
            return Optional.of(numberValue.intValue());
        }
        if (value instanceof String stringValue) {
            try {
                return Optional.of(Integer.parseInt(stringValue));
            } catch (NumberFormatException exception) {
                return Optional.empty();
            }
        }
        return Optional.empty();
    }

    private boolean isEnabled(HttpSession session) {
        return resolveInteger(session.getAttribute(AuthConstants.SESSION_STATUS))
                .filter(status -> status == AuthConstants.USER_STATUS_ENABLED)
                .isPresent();
    }
}
