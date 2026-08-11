package com.tingyao.ai.newapi.infrastructure.persistence.channel.repository;

import com.tingyao.ai.newapi.infrastructure.persistence.channel.entity.AbilityEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.mapper.AbilityMapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.List;

@Repository
public class AbilityRepository {

    private final ObjectProvider<AbilityMapper> abilityMapperProvider;

    public AbilityRepository(ObjectProvider<AbilityMapper> abilityMapperProvider) {
        this.abilityMapperProvider = abilityMapperProvider;
    }

    public boolean isPersistenceAvailable() {
        return abilityMapperProvider.getIfAvailable() != null;
    }

    public List<AbilityEntity> listEnabled() {
        AbilityMapper abilityMapper = abilityMapperProvider.getIfAvailable();
        if (abilityMapper == null) {
            return List.of();
        }
        return abilityMapper.selectEnabled();
    }

    public List<AbilityEntity> listEnabledByGroup(String abilityGroup) {
        AbilityMapper abilityMapper = abilityMapperProvider.getIfAvailable();
        if (abilityMapper == null || abilityGroup == null || abilityGroup.isBlank()) {
            return List.of();
        }
        return abilityMapper.selectEnabledByGroup(abilityGroup);
    }

    public List<AbilityEntity> listEnabledByGroupAndModel(String abilityGroup, String modelName) {
        AbilityMapper abilityMapper = abilityMapperProvider.getIfAvailable();
        if (abilityMapper == null || abilityGroup == null || abilityGroup.isBlank() || modelName == null || modelName.isBlank()) {
            return List.of();
        }
        return abilityMapper.selectEnabledByGroupAndModel(abilityGroup, modelName);
    }

    public List<String> listDistinctModelsByGroupAndChannelIds(String abilityGroup, Collection<Integer> channelIds) {
        if (channelIds == null || channelIds.isEmpty()) {
            return List.of();
        }
        return listEnabledByGroup(abilityGroup).stream()
                .filter(ability -> channelIds.contains(ability.getChannelId()))
                .map(AbilityEntity::getModel)
                .distinct()
                .sorted()
                .toList();
    }

    public List<String> listDistinctEnabledModels() {
        AbilityMapper abilityMapper = abilityMapperProvider.getIfAvailable();
        if (abilityMapper == null) {
            return List.of();
        }
        return abilityMapper.selectDistinctEnabledModels();
    }

    @Transactional
    public void replaceChannelAbilities(Integer channelId, List<AbilityEntity> abilities) {
        AbilityMapper abilityMapper = abilityMapperProvider.getIfAvailable();
        if (abilityMapper == null || channelId == null) {
            return;
        }
        deleteByChannelId(channelId);
        if (abilities == null || abilities.isEmpty()) {
            return;
        }
        for (AbilityEntity ability : abilities) {
            abilityMapper.insertAbility(ability);
        }
    }

    public void deleteByChannelId(Integer channelId) {
        AbilityMapper abilityMapper = abilityMapperProvider.getIfAvailable();
        if (abilityMapper == null || channelId == null) {
            return;
        }
        abilityMapper.deleteByChannelId(channelId);
    }

    public void deleteByChannelIds(Collection<Integer> channelIds) {
        AbilityMapper abilityMapper = abilityMapperProvider.getIfAvailable();
        if (abilityMapper == null || channelIds == null || channelIds.isEmpty()) {
            return;
        }
        abilityMapper.deleteByChannelIds(channelIds);
    }

    public void deleteAll() {
        AbilityMapper abilityMapper = abilityMapperProvider.getIfAvailable();
        if (abilityMapper == null) {
            return;
        }
        abilityMapper.deleteAll();
    }
}
