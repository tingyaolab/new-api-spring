package com.tingyao.ai.newapi.domain.ranking;

import com.tingyao.ai.newapi.common.error.I18nBusinessException;
import com.tingyao.ai.newapi.domain.ranking.model.RankingPeriod;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class RankingPeriodTest {

    @Test
    void shouldMatchGoPeriodConfiguration() {
        assertThat(RankingPeriod.parse(null).getId()).isEqualTo("week");
        assertThat(RankingPeriod.parse("today").getBucketSize()).isEqualTo(3_600L);
        assertThat(RankingPeriod.parse("month").getDuration().toDays()).isEqualTo(30);
        assertThat(RankingPeriod.parse("year").getBucketSize()).isEqualTo(604_800L);
    }

    @Test
    void shouldRejectUnknownOrWhitespacePeriod() {
        assertThatThrownBy(() -> RankingPeriod.parse("quarter"))
                .isInstanceOf(I18nBusinessException.class)
                .hasMessage("ranking.period_invalid");
        assertThatThrownBy(() -> RankingPeriod.parse(" "))
                .isInstanceOf(I18nBusinessException.class);
    }
}
