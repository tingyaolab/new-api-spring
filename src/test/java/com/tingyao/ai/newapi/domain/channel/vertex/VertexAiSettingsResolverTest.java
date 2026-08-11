package com.tingyao.ai.newapi.domain.channel.vertex;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.domain.channel.ChannelConstants;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.entity.ChannelEntity;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;

class VertexAiSettingsResolverTest {

    private final VertexAiSettingsResolver settingsResolver = new VertexAiSettingsResolver(new ObjectMapper());

    @Test
    void shouldResolveRequestModeByGoRules() {
        assertThat(settingsResolver.resolveRequestMode("claude-3-5-sonnet-20241022"))
                .isEqualTo(VertexAiRequestMode.CLAUDE);
        assertThat(settingsResolver.resolveRequestMode("meta/llama-3.1-405b-instruct"))
                .isEqualTo(VertexAiRequestMode.OPEN_SOURCE);
        assertThat(settingsResolver.resolveRequestMode("model-maas"))
                .isEqualTo(VertexAiRequestMode.OPEN_SOURCE);
        assertThat(settingsResolver.resolveRequestMode("gemini-2.5-flash"))
                .isEqualTo(VertexAiRequestMode.GEMINI);
    }

    @Test
    void shouldResolveKeyTypeAndModelSpecificRegion() {
        ChannelEntity channelEntity = vertexChannel();
        channelEntity.setSettings("{\"vertex_key_type\":\"api_key\"}");
        channelEntity.setOther("{\"default\":\"us-central1\",\"gemini-2.5-flash\":\"europe-west1\"}");

        VertexAiChannelSettings settings = settingsResolver.resolve(channelEntity, "gemini-2.5-flash");

        assertThat(settings.isApiKeyMode()).isTrue();
        assertThat(settings.getRegion()).isEqualTo("europe-west1");
    }

    @Test
    void shouldDefaultToJsonKeyTypeAndGlobalRegion() {
        VertexAiChannelSettings settings = settingsResolver.resolve(vertexChannel(), "gemini-2.5-flash");

        assertThat(settings.getKeyType()).isEqualTo(VertexAiConstants.KEY_TYPE_JSON);
        assertThat(settings.getRegion()).isEqualTo("global");
    }

    private ChannelEntity vertexChannel() {
        ChannelEntity channelEntity = new ChannelEntity();
        channelEntity.setType(ChannelConstants.TYPE_VERTEX_AI);
        return channelEntity;
    }
}
