package com.tingyao.ai.newapi.domain.relay.image;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.domain.relay.image.model.ValidatedImageRelayRequest;
import com.tingyao.ai.newapi.support.web.StoredRequestBody;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.mock.web.MockMultipartHttpServletRequest;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ImageRelayRequestValidatorTest {

    private final ImageRelayRequestValidator validator = new ImageRelayRequestValidator(new ObjectMapper());

    @Test
    void shouldDefaultImageCountToOne() {
        ValidatedImageRelayRequest request = validator.validate(stored("{\"model\":\"imagen-3.0-generate-002\",\"prompt\":\"a cat\"}"));

        assertThat(request.getRequest().getN()).isEqualTo(1);
        assertThat(request.getRequest().getPrompt()).isEqualTo("a cat");
    }

    @Test
    void shouldRejectUnicodeMultiplicationSignInSize() {
        assertThatThrownBy(() -> validator.validate(stored("{\"model\":\"imagen-3.0-generate-002\",\"size\":\"1024×1024\"}")))
                .isInstanceOf(BusinessException.class)
                .hasMessage("size must use x instead of ×");
    }

    @Test
    void shouldRejectImageCountOutsideGoLimit() {
        assertThatThrownBy(() -> validator.validate(stored("{\"model\":\"imagen-3.0-generate-002\",\"n\":129}")))
                .isInstanceOf(BusinessException.class)
                .hasMessage("n must be an integer between 1 and 128");
    }

    @Test
    void shouldUseGoJsonDefaultsForGptImageEdit() {
        ValidatedImageRelayRequest request = validator.validateImageEditJson(
                stored("{\"model\":\"gpt-image-1\",\"prompt\":\"add a rainbow\"}"));

        assertThat(request.getRequest().getN()).isEqualTo(1);
        assertThat(request.getRequest().getQuality()).isEqualTo("auto");
    }

    @Test
    void shouldReadMultipartImageEditAndUseFormDefaultQuality() {
        MockMultipartHttpServletRequest servletRequest = new MockMultipartHttpServletRequest();
        servletRequest.addParameter("model", "gpt-image-1");
        servletRequest.addParameter("prompt", "add a rainbow");
        servletRequest.addParameter("n", "2");
        servletRequest.addFile(new MockMultipartFile("image[]", "origin.png", "image/png", new byte[] {1, 2}));

        ValidatedImageRelayRequest request = validator.validateImageEditMultipart(servletRequest);

        assertThat(request.getRequest().getModel()).isEqualTo("gpt-image-1");
        assertThat(request.getRequest().getN()).isEqualTo(2);
        assertThat(request.getRequest().getQuality()).isEqualTo("standard");
    }

    @Test
    void shouldRejectMultipartImageEditWithoutImageFile() {
        MockMultipartHttpServletRequest servletRequest = new MockMultipartHttpServletRequest();
        servletRequest.addParameter("model", "gpt-image-1");

        assertThatThrownBy(() -> validator.validateImageEditMultipart(servletRequest))
                .isInstanceOf(BusinessException.class);
    }

    private StoredRequestBody stored(String body) {
        return new StoredRequestBody(body.getBytes(StandardCharsets.UTF_8));
    }
}
