package com.tingyao.ai.newapi.domain.relay.rerank;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.common.error.I18nBusinessException;
import com.tingyao.ai.newapi.domain.option.OptionService;
import com.tingyao.ai.newapi.support.web.StoredRequestBody;
import java.nio.charset.StandardCharsets;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class RerankRelayRequestValidatorTest {

    @Test
    void requiresQueryAndNonEmptyDocumentsButNotModelAsGoDoes() {
        RerankRelayRequestValidator validator = validator();
        assertDoesNotThrow(() -> validator.validate(body("{\"query\":\"hello\",\"documents\":[\"first\"]}")));
        assertThrows(I18nBusinessException.class, () -> validator.validate(body("{\"documents\":[\"first\"]}")));
        assertThrows(I18nBusinessException.class, () -> validator.validate(body("{\"query\":\"hello\",\"documents\":[]}")));
    }

    private RerankRelayRequestValidator validator() {
        OptionService optionService = mock(OptionService.class);
        when(optionService.getValue(any())).thenReturn(Optional.empty());
        return new RerankRelayRequestValidator(new ObjectMapper(), optionService);
    }

    private StoredRequestBody body(String value) {
        return new StoredRequestBody(value.getBytes(StandardCharsets.UTF_8));
    }
}
