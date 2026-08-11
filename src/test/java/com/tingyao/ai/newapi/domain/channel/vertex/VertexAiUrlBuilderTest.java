package com.tingyao.ai.newapi.domain.channel.vertex;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.domain.channel.ChannelConstants;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.entity.ChannelEntity;
import java.util.Map;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class VertexAiUrlBuilderTest {

    private final VertexAiSettingsResolver settingsResolver = new VertexAiSettingsResolver(new ObjectMapper());
    private final VertexAiUrlBuilder urlBuilder = new VertexAiUrlBuilder(settingsResolver);

    @Test
    void buildGeminiGenerateContentUrlUsesApiKeyAndDefaultRegion() {
        ChannelEntity channelEntity = vertexApiKeyChannel();
        channelEntity.setOther("{\"default\":\"us-central1\"}");

        String url = urlBuilder.buildGeminiGenerateContentUrl(
                channelEntity,
                "gemini-2.5-flash",
                false,
                "vertex-key"
        );

        assertThat(url).isEqualTo("https://us-central1-aiplatform.googleapis.com/v1"
                + "/publishers/google/models/gemini-2.5-flash:generateContent?key=vertex-key");
    }

    @Test
    void buildGeminiGenerateContentUrlUsesModelSpecificRegionForStream() {
        ChannelEntity channelEntity = vertexApiKeyChannel();
        channelEntity.setOther("{\"default\":\"us-central1\",\"gemini-2.5-flash\":\"europe-west1\"}");

        String url = urlBuilder.buildGeminiGenerateContentUrl(
                channelEntity,
                "gemini-2.5-flash",
                true,
                "vertex-key"
        );

        assertThat(url).isEqualTo("https://europe-west1-aiplatform.googleapis.com/v1"
                + "/publishers/google/models/gemini-2.5-flash:streamGenerateContent?alt=sse&key=vertex-key");
    }

    @Test
    void buildGeminiGenerateContentUrlUsesServiceAccountProjectPath() {
        ChannelEntity channelEntity = vertexApiKeyChannel();
        channelEntity.setSettings("{\"vertex_key_type\":\"json\"}");

        String url = urlBuilder.buildGeminiGenerateContentUrlWithServiceAccount(
                channelEntity,
                "gemini-2.5-flash",
                false,
                "vertex-project"
        );

        assertThat(url).isEqualTo("https://us-central1-aiplatform.googleapis.com/v1"
                + "/projects/vertex-project/locations/us-central1"
                + "/publishers/google/models/gemini-2.5-flash:generateContent");
    }

    @Test
    void buildImagenPredictUrlUsesApiKeyAndPredictAction() {
        ChannelEntity channelEntity = vertexApiKeyChannel();

        String url = urlBuilder.buildImagenPredictUrl(channelEntity, "imagen-3.0-generate-002", "vertex-key");

        assertThat(url).isEqualTo("https://us-central1-aiplatform.googleapis.com/v1"
                + "/publishers/google/models/imagen-3.0-generate-002:predict?key=vertex-key");
    }

    @Test
    void buildImagenPredictUrlUsesServiceAccountProjectPath() {
        ChannelEntity channelEntity = vertexApiKeyChannel();
        channelEntity.setSettings("{\"vertex_key_type\":\"json\"}");

        String url = urlBuilder.buildImagenPredictUrlWithServiceAccount(
                channelEntity, "imagen-3.0-generate-002", "vertex-project"
        );

        assertThat(url).isEqualTo("https://us-central1-aiplatform.googleapis.com/v1"
                + "/projects/vertex-project/locations/us-central1"
                + "/publishers/google/models/imagen-3.0-generate-002:predict");
    }

    @Test
    void buildGeminiStreamUrlDoesNotDuplicateVersionWhenBaseUrlAlreadyContainsVersion() {
        ChannelEntity channelEntity = vertexApiKeyChannel();
        channelEntity.setBaseUrl("https://private-aiplatform.example.com/v1/");
        channelEntity.setSettings("{\"vertex_key_type\":\"json\"}");

        String url = urlBuilder.buildGeminiGenerateContentUrlWithServiceAccount(
                channelEntity,
                "gemini-2.5-flash",
                true,
                "vertex-project"
        );

        assertThat(url).isEqualTo("https://private-aiplatform.example.com/v1"
                + "/projects/vertex-project/locations/us-central1"
                + "/publishers/google/models/gemini-2.5-flash:streamGenerateContent?alt=sse");
    }

    @Test
    void buildGeminiGenerateContentUrlRejectsNonGeminiModeUntilImplemented() {
        ChannelEntity channelEntity = vertexApiKeyChannel();

        assertThatThrownBy(() -> urlBuilder.buildGeminiGenerateContentUrl(
                channelEntity,
                "claude-3-5-sonnet-20241022",
                false,
                "vertex-key"
        ))
                .isInstanceOf(BusinessException.class)
                .hasMessage("Vertex AI non-Gemini mode is not implemented yet");
    }

    @Test
    void buildClaudeRawPredictUrlUsesMappedModelAndApiKey() {
        ChannelEntity channelEntity = vertexApiKeyChannel();

        String url = urlBuilder.buildClaudeRawPredictUrl(
                channelEntity,
                "claude-3-5-sonnet-20241022",
                true,
                "vertex-key"
        );

        assertThat(url).isEqualTo("https://us-central1-aiplatform.googleapis.com/v1"
                + "/publishers/anthropic/models/claude-3-5-sonnet-v2@20241022:streamRawPredict?alt=sse&key=vertex-key");
    }

    @Test
    void buildClaudeRawPredictUrlUsesServiceAccountProjectPath() {
        ChannelEntity channelEntity = vertexApiKeyChannel();
        channelEntity.setSettings("{\"vertex_key_type\":\"json\"}");

        String url = urlBuilder.buildClaudeRawPredictUrlWithServiceAccount(
                channelEntity,
                "claude-3-7-sonnet-20250219",
                false,
                "vertex-project"
        );

        assertThat(url).isEqualTo("https://us-central1-aiplatform.googleapis.com/v1"
                + "/projects/vertex-project/locations/us-central1"
                + "/publishers/anthropic/models/claude-3-7-sonnet@20250219:rawPredict");
    }

    @Test
    void buildClaudeRawPredictUrlUsesCompleteGoModelAliases() {
        Map<String, String> aliases = Map.ofEntries(
                Map.entry("claude-3-sonnet-20240229", "claude-3-sonnet@20240229"),
                Map.entry("claude-3-opus-20240229", "claude-3-opus@20240229"),
                Map.entry("claude-3-haiku-20240307", "claude-3-haiku@20240307"),
                Map.entry("claude-3-5-sonnet-20240620", "claude-3-5-sonnet@20240620"),
                Map.entry("claude-opus-4-1-20250805", "claude-opus-4-1@20250805"),
                Map.entry("claude-sonnet-4-5-20250929", "claude-sonnet-4-5@20250929"),
                Map.entry("claude-haiku-4-5-20251001", "claude-haiku-4-5@20251001"),
                Map.entry("claude-opus-4-5-20251101", "claude-opus-4-5@20251101"),
                Map.entry("claude-opus-4-6", "claude-opus-4-6"),
                Map.entry("claude-opus-4-7", "claude-opus-4-7"),
                Map.entry("claude-opus-4-8", "claude-opus-4-8")
        );

        aliases.forEach((modelName, expectedModelName) -> {
            String url = urlBuilder.buildClaudeRawPredictUrl(
                    vertexApiKeyChannel(), modelName, false, "vertex-key");
            assertThat(url).contains("/models/" + expectedModelName + ":rawPredict?key=vertex-key");
        });
    }

    @Test
    void buildClaudeRawPredictUrlDoesNotMapAliasMissingFromGoSource() {
        String url = urlBuilder.buildClaudeRawPredictUrl(
                vertexApiKeyChannel(), "claude-3-5-haiku-20241022", false, "vertex-key");

        assertThat(url).contains("/models/claude-3-5-haiku-20241022:rawPredict?key=vertex-key");
    }

    @Test
    void buildOpenSourceChatCompletionsUrlUsesServiceAccountAndV1Beta1() {
        ChannelEntity channelEntity = vertexApiKeyChannel();
        channelEntity.setSettings("{\"vertex_key_type\":\"json\"}");

        String url = urlBuilder.buildOpenSourceChatCompletionsUrlWithServiceAccount(
                channelEntity,
                "meta/llama-3.1-405b-instruct-maas",
                "vertex-project"
        );

        assertThat(url).isEqualTo("https://us-central1-aiplatform.googleapis.com/v1beta1"
                + "/projects/vertex-project/locations/us-central1"
                + "/endpoints/openapi/chat/completions");
    }

    @Test
    void buildOpenSourceChatCompletionsUrlRejectsApiKeyMode() {
        ChannelEntity channelEntity = vertexApiKeyChannel();

        assertThatThrownBy(() -> urlBuilder.buildOpenSourceChatCompletionsUrlWithServiceAccount(
                channelEntity,
                "llama-3.1-405b-instruct-maas",
                "vertex-project"
        ))
                .isInstanceOf(BusinessException.class)
                .hasMessage("Vertex AI OpenSource mode does not support API key authentication");
    }

    private ChannelEntity vertexApiKeyChannel() {
        ChannelEntity channelEntity = new ChannelEntity();
        channelEntity.setType(ChannelConstants.TYPE_VERTEX_AI);
        channelEntity.setBaseUrl("");
        channelEntity.setSettings("{\"vertex_key_type\":\"api_key\"}");
        channelEntity.setOther("us-central1");
        return channelEntity;
    }
}
