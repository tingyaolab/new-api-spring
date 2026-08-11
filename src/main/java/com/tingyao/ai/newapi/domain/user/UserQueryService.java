package com.tingyao.ai.newapi.domain.user;

import com.tingyao.ai.newapi.common.context.AuthContext;
import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.infrastructure.persistence.user.entity.UserEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.user.repository.UserRepository;
import com.tingyao.ai.newapi.support.auth.AuthConstants;
import com.tingyao.ai.newapi.support.auth.AuthzService;
import com.tingyao.ai.newapi.web.dto.user.UserDetailView;
import com.tingyao.ai.newapi.web.dto.user.UserListItemView;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class UserQueryService {

    private final UserRepository userRepository;
    private final UserStatusPolicy userStatusPolicy;
    private final AuthzService authzService;

    public UserQueryService(UserRepository userRepository,
                            UserStatusPolicy userStatusPolicy,
                            AuthzService authzService) {
        this.userRepository = userRepository;
        this.userStatusPolicy = userStatusPolicy;
        this.authzService = authzService;
    }

    public UserPageResult<UserListItemView> listUsers(UserSearchCriteria searchCriteria) {
        ensurePersistenceAvailable();
        long total = userRepository.countUsers(
                searchCriteria.getKeyword(),
                searchCriteria.getUserGroup(),
                searchCriteria.getRole(),
                searchCriteria.getStatus()
        );
        List<UserListItemView> items = userRepository.searchUsers(
                        searchCriteria.getKeyword(),
                        searchCriteria.getUserGroup(),
                        searchCriteria.getRole(),
                        searchCriteria.getStatus(),
                        searchCriteria.getOffset(),
                        searchCriteria.getPageSize()
                ).stream()
                .map(this::toListItemView)
                .toList();
        return new UserPageResult<>(items, total, searchCriteria.getPage(), searchCriteria.getPageSize());
    }

    public UserDetailView getUserDetail(Integer userId, AuthContext actor) {
        ensurePersistenceAvailable();

        UserEntity userEntity = userRepository.findByIdIncludingDeleted(userId)
                .orElseThrow(() -> new BusinessException(ErrorCode.INVALID_ARGUMENT, "User not found"));
        userStatusPolicy.ensureCanManageTargetRole(actor.getRole(), userEntity.getRole());

        return new UserDetailView(
                userEntity.getId(),
                userEntity.getUsername(),
                userEntity.getDisplayName(),
                userEntity.getRole(),
                userEntity.getStatus(),
                userEntity.getUserGroup(),
                userEntity.getQuota(),
                userEntity.getUsedQuota(),
                userEntity.getRequestCount(),
                userEntity.getEmail(),
                userEntity.getGithubId(),
                userEntity.getDiscordId(),
                userEntity.getOidcId(),
                userEntity.getWechatId(),
                userEntity.getTelegramId(),
                userEntity.getLinuxDoId(),
                userEntity.getAffCode(),
                userEntity.getAffCount(),
                userEntity.getAffQuota(),
                userEntity.getAffHistory(),
                userEntity.getInviterId(),
                userEntity.getSetting(),
                userEntity.getRemark(),
                userEntity.getStripeCustomer(),
                userEntity.getCreatedAt(),
                userEntity.getLastLoginAt(),
                buildAdminPermissions(userEntity.getId(), userEntity.getRole())
        );
    }

    private UserListItemView toListItemView(UserEntity userEntity) {
        return new UserListItemView(
                userEntity.getId(),
                userEntity.getUsername(),
                userEntity.getDisplayName(),
                userEntity.getRole(),
                userEntity.getStatus(),
                userEntity.getUserGroup(),
                userEntity.getQuota(),
                userEntity.getUsedQuota(),
                userEntity.getRequestCount(),
                userEntity.getEmail(),
                userEntity.getGithubId(),
                userEntity.getDiscordId(),
                userEntity.getOidcId(),
                userEntity.getWechatId(),
                userEntity.getTelegramId(),
                userEntity.getLinuxDoId(),
                userEntity.getAffCode(),
                userEntity.getAffCount(),
                userEntity.getAffQuota(),
                userEntity.getAffHistory(),
                userEntity.getInviterId(),
                userEntity.getSetting(),
                userEntity.getRemark(),
                userEntity.getStripeCustomer(),
                userEntity.getCreatedAt(),
                userEntity.getLastLoginAt()
        );
    }

    private Map<String, Map<String, Boolean>> buildAdminPermissions(Integer userId, Integer role) {
        return authzService.capabilities(userId, role);
    }

    private void ensurePersistenceAvailable() {
        if (!userRepository.isPersistenceAvailable()) {
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "User persistence is not available");
        }
    }
}
