package com.tingyao.ai.newapi.infrastructure.persistence.option.repository;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.tingyao.ai.newapi.infrastructure.persistence.option.entity.OptionEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.option.mapper.OptionMapper;
import org.springframework.stereotype.Repository;
import org.springframework.beans.factory.ObjectProvider;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Repository
public class OptionRepository {

    private final ObjectProvider<OptionMapper> optionMapperProvider;

    public OptionRepository(ObjectProvider<OptionMapper> optionMapperProvider) {
        this.optionMapperProvider = optionMapperProvider;
    }

    public Map<String, String> loadSnapshot() {
        OptionMapper optionMapper = optionMapperProvider.getIfAvailable();
        if (optionMapper == null) {
            return Map.of();
        }

        List<OptionEntity> entities = optionMapper.selectList(new LambdaQueryWrapper<>());
        Map<String, String> snapshot = new LinkedHashMap<>();
        for (OptionEntity entity : entities) {
            snapshot.put(entity.getKey(), entity.getValue());
        }
        return snapshot;
    }

    public Optional<OptionEntity> findByKey(String key) {
        OptionMapper optionMapper = optionMapperProvider.getIfAvailable();
        if (optionMapper == null) {
            return Optional.empty();
        }
        return Optional.ofNullable(optionMapper.selectById(key));
    }

    public boolean isPersistenceAvailable() {
        return optionMapperProvider.getIfAvailable() != null;
    }

    public void saveOrUpdate(String key, String value) {
        OptionMapper optionMapper = optionMapperProvider.getIfAvailable();
        if (optionMapper == null) {
            return;
        }

        OptionEntity optionEntity = new OptionEntity();
        optionEntity.setKey(key);
        optionEntity.setValue(value);

        if (optionMapper.selectById(key) == null) {
            optionMapper.insert(optionEntity);
            return;
        }
        optionMapper.updateById(optionEntity);
    }
}
