package com.tingyao.ai.newapi.domain.log;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.infrastructure.persistence.log.entity.LogEntity;
import com.tingyao.ai.newapi.web.dto.log.UsageLogView;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class UsageLogViewConverterTest {

    @Test
    void toUserViewRemovesAdminOnlyFields() {
        UsageLogViewConverter converter = new UsageLogViewConverter(new ObjectMapper());
        LogEntity logEntity = new LogEntity();
        logEntity.setId(1);
        logEntity.setChannelName("secret-channel");
        logEntity.setOther("""
                {"admin_info":{"x":1},"audit_info":{"y":2},"stream_status":{"z":3},"op":{"action":"login"}}
                """);

        UsageLogView view = converter.toUserView(logEntity);

        assertThat(view.getChannelName()).isEmpty();
        assertThat(view.getOther()).doesNotContain("admin_info", "audit_info", "stream_status");
        assertThat(view.getOther()).contains("\"op\"");
    }

    @Test
    void toAdminViewKeepsChannelNameAndOtherPayload() {
        UsageLogViewConverter converter = new UsageLogViewConverter(new ObjectMapper());
        LogEntity logEntity = new LogEntity();
        logEntity.setId(1);
        logEntity.setChannelName("ops-channel");
        logEntity.setOther("{\"admin_info\":{\"x\":1}}");

        UsageLogView view = converter.toAdminView(logEntity);

        assertThat(view.getChannelName()).isEqualTo("ops-channel");
        assertThat(view.getOther()).contains("admin_info");
    }
}
