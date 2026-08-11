package com.tingyao.ai.newapi.domain.channel.test;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.domain.channel.ChannelConstants;
import com.tingyao.ai.newapi.domain.channel.test.model.ChannelTestPreparedRequest;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.entity.ChannelEntity;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ChannelTestRequestFactoryTest {

    private final ChannelTestRequestFactory factory = new ChannelTestRequestFactory(new ObjectMapper());

    @Test
    void prepareUsesExplicitEmbeddingsEndpointForOpenAiChannel() {
        ChannelTestPreparedRequest request = factory.prepare(
                channel(ChannelConstants.TYPE_OPENAI), "text-embedding-3-small", "embeddings", false, "sk-test");

        assertThat(request.getUri().getPath()).isEqualTo("/v1/embeddings");
        assertThat(request.getHeaders()).containsEntry("Authorization", "Bearer sk-test");
        assertThat(request.getBody()).contains("\"input\":[\"hello world\"]");
    }

    @Test
    void prepareBuildsAnthropicNativeRequest() {
        ChannelTestPreparedRequest request = factory.prepare(
                channel(ChannelConstants.TYPE_ANTHROPIC), "claude-sonnet-4", "anthropic", true, "sk-ant");

        assertThat(request.getUri().getPath()).isEqualTo("/v1/messages");
        assertThat(request.getHeaders())
                .containsEntry("x-api-key", "sk-ant")
                .containsEntry("anthropic-version", "2023-06-01");
        assertThat(request.getBody()).contains("\"stream\":true", "\"max_tokens\":16");
    }

    @Test
    void prepareBuildsGeminiNativeRequest() {
        ChannelTestPreparedRequest request = factory.prepare(
                channel(ChannelConstants.TYPE_GEMINI), "gemini-2.5-flash", "gemini", true, "sk-gemini");

        assertThat(request.getUri().getPath())
                .isEqualTo("/v1beta/models/gemini-2.5-flash:streamGenerateContent");
        assertThat(request.getUri().getQuery()).isEqualTo("alt=sse");
        assertThat(request.getHeaders()).containsEntry("x-goog-api-key", "sk-gemini");
        assertThat(request.getBody()).contains("\"contents\"", "\"maxOutputTokens\":3000");
    }

    @Test
    void prepareUsesGoDefaultMaxTokensForGeminiOpenAiTest() {
        ChannelTestPreparedRequest request = factory.prepare(
                channel(ChannelConstants.TYPE_GEMINI), "gemini-2.5-flash", "openai", false, "sk-gemini");

        assertThat(request.getBody()).contains("\"maxOutputTokens\":16");
    }

    @Test
    void prepareUsesGeminiEndpointMaxTokensAfterAnthropicConversion() {
        ChannelTestPreparedRequest request = factory.prepare(
                channel(ChannelConstants.TYPE_ANTHROPIC), "claude-sonnet-4", "gemini", false, "sk-ant");

        assertThat(request.getBody()).contains("\"max_tokens\":3000");
    }

    @Test
    void prepareConvertsGeminiEmbeddingsToNativeBatchRequest() {
        ChannelTestPreparedRequest request = factory.prepare(
                channel(ChannelConstants.TYPE_GEMINI), "gemini-embedding-001", "embeddings", false, "sk-gemini");

        assertThat(request.getUri().getPath())
                .isEqualTo("/v1beta/models/gemini-embedding-001:batchEmbedContents");
        assertThat(request.getBody()).contains(
                "\"requests\"",
                "\"model\":\"models/gemini-embedding-001\"",
                "\"text\":\"hello world\"");
    }

    @Test
    void prepareBuildsCodexResponsesRequest() {
        String credential = "{\"access_token\":\"access\",\"account_id\":\"account\"}";
        ChannelTestPreparedRequest request = factory.prepare(
                channel(ChannelConstants.TYPE_CODEX), "gpt-5-codex", null, true, credential);

        assertThat(request.getUri().getPath()).isEqualTo("/backend-api/codex/responses");
        assertThat(request.getHeaders())
                .containsEntry("Authorization", "Bearer access")
                .containsEntry("chatgpt-account-id", "account");
        assertThat(request.getBody()).contains("\"store\":false", "\"instructions\":\"\"");
    }

    @Test
    void prepareOmitsStreamFieldForCodexCompactRequest() {
        String credential = "{\"access_token\":\"access\",\"account_id\":\"account\"}";
        ChannelTestPreparedRequest request = factory.prepare(
                channel(ChannelConstants.TYPE_CODEX), "gpt-5-codex-openai-compact", null, true, credential);

        assertThat(request.getUri().getPath()).isEqualTo("/backend-api/codex/responses/compact");
        assertThat(request.getBody()).doesNotContain("\"stream\"");
    }

    @Test
    void prepareKeepsUnknownAudioEndpointOnGoChatFallback() {
        ChannelTestPreparedRequest request = factory.prepare(
                channel(ChannelConstants.TYPE_OPENAI), "whisper-1", "openai-audio", false, "sk-test");

        assertThat(request.getUri().getPath()).isEqualTo("/v1/chat/completions");
        assertThat(request.getBody()).contains("\"messages\"", "\"content\":\"hi\"");
    }

    private ChannelEntity channel(int type) {
        ChannelEntity channel = new ChannelEntity();
        channel.setId(1);
        channel.setType(type);
        channel.setBaseUrl("https://example.com/");
        return channel;
    }
}
