package com.tingyao.ai.newapi.domain.relay.responses;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.common.error.I18nBusinessException;
import com.tingyao.ai.newapi.domain.option.OptionService;
import com.tingyao.ai.newapi.support.web.StoredRequestBody;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class ResponsesRelayRequestValidatorTest {

    @Test
    void requiresModelAndInputAsGoDoes() {
        ResponsesRelayRequestValidator validator = validator();
        assertThrows(I18nBusinessException.class, () -> validator.validate(body("{\"input\":\"hello\"}")));
        assertThrows(I18nBusinessException.class, () -> validator.validate(body("{\"model\":\"gpt-4o\"}")));
        assertDoesNotThrow(() -> validator.validate(body("{\"model\":\"gpt-4o\",\"input\":\"hello\"}")));
    }

    @Test
    void rejectsMaxOutputTokensBeyondGoLimit() {
        ResponsesRelayRequestValidator validator = validator();
        assertThrows(I18nBusinessException.class, () -> validator.validate(body(
                "{\"model\":\"gpt-4o\",\"input\":\"hello\",\"max_output_tokens\":1073741824}")));
    }

    @Test
    void compactOnlyRequiresModelAsGoDoes() {
        OptionService optionService = mock(OptionService.class);
        when(optionService.getValue(any())).thenReturn(Optional.empty());
        ResponsesCompactionRequestValidator validator = new ResponsesCompactionRequestValidator(new ObjectMapper(), optionService);
        assertDoesNotThrow(() -> validator.validate(body("{\"model\":\"gpt-5-openai-compact\"}")));
        assertThrows(I18nBusinessException.class, () -> validator.validate(body("{\"input\":\"hello\"}")));
    }

    private ResponsesRelayRequestValidator validator() {
        OptionService optionService = mock(OptionService.class);
        when(optionService.getValue(any())).thenReturn(Optional.empty());
        return new ResponsesRelayRequestValidator(new ObjectMapper(), optionService);
    }

    private StoredRequestBody body(String value) {
        return new StoredRequestBody(value.getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }
}
