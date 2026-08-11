package com.tingyao.ai.newapi.bootstrap.init.lifecycle;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.tingyao.ai.newapi.bootstrap.config.NewApiProperties;
import com.tingyao.ai.newapi.infrastructure.persistence.setup.entity.SetupEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.setup.mapper.SetupMapper;
import com.tingyao.ai.newapi.infrastructure.persistence.user.entity.UserEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.user.mapper.UserMapper;
import java.time.Instant;
import java.util.concurrent.atomic.AtomicReference;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
@Service
public class SetupStateService {

    private static final Logger log = LoggerFactory.getLogger(SetupStateService.class);
    private static final int ROOT_USER_ROLE = 100;

    private final ObjectProvider<SetupMapper> setupMapperProvider;
    private final ObjectProvider<UserMapper> userMapperProvider;
    private final NewApiProperties newApiProperties;
    private final AtomicReference<SetupStateSnapshot> currentSnapshot =
            new AtomicReference<>(new SetupStateSnapshot(false, false));

    public SetupStateService(ObjectProvider<SetupMapper> setupMapperProvider,
                             ObjectProvider<UserMapper> userMapperProvider,
                             NewApiProperties newApiProperties) {
        this.setupMapperProvider = setupMapperProvider;
        this.userMapperProvider = userMapperProvider;
        this.newApiProperties = newApiProperties;
    }

    public SetupStateSnapshot refreshSnapshot() {
        if (!newApiProperties.getDatasource().isEnabled()) {
            SetupStateSnapshot snapshot = new SetupStateSnapshot(false, false);
            currentSnapshot.set(snapshot);
            log.info("Setup state bootstrap skipped because datasource is disabled");
            return snapshot;
        }

        SetupMapper setupMapper = setupMapperProvider.getIfAvailable();
        UserMapper userMapper = userMapperProvider.getIfAvailable();
        if (setupMapper == null || userMapper == null) {
            SetupStateSnapshot snapshot = new SetupStateSnapshot(false, false);
            currentSnapshot.set(snapshot);
            log.info("Setup state bootstrap skipped because persistence mappers are unavailable");
            return snapshot;
        }

        boolean setupRecordExists = setupMapper.selectCount(null) > 0;
        boolean rootUserExists = userMapper.selectCount(new LambdaQueryWrapper<UserEntity>()
                .eq(UserEntity::getRole, ROOT_USER_ROLE)
                .isNull(UserEntity::getDeletedAt)) > 0;

        SetupStateSnapshot snapshot = new SetupStateSnapshot(setupRecordExists, rootUserExists);
        currentSnapshot.set(snapshot);
        return snapshot;
    }

    public SetupStateSnapshot getCurrentSnapshot() {
        return currentSnapshot.get();
    }

    /** 创建 setup 记录，供首次初始化和启动时 Root 用户遗留修复复用。 */
    public void createSetupRecord() {
        if (!newApiProperties.getDatasource().isEnabled()) {
            throw new IllegalStateException("Setup persistence is unavailable because datasource is disabled");
        }

        SetupMapper setupMapper = setupMapperProvider.getIfAvailable();
        if (setupMapper == null) {
            throw new IllegalStateException("Setup persistence mapper is unavailable");
        }

        SetupEntity setupEntity = new SetupEntity();
        setupEntity.setVersion(newApiProperties.getApp().getVersion());
        setupEntity.setInitializedAt(Instant.now().getEpochSecond());
        if (setupMapper.insert(setupEntity) <= 0) {
            throw new IllegalStateException("Setup record was not created");
        }
    }
}
