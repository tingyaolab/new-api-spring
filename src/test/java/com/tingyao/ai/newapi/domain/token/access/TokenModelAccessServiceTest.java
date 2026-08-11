package com.tingyao.ai.newapi.domain.token.access;

import com.tingyao.ai.newapi.common.context.TokenContext;
import com.tingyao.ai.newapi.common.error.I18nBusinessException;
import com.tingyao.ai.newapi.domain.model.matching.ModelNameMatchingNormalizer;
import com.tingyao.ai.newapi.support.i18n.constant.I18nMessageKeys;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;

class TokenModelAccessServiceTest {

    private final TokenModelAccessService accessService =
            new TokenModelAccessService(new ModelNameMatchingNormalizer());

    @Test
    void allowsNormalizedRequestModelWhenWildcardKeyIsConfigured() {
        TokenContext tokenContext = token(true, "gemini-2.5-flash-thinking-*,gpt-4o");

        assertDoesNotThrow(() -> accessService.validateAllowedModel(
                tokenContext, "gemini-2.5-flash-thinking-2048"));
    }

    @Test
    void rejectsMissingAndUnmatchedModelLimitsWithI18nKeys() {
        assertThatThrownBy(() -> accessService.validateAllowedModel(token(true, ""), "gpt-4o"))
                .isInstanceOf(I18nBusinessException.class)
                .hasMessage(I18nMessageKeys.DISTRIBUTOR_TOKEN_NO_MODEL_ACCESS);
        assertThatThrownBy(() -> accessService.validateAllowedModel(token(true, "gpt-4o"), "gpt-4.1"))
                .isInstanceOf(I18nBusinessException.class)
                .hasMessage(I18nMessageKeys.DISTRIBUTOR_TOKEN_MODEL_FORBIDDEN);
    }

    @Test
    void allowsUnlistedModelForAdminSpecifiedChannel() {
        TokenContext tokenContext = token(true, "gpt-4o", 88);

        assertDoesNotThrow(() -> accessService.validateAllowedModel(tokenContext, "unlisted-model"));
    }

    private TokenContext token(boolean modelLimitsEnabled, String modelLimits) {
        return token(modelLimitsEnabled, modelLimits, null);
    }

    private TokenContext token(boolean modelLimitsEnabled, String modelLimits, Integer specificChannelId) {
        return new TokenContext(10, 1, "model-token", 1000, 0, false,
                modelLimitsEnabled, modelLimits, "default", false, specificChannelId, -1L, false);
    }
}
