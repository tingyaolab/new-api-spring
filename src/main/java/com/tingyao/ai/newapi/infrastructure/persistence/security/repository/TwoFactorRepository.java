package com.tingyao.ai.newapi.infrastructure.persistence.security.repository;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.tingyao.ai.newapi.infrastructure.persistence.security.entity.TwoFactorBackupCodeEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.security.entity.TwoFactorEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.security.mapper.TwoFactorBackupCodeMapper;
import com.tingyao.ai.newapi.infrastructure.persistence.security.mapper.TwoFactorMapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;
import java.time.LocalDateTime;
import java.util.List;

@Repository
public class TwoFactorRepository {

    private final ObjectProvider<TwoFactorMapper> twoFactorMapperProvider;
    private final ObjectProvider<TwoFactorBackupCodeMapper> backupCodeMapperProvider;

    public TwoFactorRepository(ObjectProvider<TwoFactorMapper> twoFactorMapperProvider,
                               ObjectProvider<TwoFactorBackupCodeMapper> backupCodeMapperProvider) {
        this.twoFactorMapperProvider = twoFactorMapperProvider;
        this.backupCodeMapperProvider = backupCodeMapperProvider;
    }

    /** 按用户读取未删除的两步验证设置。 */
    public Optional<TwoFactorEntity> findByUserId(Integer userId) {
        TwoFactorMapper twoFactorMapper = twoFactorMapperProvider.getIfAvailable();
        if (twoFactorMapper == null || userId == null) {
            return Optional.empty();
        }
        LambdaQueryWrapper<TwoFactorEntity> queryWrapper = new LambdaQueryWrapper<TwoFactorEntity>()
                .eq(TwoFactorEntity::getUserId, userId)
                .isNull(TwoFactorEntity::getDeletedAt)
                .last("LIMIT 1");
        return Optional.ofNullable(twoFactorMapper.selectOne(queryWrapper));
    }

    /** 仅在两步验证已启用时统计可用备用码。 */
    public int countUnusedBackupCodes(Integer userId) {
        TwoFactorBackupCodeMapper backupCodeMapper = backupCodeMapperProvider.getIfAvailable();
        if (backupCodeMapper == null || userId == null) {
            return 0;
        }
        Long count = backupCodeMapper.selectCount(new LambdaQueryWrapper<TwoFactorBackupCodeEntity>()
                .eq(TwoFactorBackupCodeEntity::getUserId, userId)
                .eq(TwoFactorBackupCodeEntity::getIsUsed, false)
                .isNull(TwoFactorBackupCodeEntity::getDeletedAt));
        return count == null ? 0 : count.intValue();
    }

    /** Administrator statistics count only active, enabled configurations. */
    public long countEnabledConfigurations() {
        TwoFactorMapper twoFactorMapper = requireTwoFactorMapper();
        return twoFactorMapper.selectCount(new LambdaQueryWrapper<TwoFactorEntity>()
                .eq(TwoFactorEntity::getIsEnabled, true)
                .isNull(TwoFactorEntity::getDeletedAt));
    }

    /** 读取仍可使用的备用码，密码匹配由领域服务完成。 */
    public List<TwoFactorBackupCodeEntity> listUnusedBackupCodes(Integer userId) {
        TwoFactorBackupCodeMapper backupCodeMapper = backupCodeMapperProvider.getIfAvailable();
        if (backupCodeMapper == null || userId == null) {
            return List.of();
        }
        return backupCodeMapper.selectList(new LambdaQueryWrapper<TwoFactorBackupCodeEntity>()
                .eq(TwoFactorBackupCodeEntity::getUserId, userId)
                .eq(TwoFactorBackupCodeEntity::getIsUsed, false)
                .isNull(TwoFactorBackupCodeEntity::getDeletedAt));
    }

    /** 通过条件更新保证同一备用码只能成功使用一次。 */
    public boolean markBackupCodeUsed(Integer backupCodeId, LocalDateTime usedAt) {
        TwoFactorBackupCodeMapper backupCodeMapper = backupCodeMapperProvider.getIfAvailable();
        if (backupCodeMapper == null || backupCodeId == null || usedAt == null) {
            return false;
        }
        return backupCodeMapper.update(null, new LambdaUpdateWrapper<TwoFactorBackupCodeEntity>()
                .eq(TwoFactorBackupCodeEntity::getId, backupCodeId)
                .eq(TwoFactorBackupCodeEntity::getIsUsed, false)
                .set(TwoFactorBackupCodeEntity::getIsUsed, true)
                .set(TwoFactorBackupCodeEntity::getUsedAt, usedAt)) > 0;
    }

    /** 成功验证后清除失败状态并记录最近使用时间。 */
    public boolean resetVerificationState(Integer twoFactorId, LocalDateTime usedAt) {
        TwoFactorMapper twoFactorMapper = twoFactorMapperProvider.getIfAvailable();
        if (twoFactorMapper == null || twoFactorId == null || usedAt == null) {
            return false;
        }
        return twoFactorMapper.update(null, new LambdaUpdateWrapper<TwoFactorEntity>()
                .eq(TwoFactorEntity::getId, twoFactorId)
                .set(TwoFactorEntity::getFailedAttempts, 0)
                .set(TwoFactorEntity::getLockedUntil, null)
                .set(TwoFactorEntity::getLastUsedAt, usedAt)) > 0;
    }

    /** 使用失败次数乐观条件更新，避免并发请求绕过锁定。 */
    public boolean advanceFailedAttempt(TwoFactorEntity twoFactor, LocalDateTime now, LocalDateTime lockedUntil) {
        TwoFactorMapper twoFactorMapper = twoFactorMapperProvider.getIfAvailable();
        if (twoFactorMapper == null || twoFactor == null || twoFactor.getId() == null || now == null) {
            return false;
        }
        int expectedAttempts = twoFactor.getFailedAttempts() == null ? 0 : twoFactor.getFailedAttempts();
        return twoFactorMapper.update(null, new LambdaUpdateWrapper<TwoFactorEntity>()
                .eq(TwoFactorEntity::getId, twoFactor.getId())
                .eq(TwoFactorEntity::getFailedAttempts, expectedAttempts)
                .and(wrapper -> wrapper.isNull(TwoFactorEntity::getLockedUntil)
                        .or()
                        .le(TwoFactorEntity::getLockedUntil, now))
                .set(TwoFactorEntity::getFailedAttempts, expectedAttempts + 1)
                .set(TwoFactorEntity::getLockedUntil, lockedUntil)) > 0;
    }

    public void insert(TwoFactorEntity twoFactor) {
        requireTwoFactorMapper().insert(twoFactor);
    }

    public void enable(Integer twoFactorId) {
        int affectedRows = requireTwoFactorMapper().update(null, new LambdaUpdateWrapper<TwoFactorEntity>()
                .eq(TwoFactorEntity::getId, twoFactorId)
                .set(TwoFactorEntity::getIsEnabled, true)
                .set(TwoFactorEntity::getFailedAttempts, 0)
                .set(TwoFactorEntity::getLockedUntil, null));
        if (affectedRows == 0) {
            throw new IllegalStateException("Two-factor record was not enabled");
        }
    }

    /** 禁用和重新初始化均按 Go 事务硬删除设置及全部备用码。 */
    @Transactional
    public void hardDeleteConfiguration(Integer userId) {
        requireBackupCodeMapper().delete(new LambdaQueryWrapper<TwoFactorBackupCodeEntity>()
                .eq(TwoFactorBackupCodeEntity::getUserId, userId));
        requireTwoFactorMapper().delete(new LambdaQueryWrapper<TwoFactorEntity>()
                .eq(TwoFactorEntity::getUserId, userId));
    }

    /** 先软删除现有备用码，再在同一事务写入新哈希。 */
    @Transactional
    public void replaceBackupCodes(Integer userId, List<String> codeHashes, LocalDateTime deletedAt) {
        TwoFactorBackupCodeMapper backupCodeMapper = requireBackupCodeMapper();
        backupCodeMapper.update(null, new LambdaUpdateWrapper<TwoFactorBackupCodeEntity>()
                .eq(TwoFactorBackupCodeEntity::getUserId, userId)
                .isNull(TwoFactorBackupCodeEntity::getDeletedAt)
                .set(TwoFactorBackupCodeEntity::getDeletedAt, deletedAt));
        for (String codeHash : codeHashes) {
            TwoFactorBackupCodeEntity backupCode = new TwoFactorBackupCodeEntity();
            backupCode.setUserId(userId);
            backupCode.setCodeHash(codeHash);
            backupCode.setIsUsed(false);
            backupCodeMapper.insert(backupCode);
        }
    }

    private TwoFactorMapper requireTwoFactorMapper() {
        TwoFactorMapper mapper = twoFactorMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("Two-factor persistence is not available");
        }
        return mapper;
    }

    private TwoFactorBackupCodeMapper requireBackupCodeMapper() {
        TwoFactorBackupCodeMapper mapper = backupCodeMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("Two-factor backup code persistence is not available");
        }
        return mapper;
    }
}
