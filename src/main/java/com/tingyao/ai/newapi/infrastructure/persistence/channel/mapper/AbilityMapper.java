package com.tingyao.ai.newapi.infrastructure.persistence.channel.mapper;

import com.tingyao.ai.newapi.infrastructure.persistence.channel.entity.AbilityEntity;
import org.apache.ibatis.annotations.Param;

import java.util.Collection;
import java.util.List;

public interface AbilityMapper {

    List<AbilityEntity> selectEnabled();

    List<AbilityEntity> selectEnabledByGroup(@Param("abilityGroup") String abilityGroup);

    List<String> selectDistinctEnabledModels();

    List<AbilityEntity> selectEnabledByGroupAndModel(@Param("abilityGroup") String abilityGroup,
                                                     @Param("modelName") String modelName);

    int insertAbility(@Param("ability") AbilityEntity ability);

    int deleteByChannelId(@Param("channelId") Integer channelId);

    int deleteByChannelIds(@Param("channelIds") Collection<Integer> channelIds);

    int deleteAll();
}
