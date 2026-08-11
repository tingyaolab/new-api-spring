package com.tingyao.ai.newapi.domain.relay.playground;

import com.tingyao.ai.newapi.common.context.AuthContext;
import com.tingyao.ai.newapi.common.context.TokenContext;
import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.domain.model.UserModelQueryService;
import com.tingyao.ai.newapi.infrastructure.persistence.user.entity.UserEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.user.repository.UserRepository;
import org.springframework.stereotype.Service;

/** 为 Playground 创建仅在当前请求有效的 Relay 令牌上下文。 */
@Service
public class PlaygroundRelayContextService {

    private final UserRepository userRepository;
    private final UserModelQueryService userModelQueryService;

    public PlaygroundRelayContextService(UserRepository userRepository,
                                         UserModelQueryService userModelQueryService) {
        this.userRepository = userRepository;
        this.userModelQueryService = userModelQueryService;
    }

    public TokenContext create(AuthContext authContext, String requestedGroup) {
        if (authContext == null || authContext.getUserId() == null) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED, "Authentication required");
        }
        if (!userRepository.isPersistenceAvailable()) {
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "User persistence is not available");
        }

        // 重新读取用户，确保分组和配额快照与本次请求一致。
        UserEntity userEntity = userRepository.findById(authContext.getUserId())
                .orElseThrow(() -> new BusinessException(ErrorCode.UNAUTHORIZED, "User not found"));
        String usingGroup = userModelQueryService.resolvePlaygroundGroup(userEntity.getUserGroup(), requestedGroup);

        // Playground 没有持久化 API Key，tokenId 必须为空以避免参与 Key 额度扣减。
        return new TokenContext(
                null,
                userEntity.getId(),
                "playground-" + usingGroup,
                userEntity.getQuota(),
                userEntity.getUsedQuota(),
                false,
                false,
                null,
                userEntity.getUserGroup(),
                usingGroup,
                false,
                null,
                -1L,
                false
        );
    }
}
