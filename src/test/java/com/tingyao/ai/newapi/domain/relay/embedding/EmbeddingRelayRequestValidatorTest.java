package com.tingyao.ai.newapi.domain.relay.embedding;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.common.error.I18nBusinessException;
import com.tingyao.ai.newapi.domain.option.OptionService;
import com.tingyao.ai.newapi.support.web.StoredRequestBody;
import java.nio.charset.StandardCharsets;
import java.util.Optional;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class EmbeddingRelayRequestValidatorTest {

    private final OptionService optionService = mock(OptionService.class);
    private final EmbeddingRelayRequestValidator validator = new EmbeddingRelayRequestValidator(
            new ObjectMapper(), optionService);

    @Test
    void acceptsRequestWithoutModelWhenInputIsPresent() {
        when(optionService.getValue(any())).thenReturn(Optional.empty());

        var validatedRequest = validator.validate(body("{\"input\":\"hello\"}"));

        assertThat(validatedRequest.getRequest().getModel()).isNull();
        assertThat(validatedRequest.getRequest().getInput().asText()).isEqualTo("hello");
    }

    @Test
    void rejectsRequestWhenInputIsMissing() {
        assertThatThrownBy(() -> validator.validate(body("{\"model\":\"text-embedding-3-small\"}")))
                .isInstanceOf(I18nBusinessException.class);
    }

    @Test
    void acceptsNonStringInputForOpenAiCompatiblePassthrough() {
        var validatedRequest = validator.validate(body("{\"input\":123}"));

        assertThat(validatedRequest.getRequest().getInput().asInt()).isEqualTo(123);
    }

    private StoredRequestBody body(String value) {
        return new StoredRequestBody(value.getBytes(StandardCharsets.UTF_8));
    }
}
