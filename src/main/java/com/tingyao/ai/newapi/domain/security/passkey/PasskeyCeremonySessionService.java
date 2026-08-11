package com.tingyao.ai.newapi.domain.security.passkey;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.domain.security.passkey.model.PasskeyCeremonySession;
import com.tingyao.ai.newapi.domain.security.passkey.model.PasskeyCeremonyType;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import org.springframework.stereotype.Service;

/** 将 Go 的 JSON SessionData 存入当前 HTTP session，并在 finish 时一次性消费。 */
@Service
public class PasskeyCeremonySessionService {

    private final ObjectMapper objectMapper;

    public PasskeyCeremonySessionService(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public void save(HttpServletRequest request,
                     PasskeyCeremonyType ceremonyType,
                     PasskeyCeremonySession ceremonySession) {
        try {
            request.getSession(true).setAttribute(ceremonyType.getSessionKey(),
                    objectMapper.writeValueAsString(ceremonySession));
        } catch (JsonProcessingException exception) {
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "保存 Passkey 会话失败");
        }
    }

    public PasskeyCeremonySession pop(HttpServletRequest request, PasskeyCeremonyType ceremonyType) {
        HttpSession session = request.getSession(false);
        if (session == null) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Passkey 会话不存在或已过期");
        }
        Object value = session.getAttribute(ceremonyType.getSessionKey());
        session.removeAttribute(ceremonyType.getSessionKey());
        if (!(value instanceof String serializedSession)) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Passkey 会话不存在或已过期");
        }
        try {
            PasskeyCeremonySession ceremonySession = objectMapper.readValue(serializedSession, PasskeyCeremonySession.class);
            if (ceremonySession.getExpiresAtMillis() < System.currentTimeMillis()) {
                throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Passkey 会话不存在或已过期");
            }
            return ceremonySession;
        } catch (JsonProcessingException exception) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Passkey 会话格式无效");
        }
    }
}
