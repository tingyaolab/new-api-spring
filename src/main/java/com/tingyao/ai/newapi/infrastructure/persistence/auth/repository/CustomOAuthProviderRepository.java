package com.tingyao.ai.newapi.infrastructure.persistence.auth.repository;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.tingyao.ai.newapi.infrastructure.persistence.auth.entity.CustomOAuthProviderEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.auth.mapper.CustomOAuthProviderMapper;
import java.util.List;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Repository;

@Repository
public class CustomOAuthProviderRepository {
    private final ObjectProvider<CustomOAuthProviderMapper> mapperProvider;

    public CustomOAuthProviderRepository(ObjectProvider<CustomOAuthProviderMapper> mapperProvider) {
        this.mapperProvider = mapperProvider;
    }

    public List<CustomOAuthProviderEntity> findEnabled() {
        CustomOAuthProviderMapper mapper = mapperProvider.getIfAvailable();
        if (mapper == null) {
            return List.of();
        }
        return mapper.selectList(new LambdaQueryWrapper<CustomOAuthProviderEntity>()
                .eq(CustomOAuthProviderEntity::getEnabled, true)
                .orderByAsc(CustomOAuthProviderEntity::getId));
    }
}
