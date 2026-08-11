package com.tingyao.ai.newapi.domain.task.origin;

import com.tingyao.ai.newapi.infrastructure.persistence.channel.entity.ChannelEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.task.entity.TaskEntity;
import java.util.LinkedHashMap;
import java.util.Map;

/** remix 原任务的渠道、模型和计费倍率快照。 */
public class TaskOriginResolution {

    private final TaskEntity originTask;
    private final ChannelEntity lockedChannel;
    private final String originModelName;
    private final Map<String, Double> otherRatios;

    public TaskOriginResolution(TaskEntity originTask, ChannelEntity lockedChannel,
                                String originModelName, Map<String, Double> otherRatios) {
        this.originTask = originTask;
        this.lockedChannel = lockedChannel;
        this.originModelName = originModelName;
        this.otherRatios = otherRatios == null ? Map.of() : Map.copyOf(new LinkedHashMap<>(otherRatios));
    }

    public TaskEntity getOriginTask() { return originTask; }
    public ChannelEntity getLockedChannel() { return lockedChannel; }
    public String getOriginModelName() { return originModelName; }
    public Map<String, Double> getOtherRatios() { return otherRatios; }
}
