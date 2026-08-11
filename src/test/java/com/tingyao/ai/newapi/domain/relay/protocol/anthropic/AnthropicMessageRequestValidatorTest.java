package com.tingyao.ai.newapi.domain.relay.protocol.anthropic;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.support.web.StoredRequestBody;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AnthropicMessageRequestValidatorTest {

    @Test
    void preservesMissingMaxTokensUntilChannelModelMappingAndIncludesSystemForBilling() {
        AnthropicMessageRequestValidator validator = new AnthropicMessageRequestValidator(new ObjectMapper());

        var request = validator.validate(new StoredRequestBody("""
                {"model":"claude-sonnet-4","system":"Be concise", "messages":[{"role":"user","content":"Hello"}]}
                """.getBytes()));

        assertThat(request.getRequest().getMaxTokens()).isZero();
        assertThat(request.getRootNode().has("max_tokens")).isFalse();
        assertThat(request.getRequest().getMessages()).hasSize(2);
        assertThat(request.getRequest().getMessages().get(0).getRole()).isEqualTo("system");
    }

    @Test
    void rejectsInvalidMaxTokens() {
        AnthropicMessageRequestValidator validator = new AnthropicMessageRequestValidator(new ObjectMapper());

        assertThatThrownBy(() -> validator.validate(new StoredRequestBody("""
                {"model":"claude-sonnet-4","max_tokens":-1,"messages":[{"role":"user","content":"Hello"}]}
                """.getBytes())))
                .isInstanceOf(BusinessException.class)
                .hasMessage("max_tokens is invalid");
    }

    @Test
    void keepsZeroMaxTokensForLaterDefaultResolution() {
        AnthropicMessageRequestValidator validator = new AnthropicMessageRequestValidator(new ObjectMapper());

        var request = validator.validate(new StoredRequestBody("""
                {"model":"claude-sonnet-4","max_tokens":0,"messages":[{"role":"user","content":"Hello"}]}
                """.getBytes()));

        assertThat(request.getRequest().getMaxTokens()).isZero();
    }
}
