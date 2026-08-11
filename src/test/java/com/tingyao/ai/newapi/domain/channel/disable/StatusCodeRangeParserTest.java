package com.tingyao.ai.newapi.domain.channel.disable;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class StatusCodeRangeParserTest {

    @Test
    void parseNullOrBlankReturnsEmpty() {
        assertThat(StatusCodeRangeParser.parse(null)).isEmpty();
        assertThat(StatusCodeRangeParser.parse("   ")).isEmpty();
    }

    @Test
    void parseSingleCodeAndRangeSupportsChineseComma() {
        List<StatusCodeRangeParser.StatusCodeRange> ranges = StatusCodeRangeParser.parse("401，500-503");
        assertThat(ranges).hasSize(2);
        assertThat(ranges.get(0).start()).isEqualTo(401);
        assertThat(ranges.get(0).end()).isEqualTo(401);
        assertThat(ranges.get(1).start()).isEqualTo(500);
        assertThat(ranges.get(1).end()).isEqualTo(503);
    }

    @Test
    void parseMergesAdjacentRanges() {
        List<StatusCodeRangeParser.StatusCodeRange> ranges = StatusCodeRangeParser.parse("500-501,502-503");
        assertThat(ranges).hasSize(1);
        assertThat(ranges.getFirst().start()).isEqualTo(500);
        assertThat(ranges.getFirst().end()).isEqualTo(503);
    }

    @Test
    void parseRejectsAllInvalidTokensLikeGo() {
        assertThatThrownBy(() -> StatusCodeRangeParser.parse("abc,99,700,401"))
                .isInstanceOf(StatusCodeRangeParseException.class)
                .hasMessage("invalid http status code rules: abc, 99, 700");
    }

    @Test
    void matchesReturnsExpectedResults() {
        List<StatusCodeRangeParser.StatusCodeRange> ranges = StatusCodeRangeParser.parse("401,500-503");
        assertThat(StatusCodeRangeParser.matches(ranges, 401)).isTrue();
        assertThat(StatusCodeRangeParser.matches(ranges, 500)).isTrue();
        assertThat(StatusCodeRangeParser.matches(ranges, 503)).isTrue();
        assertThat(StatusCodeRangeParser.matches(ranges, 402)).isFalse();
        assertThat(StatusCodeRangeParser.matches(ranges, 504)).isFalse();
        assertThat(StatusCodeRangeParser.matches(ranges, 99)).isFalse();
    }
}
