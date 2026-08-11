package com.tingyao.ai.newapi.domain.relay.log;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class RelayParamOverrideLogMetadataAppenderTest {

    private final RelayParamOverrideLogMetadataAppender appender = new RelayParamOverrideLogMetadataAppender();

    @Test
    void appendsGoCompatibleAuditField() {
        Map<String, Object> other = new LinkedHashMap<>();

        appender.append(other, List.of("set model = gpt-5", "delete messages.0.content"));

        assertThat(other).containsEntry("po", List.of(
                "set model = gpt-5", "delete messages.0.content"));
    }

    @Test
    void omitsEmptyAudit() {
        Map<String, Object> other = new LinkedHashMap<>();

        appender.append(other, List.of());

        assertThat(other).doesNotContainKey("po");
    }
}
