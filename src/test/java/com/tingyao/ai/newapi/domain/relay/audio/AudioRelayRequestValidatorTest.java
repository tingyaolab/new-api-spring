package com.tingyao.ai.newapi.domain.relay.audio;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.I18nBusinessException;
import com.tingyao.ai.newapi.domain.relay.audio.model.AudioRelayMode;
import com.tingyao.ai.newapi.domain.relay.audio.model.ValidatedAudioRelayRequest;
import com.tingyao.ai.newapi.support.i18n.constant.I18nMessageKeys;
import com.tingyao.ai.newapi.support.web.StoredRequestBody;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockMultipartHttpServletRequest;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AudioRelayRequestValidatorTest {

    private final AudioRelayRequestValidator validator = new AudioRelayRequestValidator(new ObjectMapper());

    @Test
    void validateJsonRejectsMissingSpeechModel() {
        assertThatThrownBy(() -> validator.validateJson(AudioRelayMode.SPEECH, stored("{}")))
                .isInstanceOf(I18nBusinessException.class)
                .hasMessage(I18nMessageKeys.DISTRIBUTOR_MODEL_NAME_REQUIRED);
    }

    @Test
    void validateMultipartRejectsMissingTranscriptionModel() {
        MockMultipartHttpServletRequest servletRequest = new MockMultipartHttpServletRequest();
        servletRequest.setContentType("multipart/form-data; boundary=phase1");

        assertThatThrownBy(() -> validator.validateMultipart(AudioRelayMode.TRANSCRIPTION, servletRequest))
                .isInstanceOf(I18nBusinessException.class)
                .hasMessage(I18nMessageKeys.DISTRIBUTOR_MODEL_NAME_REQUIRED);
    }

    @Test
    void validateMultipartKeepsProvidedModelAndResponseFormat() {
        MockMultipartHttpServletRequest servletRequest = new MockMultipartHttpServletRequest();
        servletRequest.setContentType("multipart/form-data; boundary=phase1");
        servletRequest.addParameter("model", "whisper-large-v3");
        servletRequest.addParameter("response_format", "verbose_json");

        ValidatedAudioRelayRequest request = validator.validateMultipart(AudioRelayMode.TRANSLATION, servletRequest);

        assertThat(request.getModel()).isEqualTo("whisper-large-v3");
        assertThat(request.getResponseFormat()).isEqualTo("verbose_json");
    }

    @Test
    void validateJsonRejectsInvalidJson() {
        assertThatThrownBy(() -> validator.validateJson(AudioRelayMode.SPEECH, stored("{")))
                .isInstanceOf(BusinessException.class)
                .hasMessage("Invalid audio request body");
    }

    @Test
    void validateMultipartRejectsNonMultipartContentType() {
        MockHttpServletRequest servletRequest = new MockHttpServletRequest();
        servletRequest.setContentType("application/json");

        assertThatThrownBy(() -> validator.validateMultipart(AudioRelayMode.TRANSCRIPTION, servletRequest))
                .isInstanceOf(BusinessException.class)
                .hasMessage("Audio request must use multipart/form-data");
    }

    private StoredRequestBody stored(String value) {
        return new StoredRequestBody(value.getBytes(StandardCharsets.UTF_8));
    }
}
