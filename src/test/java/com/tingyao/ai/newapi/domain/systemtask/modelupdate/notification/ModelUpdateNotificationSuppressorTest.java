package com.tingyao.ai.newapi.domain.systemtask.modelupdate.notification;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ModelUpdateNotificationSuppressorTest {

    @Test
    void suppressesOnlySameResultSignatureInsideTwentyFourHours() {
        ModelUpdateNotificationSuppressor suppressor = new ModelUpdateNotificationSuppressor();
        long baseTime = 2_000_000L;

        assertThat(suppressor.shouldNotify(baseTime, 6, 0)).isTrue();
        assertThat(suppressor.shouldNotify(baseTime + 3_600L, 6, 0)).isFalse();
        assertThat(suppressor.shouldNotify(baseTime + 3_600L, 7, 0)).isTrue();
        assertThat(suppressor.shouldNotify(baseTime + 7_200L, 7, 0)).isFalse();
        assertThat(suppressor.shouldNotify(baseTime + 8_000L, 0, 3)).isTrue();
        assertThat(suppressor.shouldNotify(baseTime + 9_000L, 0, 3)).isFalse();
        assertThat(suppressor.shouldNotify(baseTime + 10_000L, 0, 4)).isTrue();
        assertThat(suppressor.shouldNotify(baseTime + 90_000L, 7, 0)).isTrue();
        assertThat(suppressor.shouldNotify(baseTime + 90_001L, 0, 0)).isTrue();
    }
}
