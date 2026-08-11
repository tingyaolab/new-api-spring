package com.tingyao.ai.newapi.domain.channel.upstream;

import com.tingyao.ai.newapi.infrastructure.persistence.channel.entity.ChannelEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.repository.ChannelRepository;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class ChannelModelFetchService {

    private final ChannelRepository channelRepository;
    private final ChannelUpstreamModelClient upstreamModelClient;

    public ChannelModelFetchService(ChannelRepository channelRepository,
                                    ChannelUpstreamModelClient upstreamModelClient) {
        this.channelRepository = channelRepository;
        this.upstreamModelClient = upstreamModelClient;
    }

    public List<String> fetchPersistedChannelModels(Integer channelId) {
        if (channelId == null || channelId <= 0) {
            throw new IllegalArgumentException("invalid channel id");
        }
        // 已保存渠道必须带完整配置，包含 header_override 等高级规则
        ChannelEntity channel = channelRepository.findById(channelId)
                .orElseThrow(() -> new IllegalArgumentException("channel not found"));
        return upstreamModelClient.fetchModelIds(channel);
    }

    public List<String> fetchProbeModels(Integer type, String key, String baseUrl) {
        // 临时探测只使用弹窗入参，对齐 Go FetchModels 的轻量路径
        ChannelEntity channel = new ChannelEntity();
        channel.setType(type);
        channel.setBaseUrl(baseUrl);
        channel.setKeyCiphertext(firstKeyLine(key));
        channel.setKeyNonce(null);
        channel.setKeyVersion(1);
        return upstreamModelClient.fetchModelIdsForProbe(channel);
    }

    private String firstKeyLine(String key) {
        if (key == null || key.isBlank()) {
            return "";
        }
        // Go 端多行 Key 仅取第一行
        String trimmedKey = key.trim();
        int lineBreakIndex = trimmedKey.indexOf('\n');
        if (lineBreakIndex < 0) {
            return trimmedKey;
        }
        return trimmedKey.substring(0, lineBreakIndex).trim();
    }
}
