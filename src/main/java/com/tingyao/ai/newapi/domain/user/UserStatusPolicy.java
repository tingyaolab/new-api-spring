package com.tingyao.ai.newapi.domain.user;

import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.support.auth.AuthConstants;
import org.springframework.stereotype.Component;

@Component
public class UserStatusPolicy {

    public boolean canManageTargetRole(Integer actorRole, Integer targetRole) {
        return actorRole != null && targetRole != null && actorRole > targetRole;
    }

    public void ensureCanManageTargetRole(Integer actorRole, Integer targetRole) {
        if (!canManageTargetRole(actorRole, targetRole)) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "Cannot manage user with same or higher role");
        }
    }

    public void ensureCreatableRole(Integer actorRole, Integer targetRole) {
        if (targetRole == null) {
            return;
        }
        if (targetRole != 0 && targetRole != AuthConstants.ROLE_COMMON_USER) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Only guest or common user can be created");
        }
        if (!canManageTargetRole(actorRole, targetRole)) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "Cannot create user with same or higher role");
        }
    }
}
