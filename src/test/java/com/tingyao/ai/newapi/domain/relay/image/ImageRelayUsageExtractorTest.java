package com.tingyao.ai.newapi.domain.relay.image;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.domain.channel.ChannelConstants;
import com.tingyao.ai.newapi.domain.relay.common.RelayHttpResponse;
import com.tingyao.ai.newapi.domain.relay.image.model.ImageRelayContext;
import com.tingyao.ai.newapi.domain.relay.image.model.ImageRelayUsageSnapshot;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.entity.ChannelEntity;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatusCode;
import static org.assertj.core.api.Assertions.assertThat;

class ImageRelayUsageExtractorTest {

    private final ImageRelayUsageExtractor extractor = new ImageRelayUsageExtractor(new ObjectMapper());

    @Test
    void shouldCharge258TokensForEachUnfilteredImage() {
        ImageRelayUsageSnapshot usageSnapshot = extractor.extract(
                context(ChannelConstants.TYPE_VERTEX_AI),
                response("{\"data\":[{\"b64_json\":\"one\"},{\"b64_json\":\"two\"}]}")
        );

        assertThat(usageSnapshot.getGeneratedImageCount()).isEqualTo(2);
        assertThat(usageSnapshot.getPromptTokens()).isEqualTo(516);
    }

    @Test
    void shouldKeepGoMinimumUsageWhenAllImagesAreFiltered() {
        ImageRelayUsageSnapshot usageSnapshot = extractor.extract(
                context(ChannelConstants.TYPE_VERTEX_AI), response("{\"data\":[]}")
        );

        assertThat(usageSnapshot.getGeneratedImageCount()).isZero();
        assertThat(usageSnapshot.getPromptTokens()).isEqualTo(1);
    }

    @Test
    void shouldNormalizeOpenAiImageUsageAndTokenDetails() {
        ImageRelayUsageSnapshot usageSnapshot = extractor.extract(
                context(ChannelConstants.TYPE_OPENAI),
                response("""
                        {
                          "data":[{"url":"one"},{"url":"two"}],
                          "usage":{
                            "input_tokens":10,
                            "output_tokens":4,
                            "input_tokens_details":{
                              "cached_tokens":2,
                              "cached_creation_tokens":1,
                              "cache_write_tokens":3,
                              "image_tokens":5,
                              "audio_tokens":1
                            }
                          }
                        }
                        """)
        );

        assertThat(usageSnapshot.getGeneratedImageCount()).isEqualTo(2);
        assertThat(usageSnapshot.getPromptTokens()).isEqualTo(10);
        assertThat(usageSnapshot.getCompletionTokens()).isEqualTo(4);
        assertThat(usageSnapshot.getTokenUsage().getTotalTokens()).isEqualTo(14);
        assertThat(usageSnapshot.getTokenUsage().getCachedTokens()).isEqualTo(2);
        assertThat(usageSnapshot.getTokenUsage().getCacheCreationTokens()).isEqualTo(3);
        assertThat(usageSnapshot.getTokenUsage().getImageTokens()).isEqualTo(5);
        assertThat(usageSnapshot.getTokenUsage().getAudioTokens()).isEqualTo(1);
    }

    @Test
    void shouldKeepGoMinimumUsageWhenOpenAiOmitsUsage() {
        ImageRelayUsageSnapshot usageSnapshot = extractor.extract(
                context(ChannelConstants.TYPE_OPENAI), response("{\"data\":[{\"url\":\"one\"}]}")
        );

        assertThat(usageSnapshot.getPromptTokens()).isEqualTo(1);
        assertThat(usageSnapshot.getCompletionTokens()).isZero();
        assertThat(usageSnapshot.getTokenUsage().getTotalTokens()).isEqualTo(1);
    }

    @Test
    void shouldUseOpenAiUsageForAzureImages() {
        ImageRelayUsageSnapshot usageSnapshot = extractor.extract(
                context(ChannelConstants.TYPE_AZURE),
                response("{\"data\":[{\"url\":\"one\"}],\"usage\":{\"input_tokens\":7,\"output_tokens\":2}}")
        );

        assertThat(usageSnapshot.getGeneratedImageCount()).isEqualTo(1);
        assertThat(usageSnapshot.getPromptTokens()).isEqualTo(7);
        assertThat(usageSnapshot.getCompletionTokens()).isEqualTo(2);
    }

    @Test
    void shouldUseOpenAiUsageForVolcEngineImages() {
        ImageRelayUsageSnapshot usageSnapshot = extractor.extract(
                context(ChannelConstants.TYPE_VOLC_ENGINE),
                response("{\"data\":[{\"url\":\"one\"}],\"usage\":{\"input_tokens\":7,\"output_tokens\":2}}")
        );

        assertThat(usageSnapshot.getPromptTokens()).isEqualTo(7);
        assertThat(usageSnapshot.getCompletionTokens()).isEqualTo(2);
    }

    @Test
    void shouldUseMinimumUsageForReplicateImages() {
        ImageRelayUsageSnapshot usageSnapshot = extractor.extract(
                context(ChannelConstants.TYPE_REPLICATE), response("{\"data\":[{\"url\":\"one\"}]}")
        );

        assertThat(usageSnapshot.getGeneratedImageCount()).isEqualTo(1);
        assertThat(usageSnapshot.getPromptTokens()).isEqualTo(1);
    }

    @Test
    void shouldUseMinimumUsageForAliImages() {
        ImageRelayUsageSnapshot usageSnapshot = extractor.extract(
                context(ChannelConstants.TYPE_ALI),
                response("""
                        {
                          "data":[{"url":"one"}],
                          "metadata":{"usage":{"image_count":3}}
                        }
                        """)
        );

        assertThat(usageSnapshot.getGeneratedImageCount()).isEqualTo(3);
        assertThat(usageSnapshot.getPromptTokens()).isEqualTo(1);
    }

    private RelayHttpResponse response(String body) {
        return new RelayHttpResponse(HttpStatusCode.valueOf(200), new HttpHeaders(), body, null);
    }

    private ImageRelayContext context(int channelType) {
        ChannelEntity channel = new ChannelEntity();
        channel.setType(channelType);
        return new ImageRelayContext(null, null, "default", "model", "model", null, channel, "key");
    }
}
