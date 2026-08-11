package com.tingyao.ai.newapi.domain.relay.completions;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.common.error.I18nBusinessException;
import com.tingyao.ai.newapi.domain.option.OptionService;
import com.tingyao.ai.newapi.domain.relay.completions.model.ValidatedCompletionsRelayRequest;
import com.tingyao.ai.newapi.support.web.StoredRequestBody;
import java.nio.charset.StandardCharsets;
import java.util.Optional;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class CompletionsRelayRequestValidatorTest {

    private final OptionService optionService = mock(OptionService.class);
    private final CompletionsRelayRequestValidator validator = createValidator();

    @Test
    void shouldAcceptPromptWithoutMessages() {
        ValidatedCompletionsRelayRequest request = validator.validate(body(
                "{\"model\":\"gpt-3.5-turbo-instruct\",\"prompt\":\"hello\",\"max_tokens\":64}"));

        assertThat(request.getRequest().getPrompt().asText()).isEqualTo("hello");
        assertThat(request.toTextRelayRequest().getRequest().getMessages()).isNull();
        assertThat(request.toTextRelayRequest().getRequest().getPrompt().asText()).isEqualTo("hello");
    }

    @Test
    void shouldAcceptStringAndTokenPromptArrays() {
        assertThat(validator.validate(body(
                "{\"model\":\"legacy\",\"prompt\":[\"first\",\"second\"]}"))
                .getRequest().getPrompt().isArray()).isTrue();
        assertThat(validator.validate(body(
                "{\"model\":\"legacy\",\"prompt\":[[1212,318,257]]}"))
                .getRequest().getPrompt().isArray()).isTrue();
    }

    @Test
    void shouldRejectMissingPromptAndChatMessages() {
        assertThatThrownBy(() -> validator.validate(body("{\"model\":\"legacy\"}")))
                .isInstanceOf(I18nBusinessException.class);
        assertThatThrownBy(() -> validator.validate(body(
                "{\"model\":\"legacy\",\"messages\":[{\"role\":\"user\",\"content\":\"hello\"}]}")))
                .isInstanceOf(I18nBusinessException.class);
    }

    @Test
    void shouldRejectOutputLimitBeyondConfiguredMaximum() {
        when(optionService.getValue("MaxTokensLimit")).thenReturn(Optional.of("128"));

        assertThatThrownBy(() -> validator.validate(body(
                "{\"model\":\"legacy\",\"prompt\":\"hello\",\"max_tokens\":129}")))
                .isInstanceOf(I18nBusinessException.class);
    }

    private CompletionsRelayRequestValidator createValidator() {
        when(optionService.getValue(any())).thenReturn(Optional.empty());
        return new CompletionsRelayRequestValidator(new ObjectMapper(), optionService);
    }

    private StoredRequestBody body(String value) {
        return new StoredRequestBody(value.getBytes(StandardCharsets.UTF_8));
    }
}
