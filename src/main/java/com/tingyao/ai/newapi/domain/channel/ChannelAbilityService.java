package com.tingyao.ai.newapi.domain.channel;

import com.tingyao.ai.newapi.infrastructure.persistence.channel.entity.AbilityEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.entity.ChannelEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.repository.AbilityRepository;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.repository.ChannelRepository;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

@Service
public class ChannelAbilityService {

    private final AbilityRepository abilityRepository;
    private final ChannelRepository channelRepository;

    public ChannelAbilityService(AbilityRepository abilityRepository,
                                 ChannelRepository channelRepository) {
        this.abilityRepository = abilityRepository;
        this.channelRepository = channelRepository;
    }

    public void rebuildChannelAbilities(ChannelEntity channelEntity) {
        if (channelEntity == null || channelEntity.getId() == null) {
            return;
        }
        abilityRepository.replaceChannelAbilities(channelEntity.getId(), buildAbilities(channelEntity));
    }

    public void deleteChannelAbilities(Integer channelId) {
        abilityRepository.deleteByChannelId(channelId);
    }

    public void deleteChannelAbilities(List<Integer> channelIds) {
        abilityRepository.deleteByChannelIds(channelIds);
    }

    /** 启动缓存失败时按渠道源数据重建 ability，供一次性自愈重试使用。 */
    public int rebuildAllChannelAbilities() {
        List<ChannelEntity> channels = channelRepository.listAllChannels();
        // 先清除孤立记录，确保已删除渠道的旧 ability 不再参与缓存构建。
        abilityRepository.deleteAll();
        for (ChannelEntity channel : channels) {
            rebuildChannelAbilities(channel);
        }
        return channels.size();
    }

    private List<AbilityEntity> buildAbilities(ChannelEntity channelEntity) {
        Set<String> groups = parseCsv(channelEntity.getChannelGroup());
        Set<String> models = parseCsv(channelEntity.getModels());
        if (models.isEmpty()) {
            return List.of();
        }
        if (groups.isEmpty()) {
            groups.add(ChannelConstants.DEFAULT_GROUP);
        }

        boolean enabled = ChannelConstants.STATUS_ENABLED == defaultStatus(channelEntity.getStatus());
        List<AbilityEntity> abilities = new ArrayList<>();
        for (String group : groups) {
            for (String model : models) {
                AbilityEntity ability = new AbilityEntity();
                ability.setAbilityGroup(group);
                ability.setModel(model);
                ability.setChannelId(channelEntity.getId());
                ability.setEnabled(enabled);
                ability.setPriority(defaultPriority(channelEntity.getPriority()));
                ability.setWeight(defaultWeight(channelEntity.getWeight()));
                ability.setTag(channelEntity.getTag());
                abilities.add(ability);
            }
        }
        return abilities;
    }

    private Set<String> parseCsv(String value) {
        Set<String> values = new LinkedHashSet<>();
        if (value == null || value.isBlank()) {
            return values;
        }
        String[] segments = value.split(",");
        for (String segment : segments) {
            String trimmedSegment = segment.trim();
            if (!trimmedSegment.isEmpty()) {
                values.add(trimmedSegment);
            }
        }
        return values;
    }

    private int defaultStatus(Integer status) {
        return status == null ? ChannelConstants.STATUS_ENABLED : status;
    }

    private long defaultPriority(Long priority) {
        return priority == null ? 0L : priority;
    }

    private int defaultWeight(Integer weight) {
        return weight == null ? 0 : weight;
    }
}
