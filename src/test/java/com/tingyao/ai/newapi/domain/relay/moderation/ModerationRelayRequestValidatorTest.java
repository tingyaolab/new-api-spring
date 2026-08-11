package com.tingyao.ai.newapi.domain.relay.moderation;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.common.error.I18nBusinessException;
import com.tingyao.ai.newapi.domain.option.OptionService;
import com.tingyao.ai.newapi.domain.relay.moderation.model.ValidatedModerationRelayRequest;
import com.tingyao.ai.newapi.support.web.StoredRequestBody;
import java.nio.charset.StandardCharsets;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class ModerationRelayRequestValidatorTest {

    @Test
    void defaultsStableModelForRoutingAndRequiresNonEmptyInputAsGoDoes() {
        ModerationRelayRequestValidator validator = validator();
        ValidatedModerationRelayRequest request = validator.validate(body("{\"input\":\"hello\"}"));
        assertEquals("text-moderation-stable", request.getRequest().getModel());
        assertEquals("text-moderation-stable", request.getRootNode().path("model").asText());
        assertEquals("text-moderation-stable", request.toRelayContextRequest().getRequest().getModel());
        assertDoesNotThrow(() -> validator.validate(body("{\"input\":[]}")));
        assertThrows(I18nBusinessException.class, () -> validator.validate(body("{\"input\":\"\"}")));
        assertThrows(I18nBusinessException.class, () -> validator.validate(body("{}")));
    }

    @Test
    void preservesExplicitModelForRouting() {
        ModerationRelayRequestValidator validator = validator();

        ValidatedModerationRelayRequest request = validator.validate(
                body("{\"input\":\"hello\",\"model\":\"text-moderation-latest\"}"));

        assertEquals("text-moderation-latest", request.getRequest().getModel());
        assertEquals("text-moderation-latest", request.toRelayContextRequest().getRequest().getModel());
    }

    private ModerationRelayRequestValidator validator() {
        OptionService optionService = mock(OptionService.class);
        when(optionService.getValue(any())).thenReturn(Optional.empty());
        return new ModerationRelayRequestValidator(new ObjectMapper(), optionService);
    }

    private StoredRequestBody body(String value) {
        return new StoredRequestBody(value.getBytes(StandardCharsets.UTF_8));
    }
}
