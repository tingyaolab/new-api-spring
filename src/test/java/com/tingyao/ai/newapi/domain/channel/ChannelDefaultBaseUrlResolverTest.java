package com.tingyao.ai.newapi.domain.channel;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ChannelDefaultBaseUrlResolverTest {

    private final ChannelDefaultBaseUrlResolver resolver = new ChannelDefaultBaseUrlResolver();

    @Test
    void resolvesDeepSeekDefaultFromGoChannelBaseUrls() {
        assertThat(resolver.resolve(null, 43)).isEqualTo("https://api.deepseek.com");
    }

    @Test
    void preservesExplicitChannelBaseUrl() {
        assertThat(resolver.resolve(" https://proxy.example.com/v1/ ", 43))
                .isEqualTo("https://proxy.example.com/v1/");
    }

    @Test
    void preservesEmptyGoDefaultForVertexAi() {
        assertThat(resolver.resolve(null, 41)).isEmpty();
    }

    @Test
    void preservesEmptyDefaultWhenChannelTypeIsMissing() {
        assertThat(resolver.resolve(null, null)).isEmpty();
    }

    @Test
    void resolvesDefaultsAcrossGoChannelTypeRanges() {
        assertThat(resolver.resolveDefault(2)).isEqualTo("https://oa.api2d.net");
        assertThat(resolver.resolveDefault(31)).isEqualTo("https://api.lingyiwanwu.com");
        assertThat(resolver.resolveDefault(57)).isEqualTo("https://chatgpt.com");
    }
}
