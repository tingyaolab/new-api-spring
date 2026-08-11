package com.tingyao.ai.newapi.domain.systemtask.modelupdate.notification;

import com.tingyao.ai.newapi.domain.channel.upstream.ChannelUpstreamModelUpdateSummary;
import com.tingyao.ai.newapi.domain.systemtask.modelupdate.model.ModelUpdateChannelSummary;
import com.tingyao.ai.newapi.domain.systemtask.modelupdate.model.ModelUpdateNotificationReport;
import com.tingyao.ai.newapi.support.i18n.I18nService;
import com.tingyao.ai.newapi.support.i18n.constant.I18nMessageKeys;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** 按 Go 的展示上限构建模型巡检通知正文。 */
@Component
public class ModelUpdateNotificationContentBuilder {

    private static final int MAX_CHANNEL_DETAILS = 8;
    private static final int MAX_MODEL_DETAILS = 12;
    private static final int MAX_FAILED_CHANNEL_IDS = 10;

    private final I18nService i18nService;

    public ModelUpdateNotificationContentBuilder(I18nService i18nService) {
        this.i18nService = i18nService;
    }

    public String title() {
        return i18nService.translate(I18nMessageKeys.NOTIFICATION_UPSTREAM_MODEL_UPDATE_TITLE);
    }

    /** 先写固定汇总，再按 Go 顺序追加可选明细。 */
    public String build(ChannelUpstreamModelUpdateSummary summary, ModelUpdateNotificationReport report) {
        StringBuilder content = new StringBuilder(i18nService.translate(
                I18nMessageKeys.NOTIFICATION_UPSTREAM_MODEL_UPDATE_SUMMARY,
                Map.of(
                        "Checked", summary.getCheckedChannels(),
                        "Changed", summary.getChangedChannels(),
                        "Added", summary.getDetectedAddModels(),
                        "Removed", summary.getDetectedRemoveModels(),
                        "AutoAdded", summary.getAutoAddedModels(),
                        "Failed", summary.getFailedChannels())));
        appendChannelDetails(content, report.getChannelSummaries());
        appendModelSamples(content, report.getAddModelSamples(),
                I18nMessageKeys.NOTIFICATION_UPSTREAM_MODEL_UPDATE_ADDED_MODELS);
        appendModelSamples(content, report.getRemoveModelSamples(),
                I18nMessageKeys.NOTIFICATION_UPSTREAM_MODEL_UPDATE_REMOVED_MODELS);
        appendFailedChannelIds(content, report.getFailedChannelIds());
        return content.toString();
    }

    private void appendChannelDetails(StringBuilder content, List<ModelUpdateChannelSummary> summaries) {
        if (summaries.isEmpty()) {
            return;
        }
        // 渠道只展示前八项，避免通知正文无限增长。
        int displayCount = Math.min(summaries.size(), MAX_CHANNEL_DETAILS);
        content.append("\n\n").append(i18nService.translate(
                I18nMessageKeys.NOTIFICATION_UPSTREAM_MODEL_UPDATE_CHANNEL_HEADER,
                Map.of("Displayed", displayCount, "Total", summaries.size())));
        for (int index = 0; index < displayCount; index++) {
            ModelUpdateChannelSummary summary = summaries.get(index);
            content.append('\n').append(i18nService.translate(
                    I18nMessageKeys.NOTIFICATION_UPSTREAM_MODEL_UPDATE_CHANNEL_ITEM,
                    Map.of("Name", summary.getChannelName(),
                            "Added", summary.getAddCount(),
                            "Removed", summary.getRemoveCount())));
        }
        appendOmittedCount(content, summaries.size() - displayCount,
                I18nMessageKeys.NOTIFICATION_UPSTREAM_MODEL_UPDATE_CHANNELS_OMITTED);
    }

    private void appendModelSamples(StringBuilder content, List<String> models, String messageKey) {
        if (models.isEmpty()) {
            return;
        }
        // 新增与删除模型分别应用十二项上限。
        int displayCount = Math.min(models.size(), MAX_MODEL_DETAILS);
        List<String> displayedModels = new ArrayList<>(models.subList(0, displayCount));
        content.append("\n\n").append(i18nService.translate(messageKey,
                Map.of("Displayed", displayCount,
                        "Total", models.size(),
                        "Models", String.join(", ", displayedModels))));
        appendOmittedCount(content, models.size() - displayCount,
                I18nMessageKeys.NOTIFICATION_UPSTREAM_MODEL_UPDATE_MODELS_OMITTED);
    }

    private void appendFailedChannelIds(StringBuilder content, List<Integer> failedChannelIds) {
        if (failedChannelIds.isEmpty()) {
            return;
        }
        // 失败渠道 ID 最多展示十项。
        int displayCount = Math.min(failedChannelIds.size(), MAX_FAILED_CHANNEL_IDS);
        List<String> displayedIds = new ArrayList<>();
        for (int index = 0; index < displayCount; index++) {
            displayedIds.add(String.valueOf(failedChannelIds.get(index)));
        }
        content.append("\n\n").append(i18nService.translate(
                I18nMessageKeys.NOTIFICATION_UPSTREAM_MODEL_UPDATE_FAILED_CHANNELS,
                Map.of("Displayed", displayCount,
                        "Total", failedChannelIds.size(),
                        "Ids", String.join(", ", displayedIds))));
        appendOmittedCount(content, failedChannelIds.size() - displayCount,
                I18nMessageKeys.NOTIFICATION_UPSTREAM_MODEL_UPDATE_FAILED_CHANNELS_OMITTED);
    }

    private void appendOmittedCount(StringBuilder content, int omittedCount, String messageKey) {
        // 只有发生截断时才追加省略提示。
        if (omittedCount > 0) {
            content.append(i18nService.translate(messageKey, Map.of("Count", omittedCount)));
        }
    }
}
