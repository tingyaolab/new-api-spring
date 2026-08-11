package com.tingyao.ai.newapi.infrastructure.persistence.channel.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.tingyao.ai.newapi.domain.channel.ChannelSearchCriteria;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.entity.ChannelEntity;
import org.apache.ibatis.annotations.Param;

import java.util.List;
import java.util.Map;

public interface ChannelMapper extends BaseMapper<ChannelEntity> {

    IPage<ChannelEntity> selectChannelPage(Page<ChannelEntity> page,
                                           @Param("criteria") ChannelSearchCriteria criteria);

    long countChannels(@Param("criteria") ChannelSearchCriteria criteria);

    List<Map<String, Object>> countByType();

    int increaseUsedQuota(@Param("channelId") Integer channelId, @Param("quota") long quota);
}
