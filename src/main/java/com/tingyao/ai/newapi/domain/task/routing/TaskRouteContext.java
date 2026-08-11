package com.tingyao.ai.newapi.domain.task.routing;

import com.tingyao.ai.newapi.infrastructure.persistence.channel.entity.ChannelEntity;
import com.tingyao.ai.newapi.domain.channel.affinity.ChannelAffinityPreselectResult;

public class TaskRouteContext {

    /** 本次任务实际参与分发的用户分组。 */
    private final String effectiveGroup;

    /** 客户端请求的原始模型名。 */
    private final String originModelName;

    /** 应用渠道映射后的上游模型名。 */
    private final String upstreamModelName;

    /** 已选渠道实体，仅供本次任务运行时使用。 */
    private final ChannelEntity selectedChannel;

    /** 当前请求选中的渠道密钥，不记录到公开响应。 */
    private final String usingKey;

    /** 当前渠道是否以多 Key 模式选中了本次密钥。 */
    private final boolean multiKey;
    private final ChannelAffinityPreselectResult affinityPreselect;

    public TaskRouteContext(String effectiveGroup,
                            String originModelName,
                            String upstreamModelName,
                            ChannelEntity selectedChannel,
                            String usingKey) {
        this(effectiveGroup, originModelName, upstreamModelName, selectedChannel, usingKey, false);
    }

    public TaskRouteContext(String effectiveGroup,
                            String originModelName,
                            String upstreamModelName,
                            ChannelEntity selectedChannel,
                            String usingKey,
                            boolean multiKey) {
        this(effectiveGroup, originModelName, upstreamModelName, selectedChannel, usingKey, multiKey,
                ChannelAffinityPreselectResult.empty());
    }

    public TaskRouteContext(String effectiveGroup, String originModelName, String upstreamModelName,
                            ChannelEntity selectedChannel, String usingKey, boolean multiKey,
                            ChannelAffinityPreselectResult affinityPreselect) {
        this.effectiveGroup = effectiveGroup;
        this.originModelName = originModelName;
        this.upstreamModelName = upstreamModelName;
        this.selectedChannel = selectedChannel;
        this.usingKey = usingKey;
        this.multiKey = multiKey;
        this.affinityPreselect = affinityPreselect == null ? ChannelAffinityPreselectResult.empty() : affinityPreselect;
    }

    public String getEffectiveGroup() {
        return effectiveGroup;
    }

    public String getOriginModelName() {
        return originModelName;
    }

    public String getUpstreamModelName() {
        return upstreamModelName;
    }

    public ChannelEntity getSelectedChannel() {
        return selectedChannel;
    }

    public String getUsingKey() {
        return usingKey;
    }

    public boolean isMultiKey() {
        return multiKey;
    }

    public ChannelAffinityPreselectResult getAffinityPreselect() { return affinityPreselect; }
}
