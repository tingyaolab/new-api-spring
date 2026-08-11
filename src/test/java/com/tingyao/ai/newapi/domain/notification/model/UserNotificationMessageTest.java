package com.tingyao.ai.newapi.domain.notification.model;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class UserNotificationMessageTest {

    @Test
    void shouldKeepAnImmutableSnapshotOfTemplateValues() {
        List<Object> sourceValues = new ArrayList<>();
        sourceValues.add("first");
        sourceValues.add(null);

        UserNotificationMessage message = new UserNotificationMessage(
                7, "quota_exceed", "Quota", "Remaining {{value}}", sourceValues);
        sourceValues.set(0, "changed");

        assertThat(message.getValues()).containsExactly("first", null);
    }
}
