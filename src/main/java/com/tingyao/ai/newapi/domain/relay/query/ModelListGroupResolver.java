package com.tingyao.ai.newapi.domain.relay.query;

import com.tingyao.ai.newapi.common.context.TokenContext;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.common.error.I18nBusinessException;
import com.tingyao.ai.newapi.domain.relay.route.AutoGroupResolver;
import com.tingyao.ai.newapi.infrastructure.persistence.user.entity.UserEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.user.repository.UserRepository;
import com.tingyao.ai.newapi.support.i18n.constant.I18nMessageKeys;
import org.springframework.stereotype.Service;

import java.util.List;

/** 按 Go 模型列表规则解析 Token 可见的渠道分组。 */
@Service
public class ModelListGroupResolver {

    private static final String AUTO_GROUP = "auto";

    private final AutoGroupResolver autoGroupResolver;
    private final UserRepository userRepository;

    public ModelListGroupResolver(AutoGroupResolver autoGroupResolver, UserRepository userRepository) {
        this.autoGroupResolver = autoGroupResolver;
        this.userRepository = userRepository;
    }

    public List<String> resolveOwnerGroups(TokenContext tokenContext) {
        String tokenGroup = normalize(tokenContext.getTokenGroup());
        String userGroup = normalize(tokenContext.getUserGroup());
        // Go 仅在空分组或自动分组时回退查询用户表。
        if (userGroup.isEmpty() && (tokenGroup.isEmpty() || AUTO_GROUP.equals(tokenGroup))) {
            userGroup = loadUserGroup(tokenContext.getUserId());
        }
        if (AUTO_GROUP.equals(tokenGroup)) {
            return autoGroupResolver.resolveForUser(userGroup);
        }
        return List.of(tokenGroup.isEmpty() ? userGroup : tokenGroup);
    }

    private String loadUserGroup(Integer userId) {
        if (!userRepository.isPersistenceAvailable()) {
            throw new I18nBusinessException(ErrorCode.SYSTEM_ERROR, I18nMessageKeys.COMMON_DATABASE_ERROR);
        }
        UserEntity userEntity = userRepository.findById(userId)
                .orElseThrow(() -> new I18nBusinessException(ErrorCode.SYSTEM_ERROR,
                        I18nMessageKeys.COMMON_DATABASE_ERROR));
        return normalize(userEntity.getUserGroup());
    }

    private String normalize(String value) {
        return value == null ? "" : value.trim();
    }
}
