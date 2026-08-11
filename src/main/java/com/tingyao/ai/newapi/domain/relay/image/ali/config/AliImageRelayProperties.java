package com.tingyao.ai.newapi.domain.relay.image.ali.config;

import java.util.ArrayList;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/** Ali 图片同步模型与轮询参数。 */
@Component
@ConfigurationProperties(prefix = "newapi.image.ali")
public class AliImageRelayProperties {

    /** 同步图片模型匹配片段，对齐 Go 的 Qwen 设置默认值。 */
    private List<String> syncModelPatterns = new ArrayList<>(List.of(
            "z-image", "qwen-image", "wan2.6", "wan2.7", "qwen-image-edit",
            "qwen-image-edit-max", "qwen-image-edit-max-2026-01-16",
            "qwen-image-edit-plus", "qwen-image-edit-plus-2025-12-15",
            "qwen-image-edit-plus-2025-10-30"
    ));

    /** 首次查询异步任务前等待毫秒数，默认 5 秒。 */
    private long initialPollDelayMillis = 5_000L;

    /** 后续任务查询间隔毫秒数，默认 10 秒。 */
    private long pollIntervalMillis = 10_000L;

    /** 最大任务查询次数，默认 20 次。 */
    private int maxPollAttempts = 20;

    public List<String> getSyncModelPatterns() {
        return syncModelPatterns;
    }

    public void setSyncModelPatterns(List<String> syncModelPatterns) {
        this.syncModelPatterns = syncModelPatterns;
    }

    public long getInitialPollDelayMillis() {
        return initialPollDelayMillis;
    }

    public void setInitialPollDelayMillis(long initialPollDelayMillis) {
        this.initialPollDelayMillis = initialPollDelayMillis;
    }

    public long getPollIntervalMillis() {
        return pollIntervalMillis;
    }

    public void setPollIntervalMillis(long pollIntervalMillis) {
        this.pollIntervalMillis = pollIntervalMillis;
    }

    public int getMaxPollAttempts() {
        return maxPollAttempts;
    }

    public void setMaxPollAttempts(int maxPollAttempts) {
        this.maxPollAttempts = maxPollAttempts;
    }
}
