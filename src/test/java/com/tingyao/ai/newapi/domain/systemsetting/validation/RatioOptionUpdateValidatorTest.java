package com.tingyao.ai.newapi.domain.systemsetting.validation;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.domain.option.constant.RatioOptionKeys;
import com.tingyao.ai.newapi.domain.systemsetting.OptionUpdateResult;
import com.tingyao.ai.newapi.support.i18n.constant.I18nMessageKeys;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.Optional;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

class RatioOptionUpdateValidatorTest {

    private final RatioOptionUpdateValidator validator = new RatioOptionUpdateValidator(new ObjectMapper());

    @Test
    void acceptsNonNegativeGroupRatioObject() {
        Optional<OptionUpdateResult> result = validator.validate(RatioOptionKeys.GROUP_RATIO,
                "{\"default\":1,\"free\":0}");

        assertThat(result).isEmpty();
    }

    @Test
    void rejectsNegativeGroupRatioBeforePersistence() {
        Optional<OptionUpdateResult> result = validator.validate(RatioOptionKeys.GROUP_RATIO,
                "{\"default\":-0.1}");

        assertThat(result).hasValueSatisfying(validation ->
                {
                    assertThat(validation.getMessageKey()).isEqualTo(I18nMessageKeys.OPTION_GROUP_RATIO_INVALID);
                    assertThat(validation.getParameters()).containsEntry("Group", "default");
                });
    }

    @ParameterizedTest
    @MethodSource("validatedRatioKeys")
    void rejectsNonObjectRatioConfiguration(String key, String messageKey) {
        Optional<OptionUpdateResult> result = validator.validate(key, "[]");

        assertThat(result).hasValueSatisfying(validation ->
                assertThat(validation.getMessageKey()).isEqualTo(messageKey));
    }

    @ParameterizedTest
    @MethodSource("validatedRatioKeys")
    void acceptsNullAsGoMapDecoderDoes(String key, String ignoredMessageKey) {
        Optional<OptionUpdateResult> result = validator.validate(key, "null");

        assertThat(result).isEmpty();
    }

    private static Stream<Arguments> validatedRatioKeys() {
        return Stream.of(
                Arguments.of(RatioOptionKeys.GROUP_RATIO, I18nMessageKeys.OPTION_GROUP_RATIO_INVALID),
                Arguments.of(RatioOptionKeys.IMAGE_RATIO, I18nMessageKeys.OPTION_IMAGE_RATIO_INVALID),
                Arguments.of(RatioOptionKeys.AUDIO_RATIO, I18nMessageKeys.OPTION_AUDIO_RATIO_INVALID),
                Arguments.of(RatioOptionKeys.AUDIO_COMPLETION_RATIO,
                        I18nMessageKeys.OPTION_AUDIO_COMPLETION_RATIO_INVALID),
                Arguments.of(RatioOptionKeys.CREATE_CACHE_RATIO,
                        I18nMessageKeys.OPTION_CREATE_CACHE_RATIO_INVALID)
        );
    }
}
