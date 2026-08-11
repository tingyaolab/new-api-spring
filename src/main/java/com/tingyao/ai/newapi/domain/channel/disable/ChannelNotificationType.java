package com.tingyao.ai.newapi.domain.channel.disable;

/** 构建通道状态变更通知类型，作为 Root 用户的频控键一部分。 */
final class ChannelNotificationType {

    private static final String CHANNEL_UPDATE_PREFIX = "channel_update";

    private ChannelNotificationType() {
    }

    static String forStatus(Integer channelId, int status) {
        return CHANNEL_UPDATE_PREFIX + "_" + channelId + "_" + status;
    }
}
