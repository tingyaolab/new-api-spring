package com.tingyao.ai.newapi.domain.relay.override;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.common.error.BusinessException;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class HeaderOverrideEngineTest {

    private final HeaderOverrideEngine engine = new HeaderOverrideEngine(new ObjectMapper());

    @Test
    void shouldApplyPassthroughThenAllowExplicitAuthenticationOverride() {
        Map<String, String> headers = engine.resolve(
                """
                {
                  "*":"ignored",
                  "Authorization":"Bearer override",
                  "X-Key":"{api_key}",
                  "X-Client":"{client_header:X-Trace}"
                }
                """,
                Map.of("X-Runtime", "runtime"),
                Map.of("X-Trace", "trace", "Authorization", "Bearer client", "Cookie", "secret"),
                "channel-key",
                false
        );

        assertThat(headers).containsEntry("x-runtime", "runtime");
        assertThat(headers).containsEntry("x-trace", "trace").containsEntry("x-client", "trace");
        assertThat(headers).containsEntry("authorization", "Bearer override").containsEntry("x-key", "channel-key");
        assertThat(headers).doesNotContainKeys("cookie");
    }

    @Test
    void shouldRejectNonStringExplicitHeaderValue() {
        assertThatThrownBy(() -> engine.resolve("{\"X-Test\":1}", Map.of(), Map.of(), "key", false))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("header value must be a string");
    }

    @Test
    void shouldSkipClientHeaderPlaceholderForChannelTest() {
        Map<String, String> headers = engine.resolve(
                "{\"X-Client\":\"{client_header:X-Trace}\"}",
                Map.of(),
                Map.of("X-Trace", "trace"),
                "key",
                true
        );

        assertThat(headers).isEmpty();
    }
}
