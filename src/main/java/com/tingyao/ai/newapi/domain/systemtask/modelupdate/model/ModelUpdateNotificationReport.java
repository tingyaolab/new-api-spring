package com.tingyao.ai.newapi.domain.systemtask.modelupdate.model;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** 收集模型巡检通知需要的明细，避免污染系统任务结果 DTO。 */
public class ModelUpdateNotificationReport {

    /** 失败渠道 ID，保持巡检顺序。 */
    private final List<Integer> failedChannelIds = new ArrayList<>();

    /** 有变化的渠道摘要。 */
    private final List<ModelUpdateChannelSummary> channelSummaries = new ArrayList<>();

    /** 去重后的模型示例。 */
    private final Set<String> addModelSamples = new LinkedHashSet<>();
    private final Set<String> removeModelSamples = new LinkedHashSet<>();

    public void recordFailure(Integer channelId) {
        if (channelId != null) {
            failedChannelIds.add(channelId);
        }
    }

    public void recordChange(String channelName,
                             List<String> addModels,
                             List<String> removeModels,
                             int autoAddedModels) {
        List<String> normalizedAddModels = normalizeModels(addModels);
        List<String> normalizedRemoveModels = normalizeModels(removeModels);
        int addCount = normalizedAddModels.size() + Math.max(0, autoAddedModels);
        if (addCount > 0 || !normalizedRemoveModels.isEmpty()) {
            channelSummaries.add(new ModelUpdateChannelSummary(
                    channelName == null ? "" : channelName,
                    addCount,
                    normalizedRemoveModels.size()));
        }
        addModelSamples.addAll(normalizedAddModels);
        removeModelSamples.addAll(normalizedRemoveModels);
    }

    public List<Integer> getFailedChannelIds() {
        return List.copyOf(failedChannelIds);
    }

    public List<ModelUpdateChannelSummary> getChannelSummaries() {
        return List.copyOf(channelSummaries);
    }

    public List<String> getAddModelSamples() {
        return List.copyOf(addModelSamples);
    }

    public List<String> getRemoveModelSamples() {
        return List.copyOf(removeModelSamples);
    }

    private List<String> normalizeModels(List<String> models) {
        Set<String> normalized = new LinkedHashSet<>();
        if (models == null) {
            return List.of();
        }
        for (String model : models) {
            if (model != null && !model.isBlank()) {
                normalized.add(model.trim());
            }
        }
        return List.copyOf(normalized);
    }
}
