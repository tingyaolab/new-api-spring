package com.tingyao.ai.newapi.web.controller.relay;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.common.context.TokenContext;
import com.tingyao.ai.newapi.common.context.TokenContextHolder;
import com.tingyao.ai.newapi.common.error.I18nBusinessException;
import com.tingyao.ai.newapi.domain.relay.audio.AudioRelayOrchestrator;
import com.tingyao.ai.newapi.domain.relay.audio.AudioRelayRequestValidator;
import com.tingyao.ai.newapi.domain.relay.common.RelayHttpResponse;
import com.tingyao.ai.newapi.domain.relay.embedding.EmbeddingRelayOrchestrator;
import com.tingyao.ai.newapi.domain.relay.embedding.EmbeddingRelayRequestValidator;
import com.tingyao.ai.newapi.domain.relay.helper.RelayChatRequestValidator;
import com.tingyao.ai.newapi.domain.relay.image.ImageRelayOrchestrator;
import com.tingyao.ai.newapi.domain.relay.image.ImageRelayRequestValidator;
import com.tingyao.ai.newapi.domain.relay.image.model.ValidatedImageRelayRequest;
import com.tingyao.ai.newapi.domain.relay.moderation.ModerationRelayOrchestrator;
import com.tingyao.ai.newapi.domain.relay.moderation.ModerationRelayRequestValidator;
import com.tingyao.ai.newapi.domain.relay.rerank.RerankRelayOrchestrator;
import com.tingyao.ai.newapi.domain.relay.rerank.RerankRelayRequestValidator;
import com.tingyao.ai.newapi.domain.relay.responses.ResponsesCompactionRelayOrchestrator;
import com.tingyao.ai.newapi.domain.relay.responses.ResponsesCompactionRequestValidator;
import com.tingyao.ai.newapi.domain.relay.responses.ResponsesRelayOrchestrator;
import com.tingyao.ai.newapi.domain.relay.responses.ResponsesRelayRequestValidator;
import com.tingyao.ai.newapi.domain.relay.service.RelayOrchestrator;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.mock.web.MockMultipartHttpServletRequest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class RelayControllerImageEditTest {

    @AfterEach
    void clearTokenContext() {
        TokenContextHolder.clear();
    }

    @Test
    void relaysJsonImageEditThroughDedicatedOrchestrator() {
        ImageRelayOrchestrator imageRelayOrchestrator = mock(ImageRelayOrchestrator.class);
        when(imageRelayOrchestrator.relayImageEdit(any(), any())).thenReturn(successResponse());
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/v1/images/edits");
        request.setContentType("application/json");
        request.setContent("{\"model\":\"gpt-image-1\",\"prompt\":\"add a rainbow\"}".getBytes());

        TokenContextHolder.set(tokenContext());
        assertThat(controller(imageRelayOrchestrator).imageEdits(request).getStatusCode()).isEqualTo(HttpStatus.OK);

        verify(imageRelayOrchestrator).relayImageEdit(any(), any());
    }

    @Test
    void relaysMultipartImageEditThroughDedicatedOrchestrator() {
        ImageRelayOrchestrator imageRelayOrchestrator = mock(ImageRelayOrchestrator.class);
        when(imageRelayOrchestrator.relayImageEdit(any(), any(), any())).thenReturn(successResponse());
        MockMultipartHttpServletRequest request = new MockMultipartHttpServletRequest();
        request.setMethod("POST");
        request.setRequestURI("/v1/images/edits");
        request.addParameter("model", "gpt-image-1");
        request.addParameter("prompt", "add a rainbow");
        request.addFile(new MockMultipartFile("image", "origin.png", "image/png", new byte[] {1, 2}));

        TokenContextHolder.set(tokenContext());
        assertThat(controller(imageRelayOrchestrator).imageEdits(request).getStatusCode()).isEqualTo(HttpStatus.OK);

        verify(imageRelayOrchestrator).relayImageEdit(any(), any(), any());
    }

    @Test
    void keepsImageGenerationQueryForAzureApiVersion() {
        ImageRelayOrchestrator imageRelayOrchestrator = mock(ImageRelayOrchestrator.class);
        when(imageRelayOrchestrator.relayImageGeneration(any(), any())).thenReturn(successResponse());
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/v1/images/generations");
        request.setQueryString("api-version=2024-10-21");
        request.setContentType("application/json");
        request.setContent("{\"model\":\"dall-e-3\",\"prompt\":\"a cat\"}".getBytes());

        TokenContextHolder.set(tokenContext());
        assertThat(controller(imageRelayOrchestrator).imageGenerations(request).getStatusCode()).isEqualTo(HttpStatus.OK);

        ArgumentCaptor<ValidatedImageRelayRequest> requestCaptor =
                ArgumentCaptor.forClass(ValidatedImageRelayRequest.class);
        verify(imageRelayOrchestrator).relayImageGeneration(any(), requestCaptor.capture());
        assertThat(requestCaptor.getValue().getRequestPath())
                .isEqualTo("/v1/images/generations?api-version=2024-10-21");
    }

    @Test
    void keepsLegacyEditsAsInvalidRequest() {
        assertThatThrownBy(() -> controller(mock(ImageRelayOrchestrator.class)).legacyEdits())
                .isInstanceOf(I18nBusinessException.class);
    }

    private RelayController controller(ImageRelayOrchestrator imageRelayOrchestrator) {
        RelayChatRequestValidator chatRequestValidator = mock(RelayChatRequestValidator.class);
        when(chatRequestValidator.resolveMaxRequestBodyBytes()).thenReturn(1024L * 1024L);
        return new RelayController(
                com.tingyao.ai.newapi.support.web.BodyStorageTestSupport.createService(),
                chatRequestValidator,
                mock(AudioRelayRequestValidator.class),
                mock(AudioRelayOrchestrator.class),
                new ImageRelayRequestValidator(new ObjectMapper()),
                imageRelayOrchestrator,
                mock(RelayOrchestrator.class),
                mock(EmbeddingRelayRequestValidator.class),
                mock(EmbeddingRelayOrchestrator.class),
                mock(ResponsesRelayRequestValidator.class),
                mock(ResponsesRelayOrchestrator.class),
                mock(ResponsesCompactionRequestValidator.class),
                mock(ResponsesCompactionRelayOrchestrator.class),
                mock(RerankRelayRequestValidator.class),
                mock(RerankRelayOrchestrator.class),
                mock(ModerationRelayRequestValidator.class),
                mock(ModerationRelayOrchestrator.class)
        );
    }

    private RelayHttpResponse successResponse() {
        return new RelayHttpResponse(HttpStatus.OK, new HttpHeaders(), "{\"data\":[]}", "upstream-image-edit");
    }

    private TokenContext tokenContext() {
        return new TokenContext(1, 1, "token", 100, 0, false,
                false, null, "default", false, null, -1L, false);
    }
}
