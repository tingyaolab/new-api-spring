package com.tingyao.ai.newapi.support.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.common.error.I18nBusinessException;
import com.tingyao.ai.newapi.support.i18n.I18nService;
import com.tingyao.ai.newapi.support.i18n.constant.I18nMessageKeys;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletResponse;

class OpenAiErrorResponseWriterTest {

    @Test
    void shouldTranslateI18nBusinessExceptionAndPreserveStatus() throws Exception {
        ObjectMapper objectMapper = new ObjectMapper();
        I18nService i18nService = mock(I18nService.class);
        when(i18nService.translate(I18nMessageKeys.TOKEN_IP_NOT_ALLOWED, Map.of()))
                .thenReturn("Your IP is not in the token allowlist");
        OpenAiErrorResponseWriter writer = new OpenAiErrorResponseWriter(objectMapper, i18nService);
        MockHttpServletResponse response = new MockHttpServletResponse();

        writer.writeForException(response, new I18nBusinessException(
                ErrorCode.FORBIDDEN, I18nMessageKeys.TOKEN_IP_NOT_ALLOWED
        ));

        JsonNode responseBody = objectMapper.readTree(response.getContentAsByteArray());
        assertThat(response.getStatus()).isEqualTo(403);
        assertThat(responseBody.path("error").path("message").asText())
                .isEqualTo("Your IP is not in the token allowlist");
        assertThat(responseBody.path("error").path("type").asText()).isEqualTo("new_api_error");
    }
}
