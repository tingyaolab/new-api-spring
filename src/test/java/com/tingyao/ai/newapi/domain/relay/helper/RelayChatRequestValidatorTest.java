package com.tingyao.ai.newapi.domain.relay.helper;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.domain.option.OptionService;
import com.tingyao.ai.newapi.domain.relay.common.ValidatedRelayChatRequest;
import com.tingyao.ai.newapi.support.web.StoredRequestBody;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

class RelayChatRequestValidatorTest {

    private final RelayChatRequestValidator validator = new RelayChatRequestValidator(new ObjectMapper(), mock(OptionService.class));

    @Test
    void shouldAllowQwenSpecificFields() {
        String requestBody = "{"
                + "\"model\":\"qwen-plus\","
                + "\"messages\":[{\"role\":\"user\",\"content\":\"hi\"}],"
                + "\"enable_thinking\":true,"
                + "\"enable_search\":true,"
                + "\"chat_template_kwargs\":{\"foo\":\"bar\"},"
                + "\"vl_high_resolution_images\":true"
                + "}";

        ValidatedRelayChatRequest validatedRequest = validator.validate(new StoredRequestBody(
                requestBody.getBytes(StandardCharsets.UTF_8)
        ));

        assertThat(validatedRequest.getRootNode().get("enable_thinking").asBoolean()).isTrue();
        assertThat(validatedRequest.getRootNode().get("enable_search").asBoolean()).isTrue();
        assertThat(validatedRequest.getRootNode().get("chat_template_kwargs").get("foo").asText()).isEqualTo("bar");
        assertThat(validatedRequest.getRootNode().get("vl_high_resolution_images").asBoolean()).isTrue();
    }

    @Test
    void shouldAllowGroupOnlyForPlaygroundRequest() {
        String requestBody = "{"
                + "\"model\":\"gpt-4o\","
                + "\"group\":\"vip\","
                + "\"messages\":[{\"role\":\"user\",\"content\":\"hi\"}]"
                + "}";

        ValidatedRelayChatRequest validatedRequest = validator.validatePlayground(new StoredRequestBody(
                requestBody.getBytes(StandardCharsets.UTF_8)
        ));

        assertThat(validatedRequest.getRequest().getGroup()).isEqualTo("vip");
        assertThatThrownBy(() -> validator.validate(new StoredRequestBody(
                requestBody.getBytes(StandardCharsets.UTF_8)
        ))).isInstanceOf(BusinessException.class)
                .hasMessage("Unsupported field: group");
    }

    @Test
    void shouldRejectNonStringPlaygroundGroup() {
        String requestBody = "{"
                + "\"model\":\"gpt-4o\","
                + "\"group\":1,"
                + "\"messages\":[{\"role\":\"user\",\"content\":\"hi\"}]"
                + "}";

        assertThatThrownBy(() -> validator.validatePlayground(new StoredRequestBody(
                requestBody.getBytes(StandardCharsets.UTF_8)
        ))).isInstanceOf(BusinessException.class)
                .hasMessage("group must be a string");
    }
}
