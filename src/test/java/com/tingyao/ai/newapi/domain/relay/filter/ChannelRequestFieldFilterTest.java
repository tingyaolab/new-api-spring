package com.tingyao.ai.newapi.domain.relay.filter;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.entity.ChannelEntity;
import org.junit.jupiter.api.Test;

class ChannelRequestFieldFilterTest {

    private final ObjectMapper objectMapper = new ObjectMapper();
    private final ChannelRequestFieldFilter filter = new ChannelRequestFieldFilter(objectMapper);

    @Test
    void removesDefaultDisabledFieldsAndRetainsExplicitlyAllowedFields() throws Exception {
        ChannelEntity channel = new ChannelEntity();
        channel.setOther("{\"allow_inference_geo\":true,\"disable_store\":true}");
        JsonNode request = objectMapper.readTree("""
                {"service_tier":"fast","inference_geo":"eu","speed":"fast","store":true,
                 "safety_identifier":"user","stream_options":{"include_obfuscation":false,"include_usage":true}}
                """);

        JsonNode result = filter.filter(channel, request);

        assertThat(result.has("service_tier")).isFalse();
        assertThat(result.path("inference_geo").asText()).isEqualTo("eu");
        assertThat(result.has("speed")).isFalse();
        assertThat(result.has("store")).isFalse();
        assertThat(result.has("safety_identifier")).isFalse();
        assertThat(result.path("stream_options").has("include_obfuscation")).isFalse();
        assertThat(result.path("stream_options").path("include_usage").asBoolean()).isTrue();
    }

    @Test
    void keepsRequestUntouchedWhenChannelBodyPassThroughIsEnabled() throws Exception {
        ChannelEntity channel = new ChannelEntity();
        channel.setSetting("{\"pass_through_body_enabled\":true}");
        JsonNode request = objectMapper.readTree("{\"service_tier\":\"fast\"}");

        assertThat(filter.filter(channel, request).path("service_tier").asText()).isEqualTo("fast");
    }
}
