package com.tingyao.ai.newapi.infrastructure.persistence.user.repository;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.tingyao.ai.newapi.domain.auth.oauth.provider.model.OAuthIdentityType;
import com.tingyao.ai.newapi.infrastructure.persistence.user.entity.UserEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.user.mapper.UserMapper;
import com.tingyao.ai.newapi.support.auth.AuthConstants;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public class UserRepository {

    private final ObjectProvider<UserMapper> userMapperProvider;

    public UserRepository(ObjectProvider<UserMapper> userMapperProvider) {
        this.userMapperProvider = userMapperProvider;
    }

    public Optional<UserEntity> findById(Integer id) {
        UserMapper userMapper = userMapperProvider.getIfAvailable();
        if (userMapper == null || id == null) {
            return Optional.empty();
        }

        LambdaQueryWrapper<UserEntity> queryWrapper = new LambdaQueryWrapper<UserEntity>()
                .eq(UserEntity::getId, id)
                .isNull(UserEntity::getDeletedAt)
                .last("LIMIT 1");
        return Optional.ofNullable(userMapper.selectOne(queryWrapper));
    }

    /** 按角色读取首个有效用户，Root 通知与 Go GetRootUser 保持一致。 */
    public Optional<UserEntity> findFirstByRole(Integer role) {
        UserMapper userMapper = userMapperProvider.getIfAvailable();
        if (userMapper == null || role == null) {
            return Optional.empty();
        }
        LambdaQueryWrapper<UserEntity> queryWrapper = new LambdaQueryWrapper<UserEntity>()
                .eq(UserEntity::getRole, role)
                .isNull(UserEntity::getDeletedAt)
                .orderByAsc(UserEntity::getId)
                .last("LIMIT 1");
        return Optional.ofNullable(userMapper.selectOne(queryWrapper));
    }

    /** 查询启用且达到指定角色的通知候选用户。 */
    public List<UserEntity> findEnabledUsersAtOrAboveRole(Integer minimumRole) {
        UserMapper userMapper = userMapperProvider.getIfAvailable();
        if (userMapper == null) {
            throw new IllegalStateException("User persistence is not available");
        }
        if (minimumRole == null) {
            return List.of();
        }
        LambdaQueryWrapper<UserEntity> queryWrapper = new LambdaQueryWrapper<UserEntity>()
                .select(UserEntity::getId,
                        UserEntity::getEmail,
                        UserEntity::getRole,
                        UserEntity::getStatus,
                        UserEntity::getSetting)
                .eq(UserEntity::getStatus, AuthConstants.USER_STATUS_ENABLED)
                .ge(UserEntity::getRole, minimumRole)
                .isNull(UserEntity::getDeletedAt)
                .orderByAsc(UserEntity::getId);
        return userMapper.selectList(queryWrapper);
    }

    public Optional<UserEntity> findByIdIncludingDeleted(Integer id) {
        UserMapper userMapper = userMapperProvider.getIfAvailable();
        if (userMapper == null || id == null) {
            return Optional.empty();
        }
        return Optional.ofNullable(userMapper.selectById(id));
    }

    public Optional<UserEntity> findByIdForUpdate(Integer id) {
        UserMapper userMapper = userMapperProvider.getIfAvailable();
        if (userMapper == null || id == null) {
            return Optional.empty();
        }
        return Optional.ofNullable(userMapper.selectByIdForUpdate(id));
    }

    public Optional<UserEntity> findByUsernameOrEmail(String loginIdentity) {
        UserMapper userMapper = userMapperProvider.getIfAvailable();
        if (userMapper == null || loginIdentity == null || loginIdentity.isBlank()) {
            return Optional.empty();
        }

        LambdaQueryWrapper<UserEntity> queryWrapper = new LambdaQueryWrapper<UserEntity>()
                .and(wrapper -> wrapper.eq(UserEntity::getUsername, loginIdentity)
                        .or()
                        .eq(UserEntity::getEmail, loginIdentity))
                .isNull(UserEntity::getDeletedAt)
                .last("LIMIT 1");
        return Optional.ofNullable(userMapper.selectOne(queryWrapper));
    }

    /** 查询有效邀请码的所属用户，软删除用户不能作为邀请人。 */
    public Optional<UserEntity> findByAffiliateCode(String affiliateCode) {
        UserMapper userMapper = userMapperProvider.getIfAvailable();
        if (userMapper == null || affiliateCode == null || affiliateCode.isBlank()) {
            return Optional.empty();
        }

        LambdaQueryWrapper<UserEntity> queryWrapper = new LambdaQueryWrapper<UserEntity>()
                .eq(UserEntity::getAffCode, affiliateCode)
                .isNull(UserEntity::getDeletedAt)
                .last("LIMIT 1");
        return Optional.ofNullable(userMapper.selectOne(queryWrapper));
    }

    /** GitHub 兼容入口，底层统一按 OAuth 身份类型查询。 */
    public Optional<UserEntity> findByGithubIdIncludingDeleted(String githubId) {
        return findByOAuthIdentityIncludingDeleted(OAuthIdentityType.GITHUB, githubId);
    }

    /** OAuth 绑定查询包含软删除记录，与 Go Unscoped 重复校验一致。 */
    public Optional<UserEntity> findByOAuthIdentityIncludingDeleted(OAuthIdentityType identityType,
                                                                     String identity) {
        UserMapper userMapper = userMapperProvider.getIfAvailable();
        if (userMapper == null || identityType == null || identity == null || identity.isBlank()) {
            return Optional.empty();
        }
        LambdaQueryWrapper<UserEntity> queryWrapper = new LambdaQueryWrapper<>();
        applyOAuthIdentityCondition(queryWrapper, identityType, identity);
        queryWrapper.last("LIMIT 1");
        return Optional.ofNullable(userMapper.selectOne(queryWrapper));
    }

    /** 仅更新目标 OAuth 身份列，避免覆盖并发修改的用户资料。 */
    public boolean updateOAuthIdentity(Integer userId,
                                       OAuthIdentityType identityType,
                                       String identity) {
        UserMapper userMapper = userMapperProvider.getIfAvailable();
        if (userMapper == null || userId == null || identityType == null
                || identity == null || identity.isBlank()) {
            return false;
        }
        LambdaUpdateWrapper<UserEntity> updateWrapper = new LambdaUpdateWrapper<UserEntity>()
                .eq(UserEntity::getId, userId)
                .isNull(UserEntity::getDeletedAt);
        applyOAuthIdentityUpdate(updateWrapper, identityType, identity);
        return userMapper.update(null, updateWrapper) > 0;
    }

    public int maxUserIdIncludingDeleted() {
        UserMapper userMapper = userMapperProvider.getIfAvailable();
        if (userMapper == null) {
            return 0;
        }
        UserEntity user = userMapper.selectOne(new LambdaQueryWrapper<UserEntity>()
                .select(UserEntity::getId)
                .orderByDesc(UserEntity::getId)
                .last("LIMIT 1"));
        return user == null || user.getId() == null ? 0 : user.getId();
    }

    /** 注册重复校验同时覆盖软删除用户名，与 Go CheckUserExistOrDeleted 一致。 */
    public boolean existsByUsernameOrEmailIncludingDeleted(String username, String email) {
        UserMapper userMapper = userMapperProvider.getIfAvailable();
        if (userMapper == null || username == null || username.isBlank()) {
            return false;
        }

        LambdaQueryWrapper<UserEntity> queryWrapper = new LambdaQueryWrapper<>();
        if (email == null || email.isBlank()) {
            queryWrapper.eq(UserEntity::getUsername, username);
        } else {
            queryWrapper.and(wrapper -> wrapper.eq(UserEntity::getUsername, username)
                    .or()
                    .eq(UserEntity::getEmail, email));
        }
        return userMapper.selectCount(queryWrapper) > 0;
    }

    /** 邮箱可用性检查包含软删除记录，与 Go emailQuery 的 Unscoped 查询一致。 */
    public boolean existsByEmailIncludingDeleted(String normalizedEmail) {
        UserMapper userMapper = userMapperProvider.getIfAvailable();
        if (userMapper == null || normalizedEmail == null || normalizedEmail.isBlank()) {
            return false;
        }

        LambdaQueryWrapper<UserEntity> queryWrapper = new LambdaQueryWrapper<UserEntity>()
                .apply("LOWER(email) = {0}", normalizedEmail);
        return userMapper.selectCount(queryWrapper) > 0;
    }

    /** Caller owns the transaction; the indexed lock closes concurrent OAuth email registration races. */
    public boolean reserveEmailForCreate(String normalizedEmail) {
        UserMapper userMapper = userMapperProvider.getIfAvailable();
        if (userMapper == null) {
            throw new IllegalStateException("User email persistence is not available");
        }
        if (normalizedEmail == null || normalizedEmail.isBlank()) {
            return true;
        }
        userMapper.selectIdsByEmailForUpdate(normalizedEmail);
        return userMapper.countByNormalizedEmailExcludingUser(normalizedEmail, 0) == 0;
    }

    /** 查询至多两个有效邮箱匹配，用于区分不存在、唯一和历史歧义。 */
    public List<UserEntity> findActiveUsersByEmail(String normalizedEmail) {
        UserMapper userMapper = userMapperProvider.getIfAvailable();
        if (userMapper == null || normalizedEmail == null || normalizedEmail.isBlank()) {
            return List.of();
        }
        LambdaQueryWrapper<UserEntity> queryWrapper = new LambdaQueryWrapper<UserEntity>()
                .apply("LOWER(email) = {0}", normalizedEmail)
                .isNull(UserEntity::getDeletedAt)
                .last("LIMIT 2");
        return userMapper.selectList(queryWrapper);
    }

    public Optional<UserEntity> findByAccessToken(String accessToken) {
        UserMapper userMapper = userMapperProvider.getIfAvailable();
        if (userMapper == null || accessToken == null || accessToken.isBlank()) {
            return Optional.empty();
        }

        LambdaQueryWrapper<UserEntity> queryWrapper = new LambdaQueryWrapper<UserEntity>()
                .eq(UserEntity::getAccessToken, accessToken)
                .isNull(UserEntity::getDeletedAt)
                .last("LIMIT 1");
        return Optional.ofNullable(userMapper.selectOne(queryWrapper));
    }

    public boolean existsByUsername(String username, Integer excludeUserId) {
        UserMapper userMapper = userMapperProvider.getIfAvailable();
        if (userMapper == null || username == null || username.isBlank()) {
            return false;
        }

        LambdaQueryWrapper<UserEntity> queryWrapper = new LambdaQueryWrapper<UserEntity>()
                .eq(UserEntity::getUsername, username)
                .isNull(UserEntity::getDeletedAt);
        if (excludeUserId != null) {
            queryWrapper.ne(UserEntity::getId, excludeUserId);
        }
        return userMapper.selectCount(queryWrapper) > 0;
    }

    public boolean isPersistenceAvailable() {
        return userMapperProvider.getIfAvailable() != null;
    }

    public long countUsers(String keyword, String userGroup, Integer role, Integer status) {
        UserMapper userMapper = userMapperProvider.getIfAvailable();
        if (userMapper == null) {
            return 0;
        }
        return userMapper.selectCount(buildSearchWrapper(keyword, userGroup, role, status));
    }

    /** Go DB.Model(User).Count applies the user soft-delete scope. */
    public long countActiveUsers() {
        UserMapper userMapper = userMapperProvider.getIfAvailable();
        if (userMapper == null) {
            throw new IllegalStateException("User persistence is not available");
        }
        return userMapper.selectCount(new LambdaQueryWrapper<UserEntity>()
                .isNull(UserEntity::getDeletedAt));
    }

    public List<UserEntity> searchUsers(String keyword,
                                        String userGroup,
                                        Integer role,
                                        Integer status,
                                        int offset,
                                        int pageSize) {
        UserMapper userMapper = userMapperProvider.getIfAvailable();
        if (userMapper == null) {
            return List.of();
        }

        LambdaQueryWrapper<UserEntity> queryWrapper = buildSearchWrapper(keyword, userGroup, role, status)
                .orderByDesc(UserEntity::getId)
                .last("LIMIT " + offset + ", " + pageSize);
        return userMapper.selectList(queryWrapper);
    }

    public void insert(UserEntity userEntity) {
        UserMapper userMapper = userMapperProvider.getIfAvailable();
        if (userMapper == null) {
            return;
        }
        userMapper.insert(userEntity);
    }

    public void update(UserEntity userEntity) {
        UserMapper userMapper = userMapperProvider.getIfAvailable();
        if (userMapper == null || userEntity.getId() == null) {
            return;
        }
        userMapper.updateById(userEntity);
    }

    public void updateLastLoginAt(Integer userId, long lastLoginAt) {
        UserMapper userMapper = userMapperProvider.getIfAvailable();
        if (userMapper == null || userId == null) {
            return;
        }

        UserEntity userEntity = new UserEntity();
        userEntity.setId(userId);
        userEntity.setLastLoginAt(lastLoginAt);
        userMapper.updateById(userEntity);
    }

    public void updateAccessToken(Integer userId, String accessToken) {
        UserMapper userMapper = userMapperProvider.getIfAvailable();
        if (userMapper == null || userId == null) {
            return;
        }

        UserEntity userEntity = new UserEntity();
        userEntity.setId(userId);
        userEntity.setAccessToken(accessToken);
        userMapper.updateById(userEntity);
    }

    public void updatePassword(Integer userId, String passwordHash) {
        UserMapper userMapper = userMapperProvider.getIfAvailable();
        if (userMapper == null || userId == null || passwordHash == null || passwordHash.isBlank()) {
            throw new IllegalStateException("User password persistence is not available");
        }
        userMapper.updatePassword(userId, passwordHash);
    }

    /** 事务内锁定邮箱范围并覆盖软删除记录执行唯一性检查。 */
    @Transactional
    public boolean bindEmail(Integer userId, String normalizedEmail) {
        UserMapper userMapper = userMapperProvider.getIfAvailable();
        if (userMapper == null || userId == null || normalizedEmail == null || normalizedEmail.isBlank()) {
            throw new IllegalStateException("User email persistence is not available");
        }
        // MySQL 对 email 索引的锁定读用于串行化同一邮箱的并发绑定。
        userMapper.selectIdsByEmailForUpdate(normalizedEmail);
        if (userMapper.countByNormalizedEmailExcludingUser(normalizedEmail, userId) > 0) {
            return false;
        }
        if (userMapper.updateEmail(userId, normalizedEmail) == 0) {
            throw new IllegalStateException("User email was not updated");
        }
        return true;
    }

    public boolean reserveQuota(Integer userId, int quota) {
        UserMapper userMapper = userMapperProvider.getIfAvailable();
        if (userMapper == null || userId == null || quota <= 0) {
            return false;
        }
        return userMapper.reserveQuota(userId, quota) > 0;
    }

    public boolean refundQuota(Integer userId, int quota) {
        UserMapper userMapper = userMapperProvider.getIfAvailable();
        if (userMapper == null || userId == null || quota <= 0) {
            return false;
        }
        return userMapper.refundQuota(userId, quota) > 0;
    }

    public boolean increaseQuota(Integer userId, int quota) {
        UserMapper userMapper = userMapperProvider.getIfAvailable();
        if (userMapper == null || userId == null || quota <= 0) {
            return false;
        }
        return userMapper.increaseQuota(userId, quota) > 0;
    }

    public boolean adjustQuota(Integer userId, int quotaDelta) {
        UserMapper userMapper = userMapperProvider.getIfAvailable();
        if (userMapper == null || userId == null) {
            return false;
        }
        return userMapper.adjustQuota(userId, quotaDelta) > 0;
    }

    public boolean increaseRequestCount(Integer userId, long count) {
        UserMapper userMapper = userMapperProvider.getIfAvailable();
        if (userMapper == null || userId == null || count <= 0) {
            return false;
        }
        return userMapper.increaseRequestCount(userId, count) > 0;
    }

    public void updateSetting(Integer userId, String setting) {
        UserMapper userMapper = userMapperProvider.getIfAvailable();
        if (userMapper == null || userId == null) {
            return;
        }
        // Go 只检查 SQL 错误，不把未变更或并发删除导致的 0 影响行视为失败。
        userMapper.updateSetting(userId, setting);
    }

    public boolean decreaseQuota(Integer userId, int quota) {
        UserMapper userMapper = userMapperProvider.getIfAvailable();
        if (userMapper == null || userId == null || quota <= 0) {
            return false;
        }
        return userMapper.decreaseQuota(userId, quota) > 0;
    }

    public void updateGroup(Integer userId, String userGroup) {
        UserMapper userMapper = userMapperProvider.getIfAvailable();
        if (userMapper == null || userId == null) {
            return;
        }
        userMapper.updateGroup(userId, userGroup);
    }


    public void softDelete(Integer userId, LocalDateTime deletedAt) {
        UserMapper userMapper = userMapperProvider.getIfAvailable();
        if (userMapper == null || userId == null) {
            return;
        }

        UserEntity userEntity = new UserEntity();
        userEntity.setId(userId);
        userEntity.setDeletedAt(deletedAt);
        userMapper.updateById(userEntity);
    }

    /** 物理删除用户记录，与 Go HardDeleteUserById 保持一致。 */
    public void hardDelete(Integer userId) {
        UserMapper userMapper = userMapperProvider.getIfAvailable();
        if (userMapper == null) {
            throw new IllegalStateException("User persistence is not available");
        }
        if (userId == null) {
            throw new IllegalArgumentException("User id is required");
        }
        userMapper.deleteById(userId);
    }

    private LambdaQueryWrapper<UserEntity> buildSearchWrapper(String keyword,
                                                              String userGroup,
                                                              Integer role,
                                                              Integer status) {
        LambdaQueryWrapper<UserEntity> queryWrapper = new LambdaQueryWrapper<>();

        if (keyword != null && !keyword.isBlank()) {
            String trimmedKeyword = keyword.trim();
            queryWrapper.and(wrapper -> {
                wrapper.like(UserEntity::getUsername, trimmedKeyword)
                        .or()
                        .like(UserEntity::getEmail, trimmedKeyword)
                        .or()
                        .like(UserEntity::getDisplayName, trimmedKeyword);
                if (trimmedKeyword.chars().allMatch(Character::isDigit)) {
                    wrapper.or().eq(UserEntity::getId, Integer.parseInt(trimmedKeyword));
                }
            });
        }

        if (userGroup != null && !userGroup.isBlank()) {
            queryWrapper.eq(UserEntity::getUserGroup, userGroup.trim());
        }
        if (role != null) {
            queryWrapper.eq(UserEntity::getRole, role);
        }
        if (status != null) {
            if (status == -1) {
                queryWrapper.isNotNull(UserEntity::getDeletedAt);
            } else {
                queryWrapper.isNull(UserEntity::getDeletedAt)
                        .eq(UserEntity::getStatus, status);
            }
        }

        return queryWrapper;
    }

    private void applyOAuthIdentityCondition(LambdaQueryWrapper<UserEntity> queryWrapper,
                                             OAuthIdentityType identityType,
                                             String identity) {
        switch (identityType) {
            case GITHUB -> queryWrapper.eq(UserEntity::getGithubId, identity);
            case DISCORD -> queryWrapper.eq(UserEntity::getDiscordId, identity);
            case OIDC -> queryWrapper.eq(UserEntity::getOidcId, identity);
            case LINUX_DO -> queryWrapper.eq(UserEntity::getLinuxDoId, identity);
            case WECHAT -> queryWrapper.eq(UserEntity::getWechatId, identity);
            case TELEGRAM -> queryWrapper.eq(UserEntity::getTelegramId, identity);
        }
    }

    private void applyOAuthIdentityUpdate(LambdaUpdateWrapper<UserEntity> updateWrapper,
                                          OAuthIdentityType identityType,
                                          String identity) {
        switch (identityType) {
            case GITHUB -> updateWrapper.set(UserEntity::getGithubId, identity);
            case DISCORD -> updateWrapper.set(UserEntity::getDiscordId, identity);
            case OIDC -> updateWrapper.set(UserEntity::getOidcId, identity);
            case LINUX_DO -> updateWrapper.set(UserEntity::getLinuxDoId, identity);
            case WECHAT -> updateWrapper.set(UserEntity::getWechatId, identity);
            case TELEGRAM -> updateWrapper.set(UserEntity::getTelegramId, identity);
        }
    }
}
