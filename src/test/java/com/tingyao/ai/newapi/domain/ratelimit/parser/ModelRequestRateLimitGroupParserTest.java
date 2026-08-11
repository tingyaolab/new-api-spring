package com.tingyao.ai.newapi.domain.ratelimit.parser;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.domain.ratelimit.exception.ModelRequestRateLimitGroupParseException;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ModelRequestRateLimitGroupParserTest {

    private final ModelRequestRateLimitGroupParser parser = new ModelRequestRateLimitGroupParser(new ObjectMapper());

    @Test
    void acceptsNullAndExtraArrayElementsAsGoDecoderDoes() throws Exception {
        assertThat(parser.parse("null")).isEmpty();

        assertThat(parser.parse("{\"vip\":[10,20,30]}").get("vip").getTotalMaxCount()).isEqualTo(10);
        assertThat(parser.parse("{\"vip\":[10,20,30]}").get("vip").getSuccessMaxCount()).isEqualTo(20);
    }

    @Test
    void rejectsShortArrayBecauseGoPadsMissingSuccessLimitWithZero() {
        assertThatThrownBy(() -> parser.parse("{\"vip\":[10]}"))
                .isInstanceOf(ModelRequestRateLimitGroupParseException.class)
                .hasFieldOrPropertyWithValue("group", "vip")
                .hasFieldOrPropertyWithValue("totalCount", 10L)
                .hasFieldOrPropertyWithValue("successCount", 0L);
    }

    @Test
    void rejectsLimitBeyondGoInt32BusinessBoundary() {
        assertThatThrownBy(() -> parser.parse("{\"vip\":[2147483648,1]}"))
                .isInstanceOf(ModelRequestRateLimitGroupParseException.class)
                .hasFieldOrPropertyWithValue("group", "vip");
    }
}
