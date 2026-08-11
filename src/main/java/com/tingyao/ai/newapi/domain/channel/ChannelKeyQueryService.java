package com.tingyao.ai.newapi.domain.channel;

import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.domain.relay.helper.ChannelKeyCodec;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.entity.ChannelEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.repository.ChannelRepository;
import org.springframework.stereotype.Service;

/** 在已完成鉴权与安全验证后读取渠道明文密钥。 */
@Service
public class ChannelKeyQueryService {

    private final ChannelRepository channelRepository;
    private final ChannelKeyCodec channelKeyCodec;

    public ChannelKeyQueryService(ChannelRepository channelRepository,
                                  ChannelKeyCodec channelKeyCodec) {
        this.channelRepository = channelRepository;
        this.channelKeyCodec = channelKeyCodec;
    }

    /** 不向其他查询接口泄露密钥，只从该受保护入口返回。 */
    public String getRawKey(Integer channelId) {
        ChannelEntity channel = channelRepository.findById(channelId)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "渠道不存在"));
        return channelKeyCodec.decode(channel);
    }
}
