package com.tingyao.ai.newapi.domain.systemtask.modelupdate.notification;

import com.tingyao.ai.newapi.domain.channel.upstream.ChannelUpstreamModelUpdateSummary;
import com.tingyao.ai.newapi.domain.systemtask.modelupdate.model.ModelUpdateNotificationReport;
import com.tingyao.ai.newapi.support.i18n.I18nService;
import com.tingyao.ai.newapi.support.i18n.UserLanguageResolver;
import com.tingyao.ai.newapi.support.i18n.config.I18nConfig;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Locale;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ModelUpdateNotificationContentBuilderTest {

    @Test
    void buildsGoCompatibleDetailsAndOmissionMarkers() {
        UserLanguageResolver languageResolver = mock(UserLanguageResolver.class);
        when(languageResolver.resolveCurrentLocale()).thenReturn(Locale.SIMPLIFIED_CHINESE);
        I18nService i18nService = new I18nService(new I18nConfig().messageSource(), languageResolver);
        ModelUpdateNotificationContentBuilder builder = new ModelUpdateNotificationContentBuilder(i18nService);
        ChannelUpstreamModelUpdateSummary summary = summary(24, 12, 56, 21, 9, 12);
        ModelUpdateNotificationReport report = new ModelUpdateNotificationReport();
        for (int index = 0; index < 12; index++) {
            report.recordChange("channel-" + index, List.of("model-" + index),
                    List.of("old-" + index), index);
            report.recordFailure(index + 1);
        }
        report.recordChange("overflow", List.of("model-12"), List.of(), 0);

        String content = builder.build(summary, report);

        assertThat(builder.title()).isEqualTo("上游模型巡检通知");
        assertThat(content)
                .contains("检测渠道 24 个")
                .contains("其余 5 个渠道已省略")
                .contains("其余 1 个已省略")
                .contains("失败渠道 ID（展示 10/12）")
                .contains("其余 2 个已省略");

        when(languageResolver.resolveCurrentLocale()).thenReturn(Locale.ENGLISH);
        assertThat(builder.title()).isEqualTo("Upstream model inspection notification");
        when(languageResolver.resolveCurrentLocale()).thenReturn(Locale.TRADITIONAL_CHINESE);
        assertThat(builder.title()).isEqualTo("上游模型巡檢通知");
    }

    private ChannelUpstreamModelUpdateSummary summary(int checked,
                                                       int changed,
                                                       int added,
                                                       int removed,
                                                       int autoAdded,
                                                       int failed) {
        ChannelUpstreamModelUpdateSummary summary = new ChannelUpstreamModelUpdateSummary();
        repeat(checked, summary::increaseCheckedChannels);
        repeat(changed, summary::increaseChangedChannels);
        summary.addDetectedAddModels(added);
        summary.addDetectedRemoveModels(removed);
        summary.addAutoAddedModels(autoAdded);
        repeat(failed, summary::increaseFailedChannels);
        return summary;
    }

    private void repeat(int count, Runnable action) {
        for (int index = 0; index < count; index++) {
            action.run();
        }
    }
}
