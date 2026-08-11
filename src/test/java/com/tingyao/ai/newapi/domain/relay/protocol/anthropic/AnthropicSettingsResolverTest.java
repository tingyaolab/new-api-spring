package com.tingyao.ai.newapi.domain.relay.protocol.anthropic;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.domain.option.OptionService;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class AnthropicSettingsResolverTest {

    @Test
    void resolvesModelDefaultAndMergesConfiguredHeaderValues() {
        OptionService optionService = mock(OptionService.class);
        when(optionService.getValue("claude.default_max_tokens"))
                .thenReturn(Optional.of("{\"default\":8192,\"claude-sonnet-4\":4096}"));
        when(optionService.getValue("claude.model_headers_settings"))
                .thenReturn(Optional.of("{\"claude-sonnet-4\":{\"anthropic-beta\":[\"feature-a\",\"feature-b\"]}}"));
        AnthropicSettingsResolver resolver = new AnthropicSettingsResolver(optionService, new ObjectMapper());
        HttpHeaders headers = new HttpHeaders();
        headers.add("anthropic-beta", "feature-a,client-feature");

        resolver.appendModelHeaders("claude-sonnet-4", headers);

        assertThat(resolver.resolveDefaultMaxTokens("claude-sonnet-4")).isEqualTo(4096);
        assertThat(resolver.resolveDefaultMaxTokens("unknown-model")).isEqualTo(8192);
        assertThat(headers.getFirst("anthropic-beta")).isEqualTo("feature-a,client-feature,feature-b");
    }
}
