package com.tingyao.ai.newapi.domain.channel;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.stream.Stream;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

/** 固定 Phase 1～6 共享渠道类型与 Go 常量的契约。 */
class ChannelConstantsTest {

    @ParameterizedTest(name = "{0}={1}")
    @MethodSource("channelTypes")
    void matchesGoChannelType(String channelName, int expectedType, int actualType) {
        assertThat(actualType).as(channelName).isEqualTo(expectedType);
    }

    private static Stream<Arguments> channelTypes() {
        return Stream.of(
                Arguments.of("OpenAI", 1, ChannelConstants.TYPE_OPENAI),
                Arguments.of("Azure", 3, ChannelConstants.TYPE_AZURE),
                Arguments.of("Ollama", 4, ChannelConstants.TYPE_OLLAMA),
                Arguments.of("Custom", 8, ChannelConstants.TYPE_CUSTOM),
                Arguments.of("Anthropic", 14, ChannelConstants.TYPE_ANTHROPIC),
                Arguments.of("Ali", 17, ChannelConstants.TYPE_ALI),
                Arguments.of("OpenRouter", 20, ChannelConstants.TYPE_OPEN_ROUTER),
                Arguments.of("Gemini", 24, ChannelConstants.TYPE_GEMINI),
                Arguments.of("AWS", 33, ChannelConstants.TYPE_AWS),
                Arguments.of("Jina", 38, ChannelConstants.TYPE_JINA),
                Arguments.of("Vertex AI", 41, ChannelConstants.TYPE_VERTEX_AI),
                Arguments.of("VolcEngine", 45, ChannelConstants.TYPE_VOLC_ENGINE),
                Arguments.of("xAI", 48, ChannelConstants.TYPE_XAI),
                Arguments.of("Sora", 55, ChannelConstants.TYPE_SORA),
                Arguments.of("Replicate", 56, ChannelConstants.TYPE_REPLICATE),
                Arguments.of("Codex", 57, ChannelConstants.TYPE_CODEX),
                Arguments.of("Advanced Custom", 58, ChannelConstants.TYPE_ADVANCED_CUSTOM)
        );
    }
}
