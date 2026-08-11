package com.tingyao.ai.newapi.domain.relay.query.metadata;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.entity.ChannelEntity;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class ChannelModelMetadataResolverTest {

    private final ChannelModelMetadataResolver resolver = new ChannelModelMetadataResolver(new ObjectMapper());

    @Test
    void resolvesGoOwnerNamesAndStandardEndpointTypes() {
        ChannelEntity anthropicChannel = channel(14, null);
        ChannelEntity geminiChannel = channel(24, null);
        ChannelEntity xaiChannel = channel(48, null);

        assertThat(resolver.resolveOwnerName(14)).isEqualTo("claude");
        assertThat(resolver.resolveOwnerName(24)).isEqualTo("google gemini");
        assertThat(resolver.resolveEndpointTypes(anthropicChannel, "claude-sonnet-4"))
                .containsExactly("anthropic", "openai");
        assertThat(resolver.resolveEndpointTypes(geminiChannel, "gemini-2.5-pro"))
                .containsExactly("gemini", "openai");
        assertThat(resolver.resolveEndpointTypes(xaiChannel, "grok-4"))
                .containsExactly("openai", "openai-response");
    }

    @Test
    void appliesResponseOnlyAndImageModelRules() {
        ChannelEntity openAiChannel = channel(1, null);

        assertThat(resolver.resolveEndpointTypes(openAiChannel, "o3-pro-2025-06-10"))
                .containsExactly("openai-response");
        assertThat(resolver.resolveEndpointTypes(openAiChannel, "imagen-4-preview"))
                .containsExactly("image-generation", "openai");
    }

    @Test
    void resolvesAdvancedCustomRoutesByExactAndRegexModels() {
        String settings = """
                {
                  "advanced_custom": {
                    "advanced_routes": [
                      {"incoming_path":"/v1/responses","models":["gpt-5"]},
                      {"incoming_path":"/v1/messages","models":["re:^claude-"]},
                      {"incoming_path":"/v1/embeddings","models":[]}
                    ]
                  }
                }
                """;
        ChannelEntity channelEntity = channel(58, settings);

        assertThat(resolver.resolveEndpointTypes(channelEntity, "gpt-5"))
                .containsExactly("openai-response", "embeddings");
        assertThat(resolver.resolveEndpointTypes(channelEntity, "claude-sonnet-4"))
                .containsExactly("anthropic", "embeddings");
    }

    private ChannelEntity channel(int type, String settings) {
        ChannelEntity channelEntity = new ChannelEntity();
        channelEntity.setType(type);
        channelEntity.setSettings(settings);
        return channelEntity;
    }
}
