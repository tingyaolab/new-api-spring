package com.tingyao.ai.newapi.infrastructure.persistence.security.repository;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.tingyao.ai.newapi.infrastructure.persistence.security.entity.PasskeyCredentialEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.security.mapper.PasskeyCredentialMapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Optional;

@Repository
public class PasskeyCredentialRepository {

    private final ObjectProvider<PasskeyCredentialMapper> passkeyCredentialMapperProvider;

    public PasskeyCredentialRepository(ObjectProvider<PasskeyCredentialMapper> passkeyCredentialMapperProvider) {
        this.passkeyCredentialMapperProvider = passkeyCredentialMapperProvider;
    }

    /** Passkey 每个用户最多保留一个有效凭证。 */
    public Optional<PasskeyCredentialEntity> findByUserId(Integer userId) {
        PasskeyCredentialMapper passkeyCredentialMapper = passkeyCredentialMapperProvider.getIfAvailable();
        if (passkeyCredentialMapper == null || userId == null) {
            return Optional.empty();
        }
        LambdaQueryWrapper<PasskeyCredentialEntity> queryWrapper = new LambdaQueryWrapper<PasskeyCredentialEntity>()
                .eq(PasskeyCredentialEntity::getUserId, userId)
                .isNull(PasskeyCredentialEntity::getDeletedAt)
                .last("LIMIT 1");
        return Optional.ofNullable(passkeyCredentialMapper.selectOne(queryWrapper));
    }

    /** 登录断言先按凭证 ID 定位用户，存储格式与 Go 一致为标准 Base64。 */
    public Optional<PasskeyCredentialEntity> findByCredentialId(String credentialId) {
        PasskeyCredentialMapper passkeyCredentialMapper = passkeyCredentialMapperProvider.getIfAvailable();
        if (passkeyCredentialMapper == null || credentialId == null || credentialId.isBlank()) {
            return Optional.empty();
        }
        LambdaQueryWrapper<PasskeyCredentialEntity> queryWrapper = new LambdaQueryWrapper<PasskeyCredentialEntity>()
                .eq(PasskeyCredentialEntity::getCredentialId, credentialId)
                .isNull(PasskeyCredentialEntity::getDeletedAt)
                .last("LIMIT 1");
        return Optional.ofNullable(passkeyCredentialMapper.selectOne(queryWrapper));
    }

    /** Go 使用硬删除后插入，确保 user_id 唯一索引允许替换 Passkey。 */
    @Transactional
    public void replace(PasskeyCredentialEntity passkeyCredentialEntity) {
        PasskeyCredentialMapper passkeyCredentialMapper = requireMapper();
        if (passkeyCredentialEntity == null || passkeyCredentialEntity.getUserId() == null) {
            throw new IllegalArgumentException("Passkey credential user id is required");
        }
        passkeyCredentialMapper.delete(new LambdaQueryWrapper<PasskeyCredentialEntity>()
                .eq(PasskeyCredentialEntity::getUserId, passkeyCredentialEntity.getUserId()));
        passkeyCredentialMapper.insert(passkeyCredentialEntity);
    }

    /** 验证环节只刷新最后使用时间，与 Go PasskeyVerifyFinish 一致。 */
    public void touchLastUsed(Integer credentialId) {
        PasskeyCredentialMapper passkeyCredentialMapper = requireMapper();
        if (credentialId == null) {
            throw new IllegalArgumentException("Passkey credential id is required");
        }
        passkeyCredentialMapper.update(null, new LambdaUpdateWrapper<PasskeyCredentialEntity>()
                .eq(PasskeyCredentialEntity::getId, credentialId)
                .set(PasskeyCredentialEntity::getLastUsedAt, LocalDateTime.now()));
    }

    public void deleteByUserId(Integer userId) {
        PasskeyCredentialMapper passkeyCredentialMapper = requireMapper();
        if (userId == null) {
            throw new IllegalArgumentException("Passkey credential user id is required");
        }
        passkeyCredentialMapper.delete(new LambdaQueryWrapper<PasskeyCredentialEntity>()
                .eq(PasskeyCredentialEntity::getUserId, userId));
    }

    public boolean isPersistenceAvailable() {
        return passkeyCredentialMapperProvider.getIfAvailable() != null;
    }

    private PasskeyCredentialMapper requireMapper() {
        PasskeyCredentialMapper passkeyCredentialMapper = passkeyCredentialMapperProvider.getIfAvailable();
        if (passkeyCredentialMapper == null) {
            throw new IllegalStateException("Passkey credential persistence is unavailable");
        }
        return passkeyCredentialMapper;
    }
}
