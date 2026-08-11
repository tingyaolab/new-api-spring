package com.tingyao.ai.newapi.infrastructure.persistence.token.repository;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.tingyao.ai.newapi.infrastructure.persistence.token.entity.TokenEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.token.mapper.TokenMapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public class TokenRepository {

    private final ObjectProvider<TokenMapper> tokenMapperProvider;

    public TokenRepository(ObjectProvider<TokenMapper> tokenMapperProvider) {
        this.tokenMapperProvider = tokenMapperProvider;
    }

    public boolean isPersistenceAvailable() {
        return tokenMapperProvider.getIfAvailable() != null;
    }

    public long countByUserId(Integer userId) {
        TokenMapper tokenMapper = tokenMapperProvider.getIfAvailable();
        if (tokenMapper == null || userId == null) {
            return 0;
        }

        LambdaQueryWrapper<TokenEntity> queryWrapper = new LambdaQueryWrapper<TokenEntity>()
                .eq(TokenEntity::getUserId, userId)
                .isNull(TokenEntity::getDeletedAt);
        return tokenMapper.selectCount(queryWrapper);
    }

    public List<TokenEntity> listByUserId(Integer userId, int offset, int pageSize) {
        TokenMapper tokenMapper = tokenMapperProvider.getIfAvailable();
        if (tokenMapper == null || userId == null) {
            return List.of();
        }

        LambdaQueryWrapper<TokenEntity> queryWrapper = new LambdaQueryWrapper<TokenEntity>()
                .eq(TokenEntity::getUserId, userId)
                .isNull(TokenEntity::getDeletedAt)
                .orderByDesc(TokenEntity::getId)
                .last("LIMIT " + offset + ", " + pageSize);
        return tokenMapper.selectList(queryWrapper);
    }

    public long countBySearch(Integer userId, String keyword, String tokenPrefix) {
        TokenMapper tokenMapper = tokenMapperProvider.getIfAvailable();
        if (tokenMapper == null || userId == null) {
            return 0;
        }
        return tokenMapper.selectCount(buildSearchWrapper(userId, keyword, tokenPrefix));
    }

    public List<TokenEntity> search(Integer userId, String keyword, String tokenPrefix, int offset, int pageSize) {
        TokenMapper tokenMapper = tokenMapperProvider.getIfAvailable();
        if (tokenMapper == null || userId == null) {
            return List.of();
        }

        LambdaQueryWrapper<TokenEntity> queryWrapper = buildSearchWrapper(userId, keyword, tokenPrefix)
                .orderByDesc(TokenEntity::getId)
                .last("LIMIT " + offset + ", " + pageSize);
        return tokenMapper.selectList(queryWrapper);
    }

    public Optional<TokenEntity> findByIdAndUserId(Integer tokenId, Integer userId) {
        TokenMapper tokenMapper = tokenMapperProvider.getIfAvailable();
        if (tokenMapper == null || tokenId == null || userId == null) {
            return Optional.empty();
        }

        LambdaQueryWrapper<TokenEntity> queryWrapper = new LambdaQueryWrapper<TokenEntity>()
                .eq(TokenEntity::getId, tokenId)
                .eq(TokenEntity::getUserId, userId)
                .isNull(TokenEntity::getDeletedAt)
                .last("LIMIT 1");
        return Optional.ofNullable(tokenMapper.selectOne(queryWrapper));
    }

    /** 批量读取用户自己的令牌，供受限的完整密钥查看接口使用。 */
    public List<TokenEntity> findByIdsAndUserId(Collection<Integer> tokenIds, Integer userId) {
        TokenMapper tokenMapper = tokenMapperProvider.getIfAvailable();
        if (tokenMapper == null || userId == null || tokenIds == null || tokenIds.isEmpty()) {
            return List.of();
        }
        return tokenMapper.selectList(new LambdaQueryWrapper<TokenEntity>()
                .eq(TokenEntity::getUserId, userId)
                .in(TokenEntity::getId, tokenIds)
                .isNull(TokenEntity::getDeletedAt));
    }

    public Optional<TokenEntity> findByHash(String keyHash) {
        TokenMapper tokenMapper = tokenMapperProvider.getIfAvailable();
        if (tokenMapper == null || keyHash == null || keyHash.isBlank()) {
            return Optional.empty();
        }

        LambdaQueryWrapper<TokenEntity> queryWrapper = new LambdaQueryWrapper<TokenEntity>()
                .eq(TokenEntity::getKeyHash, keyHash)
                .isNull(TokenEntity::getDeletedAt)
                .last("LIMIT 1");
        return Optional.ofNullable(tokenMapper.selectOne(queryWrapper));
    }

    public void insert(TokenEntity tokenEntity) {
        TokenMapper tokenMapper = tokenMapperProvider.getIfAvailable();
        if (tokenMapper == null) {
            return;
        }
        tokenMapper.insert(tokenEntity);
    }

    public void update(TokenEntity tokenEntity) {
        TokenMapper tokenMapper = tokenMapperProvider.getIfAvailable();
        if (tokenMapper == null || tokenEntity.getId() == null) {
            return;
        }
        tokenMapper.updateById(tokenEntity);
    }

    /** 认证阶段只写回运行时状态，避免覆盖并发修改的令牌配置。 */
    public boolean updateStatus(Integer tokenId, Integer status) {
        TokenMapper tokenMapper = tokenMapperProvider.getIfAvailable();
        if (tokenMapper == null || tokenId == null || status == null) {
            return false;
        }
        return tokenMapper.update(null, new LambdaUpdateWrapper<TokenEntity>()
                .eq(TokenEntity::getId, tokenId)
                .isNull(TokenEntity::getDeletedAt)
                .set(TokenEntity::getStatus, status)) > 0;
    }

    public boolean reserveQuota(Integer tokenId, int quota) {
        TokenMapper tokenMapper = tokenMapperProvider.getIfAvailable();
        if (tokenMapper == null || tokenId == null || quota <= 0) {
            return false;
        }
        return tokenMapper.reserveQuota(tokenId, quota) > 0;
    }

    public boolean refundQuota(Integer tokenId, int quota) {
        TokenMapper tokenMapper = tokenMapperProvider.getIfAvailable();
        if (tokenMapper == null || tokenId == null || quota <= 0) {
            return false;
        }
        return tokenMapper.refundQuota(tokenId, quota) > 0;
    }

    public int batchSoftDelete(Integer userId, Collection<Integer> tokenIds, LocalDateTime deletedAt) {
        TokenMapper tokenMapper = tokenMapperProvider.getIfAvailable();
        if (tokenMapper == null || userId == null || tokenIds == null || tokenIds.isEmpty()) {
            return 0;
        }

        List<TokenEntity> tokenEntities = tokenMapper.selectList(new LambdaQueryWrapper<TokenEntity>()
                .eq(TokenEntity::getUserId, userId)
                .in(TokenEntity::getId, tokenIds)
                .isNull(TokenEntity::getDeletedAt));

        for (TokenEntity tokenEntity : tokenEntities) {
            TokenEntity updateEntity = new TokenEntity();
            updateEntity.setId(tokenEntity.getId());
            updateEntity.setDeletedAt(deletedAt);
            tokenMapper.updateById(updateEntity);
        }
        return tokenEntities.size();
    }

    /** 管理员硬删除用户时清理其全部令牌，包含历史软删除记录。 */
    public void hardDeleteByUserId(Integer userId) {
        TokenMapper tokenMapper = tokenMapperProvider.getIfAvailable();
        if (tokenMapper == null) {
            throw new IllegalStateException("Token persistence is not available");
        }
        if (userId == null) {
            throw new IllegalArgumentException("Token user id is required");
        }
        tokenMapper.delete(new LambdaQueryWrapper<TokenEntity>()
                .eq(TokenEntity::getUserId, userId));
    }

    private LambdaQueryWrapper<TokenEntity> buildSearchWrapper(Integer userId, String keyword, String tokenPrefix) {
        LambdaQueryWrapper<TokenEntity> queryWrapper = new LambdaQueryWrapper<TokenEntity>()
                .eq(TokenEntity::getUserId, userId)
                .isNull(TokenEntity::getDeletedAt);

        if (keyword != null && !keyword.isBlank()) {
            queryWrapper.apply("name LIKE {0} ESCAPE '!'", keyword);
        }
        if (tokenPrefix != null && !tokenPrefix.isBlank()) {
            queryWrapper.apply("key_prefix LIKE {0} ESCAPE '!'", tokenPrefix);
        }

        return queryWrapper;
    }
}
