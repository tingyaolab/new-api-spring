package com.tingyao.ai.newapi.web.controller.relay;

import com.tingyao.ai.newapi.common.context.TokenContext;
import com.tingyao.ai.newapi.common.context.TokenContextHolder;
import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.common.error.I18nBusinessException;
import com.tingyao.ai.newapi.domain.relay.audio.AudioRelayOrchestrator;
import com.tingyao.ai.newapi.domain.relay.audio.AudioRelayRequestValidator;
import com.tingyao.ai.newapi.domain.relay.audio.model.AudioRelayMode;
import com.tingyao.ai.newapi.domain.relay.audio.model.ValidatedAudioRelayRequest;
import com.tingyao.ai.newapi.domain.relay.common.RelayHttpResponse;
import com.tingyao.ai.newapi.domain.relay.common.RelayStreamHttpResponse;
import com.tingyao.ai.newapi.domain.relay.common.ValidatedRelayChatRequest;
import com.tingyao.ai.newapi.domain.relay.embedding.EmbeddingRelayOrchestrator;
import com.tingyao.ai.newapi.domain.relay.embedding.EmbeddingRelayRequestValidator;
import com.tingyao.ai.newapi.domain.relay.embedding.model.ValidatedEmbeddingRelayRequest;
import com.tingyao.ai.newapi.domain.relay.image.ImageRelayOrchestrator;
import com.tingyao.ai.newapi.domain.relay.image.ImageRelayRequestValidator;
import com.tingyao.ai.newapi.domain.relay.image.model.ValidatedImageRelayRequest;
import com.tingyao.ai.newapi.domain.relay.responses.ResponsesRelayOrchestrator;
import com.tingyao.ai.newapi.domain.relay.responses.ResponsesRelayRequestValidator;
import com.tingyao.ai.newapi.domain.relay.responses.ResponsesCompactionRelayOrchestrator;
import com.tingyao.ai.newapi.domain.relay.responses.ResponsesCompactionRequestValidator;
import com.tingyao.ai.newapi.domain.relay.responses.model.ValidatedResponsesCompactionRequest;
import com.tingyao.ai.newapi.domain.relay.rerank.RerankRelayOrchestrator;
import com.tingyao.ai.newapi.domain.relay.rerank.RerankRelayRequestValidator;
import com.tingyao.ai.newapi.domain.relay.rerank.model.ValidatedRerankRelayRequest;
import com.tingyao.ai.newapi.domain.relay.moderation.ModerationRelayOrchestrator;
import com.tingyao.ai.newapi.domain.relay.moderation.ModerationRelayRequestValidator;
import com.tingyao.ai.newapi.domain.relay.moderation.model.ValidatedModerationRelayRequest;
import com.tingyao.ai.newapi.domain.relay.responses.model.ValidatedResponsesRelayRequest;
import com.tingyao.ai.newapi.domain.relay.helper.RelayChatRequestValidator;
import com.tingyao.ai.newapi.domain.relay.service.RelayOrchestrator;
import com.tingyao.ai.newapi.support.web.BodyStorageService;
import com.tingyao.ai.newapi.support.i18n.constant.I18nMessageKeys;
import com.tingyao.ai.newapi.support.web.StoredRequestBody;
import com.tingyao.ai.newapi.web.controller.relay.support.RelayResponseEntityBuilder;
import jakarta.servlet.http.HttpServletRequest;
import java.util.LinkedHashMap;
import java.util.Map;

import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartHttpServletRequest;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;
@Slf4j
@RestController
public class RelayController {

    private final BodyStorageService bodyStorageService;
    private final RelayChatRequestValidator relayChatRequestValidator;
    private final AudioRelayRequestValidator audioRelayRequestValidator;
    private final AudioRelayOrchestrator audioRelayOrchestrator;
    private final ImageRelayRequestValidator imageRelayRequestValidator;
    private final ImageRelayOrchestrator imageRelayOrchestrator;
    private final RelayOrchestrator relayOrchestrator;
    private final EmbeddingRelayRequestValidator embeddingRelayRequestValidator;
    private final EmbeddingRelayOrchestrator embeddingRelayOrchestrator;
    private final ResponsesRelayRequestValidator responsesRelayRequestValidator;
    private final ResponsesRelayOrchestrator responsesRelayOrchestrator;
    private final ResponsesCompactionRequestValidator responsesCompactionRequestValidator;
    private final ResponsesCompactionRelayOrchestrator responsesCompactionRelayOrchestrator;
    private final RerankRelayRequestValidator rerankRelayRequestValidator;
    private final RerankRelayOrchestrator rerankRelayOrchestrator;
    private final ModerationRelayRequestValidator moderationRelayRequestValidator;
    private final ModerationRelayOrchestrator moderationRelayOrchestrator;

    public RelayController(BodyStorageService bodyStorageService,
                           RelayChatRequestValidator relayChatRequestValidator,
                           AudioRelayRequestValidator audioRelayRequestValidator,
                           AudioRelayOrchestrator audioRelayOrchestrator,
                           ImageRelayRequestValidator imageRelayRequestValidator,
                           ImageRelayOrchestrator imageRelayOrchestrator,
                           RelayOrchestrator relayOrchestrator,
                           EmbeddingRelayRequestValidator embeddingRelayRequestValidator,
                           EmbeddingRelayOrchestrator embeddingRelayOrchestrator,
                           ResponsesRelayRequestValidator responsesRelayRequestValidator,
                           ResponsesRelayOrchestrator responsesRelayOrchestrator,
                           ResponsesCompactionRequestValidator responsesCompactionRequestValidator,
                           ResponsesCompactionRelayOrchestrator responsesCompactionRelayOrchestrator,
                           RerankRelayRequestValidator rerankRelayRequestValidator,
                           RerankRelayOrchestrator rerankRelayOrchestrator,
                           ModerationRelayRequestValidator moderationRelayRequestValidator,
                           ModerationRelayOrchestrator moderationRelayOrchestrator) {
        this.bodyStorageService = bodyStorageService;
        this.relayChatRequestValidator = relayChatRequestValidator;
        this.audioRelayRequestValidator = audioRelayRequestValidator;
        this.audioRelayOrchestrator = audioRelayOrchestrator;
        this.imageRelayRequestValidator = imageRelayRequestValidator;
        this.imageRelayOrchestrator = imageRelayOrchestrator;
        this.relayOrchestrator = relayOrchestrator;
        this.embeddingRelayRequestValidator = embeddingRelayRequestValidator;
        this.embeddingRelayOrchestrator = embeddingRelayOrchestrator;
        this.responsesRelayRequestValidator = responsesRelayRequestValidator;
        this.responsesRelayOrchestrator = responsesRelayOrchestrator;
        this.responsesCompactionRequestValidator = responsesCompactionRequestValidator;
        this.responsesCompactionRelayOrchestrator = responsesCompactionRelayOrchestrator;
        this.rerankRelayRequestValidator = rerankRelayRequestValidator;
        this.rerankRelayOrchestrator = rerankRelayOrchestrator;
        this.moderationRelayRequestValidator = moderationRelayRequestValidator;
        this.moderationRelayOrchestrator = moderationRelayOrchestrator;
    }

    @PostMapping("/v1/chat/completions")
    public ResponseEntity<StreamingResponseBody> chatCompletions(HttpServletRequest request) {
        // Relay request validation should happen before any upstream selection or billing logic starts.
        log.info("[chatCompletions] enter.");
        try (StoredRequestBody storedRequestBody = bodyStorageService.store(
                request,
                relayChatRequestValidator.resolveMaxRequestBodyBytes()
        )) {
            ValidatedRelayChatRequest validatedRequest = relayChatRequestValidator.validate(storedRequestBody);
            validatedRequest = validatedRequest.withRequestContext(request.getRequestURI(), captureRequestHeaders(request));
            if (Boolean.TRUE.equals(validatedRequest.getRequest().getStream())) {
                RelayStreamHttpResponse relayStreamHttpResponse = relayOrchestrator.relayStreamChatCompletion(
                        requireTokenContext(),
                        validatedRequest
                );
                return RelayResponseEntityBuilder.from(relayStreamHttpResponse);
            }
            RelayHttpResponse relayHttpResponse = relayOrchestrator.relayChatCompletion(requireTokenContext(), validatedRequest);
            return RelayResponseEntityBuilder.from(relayHttpResponse);
        }
    }

    @PostMapping("/v1/embeddings")
    public ResponseEntity<StreamingResponseBody> embeddings(HttpServletRequest request) {
        try (StoredRequestBody storedRequestBody = bodyStorageService.store(
                request,
                embeddingRelayRequestValidator.resolveMaxRequestBodyBytes()
        )) {
            ValidatedEmbeddingRelayRequest validatedRequest = embeddingRelayRequestValidator.validate(storedRequestBody)
                    .withRequestContext(request.getRequestURI(), captureRequestHeaders(request));
            RelayHttpResponse relayHttpResponse = embeddingRelayOrchestrator.relayEmbedding(
                    requireTokenContext(),
                    validatedRequest
            );
            return RelayResponseEntityBuilder.from(relayHttpResponse);
        }
    }

    /** Go 遗留入口会先被 Gemini 聊天校验拒绝，不能作为正常 Embeddings API 使用。 */
    @PostMapping("/v1/engines/{model}/embeddings")
    public void legacyGeminiEmbeddings() {
        throw new I18nBusinessException(ErrorCode.INVALID_ARGUMENT, I18nMessageKeys.COMMON_INVALID_INPUT);
    }

    @PostMapping("/v1/responses")
    public ResponseEntity<StreamingResponseBody> responses(HttpServletRequest request) {
        try (StoredRequestBody storedRequestBody = bodyStorageService.store(
                request, responsesRelayRequestValidator.resolveMaxRequestBodyBytes())) {
            ValidatedResponsesRelayRequest validatedRequest = responsesRelayRequestValidator.validate(storedRequestBody)
                    .withRequestContext(request.getRequestURI(), captureRequestHeaders(request));
            if (Boolean.TRUE.equals(validatedRequest.getRequest().getStream())) {
                return RelayResponseEntityBuilder.from(responsesRelayOrchestrator.relayStream(
                        requireTokenContext(), validatedRequest));
            }
            return RelayResponseEntityBuilder.from(responsesRelayOrchestrator.relay(requireTokenContext(), validatedRequest));
        }
    }

    @PostMapping("/v1/responses/compact")
    public ResponseEntity<StreamingResponseBody> responsesCompact(HttpServletRequest request) {
        try (StoredRequestBody storedRequestBody = bodyStorageService.store(
                request, responsesCompactionRequestValidator.resolveMaxRequestBodyBytes())) {
            ValidatedResponsesCompactionRequest validatedRequest = responsesCompactionRequestValidator.validate(storedRequestBody)
                    .withRequestContext(request.getRequestURI(), captureRequestHeaders(request));
            return RelayResponseEntityBuilder.from(responsesCompactionRelayOrchestrator.relay(
                    requireTokenContext(), validatedRequest));
        }
    }

    @PostMapping("/v1/rerank")
    public ResponseEntity<StreamingResponseBody> rerank(HttpServletRequest request) {
        try (StoredRequestBody storedRequestBody = bodyStorageService.store(
                request, rerankRelayRequestValidator.resolveMaxRequestBodyBytes())) {
            ValidatedRerankRelayRequest validatedRequest = rerankRelayRequestValidator.validate(storedRequestBody)
                    .withRequestContext(request.getRequestURI(), captureRequestHeaders(request));
            return RelayResponseEntityBuilder.from(rerankRelayOrchestrator.relay(requireTokenContext(), validatedRequest));
        }
    }

    @PostMapping("/v1/moderations")
    public ResponseEntity<StreamingResponseBody> moderations(HttpServletRequest request) {
        try (StoredRequestBody storedRequestBody = bodyStorageService.store(
                request, moderationRelayRequestValidator.resolveMaxRequestBodyBytes())) {
            ValidatedModerationRelayRequest validatedRequest = moderationRelayRequestValidator.validate(storedRequestBody)
                    .withRequestContext(request.getRequestURI(), captureRequestHeaders(request));
            return RelayResponseEntityBuilder.from(moderationRelayOrchestrator.relay(requireTokenContext(), validatedRequest));
        }
    }

    @PostMapping("/v1/audio/speech")
    public ResponseEntity<StreamingResponseBody> audioSpeech(HttpServletRequest request) {
        try (StoredRequestBody storedRequestBody = bodyStorageService.store(
                request,
                relayChatRequestValidator.resolveMaxRequestBodyBytes()
        )) {
            ValidatedAudioRelayRequest validatedRequest = audioRelayRequestValidator
                    .validateJson(AudioRelayMode.SPEECH, storedRequestBody)
                    .withRequestHeaders(captureRequestHeaders(request));
            RelayHttpResponse relayHttpResponse = audioRelayOrchestrator.relaySpeech(requireTokenContext(), validatedRequest);
            return RelayResponseEntityBuilder.from(relayHttpResponse);
        }
    }

    @PostMapping("/v1/images/generations")
    public ResponseEntity<StreamingResponseBody> imageGenerations(HttpServletRequest request) {
        try (StoredRequestBody storedRequestBody = bodyStorageService.store(
                request,
                relayChatRequestValidator.resolveMaxRequestBodyBytes()
        )) {
            ValidatedImageRelayRequest validatedRequest = imageRelayRequestValidator.validate(storedRequestBody)
                    .withRequestContext(captureRequestPath(request), captureRequestHeaders(request));
            RelayHttpResponse relayHttpResponse = imageRelayOrchestrator.relayImageGeneration(
                    requireTokenContext(),
                    validatedRequest
            );
            return RelayResponseEntityBuilder.from(relayHttpResponse);
        }
    }

    @PostMapping("/v1/images/edits")
    public ResponseEntity<StreamingResponseBody> imageEdits(HttpServletRequest request) {
        if (request instanceof MultipartHttpServletRequest multipartRequest) {
            ValidatedImageRelayRequest validatedRequest = imageRelayRequestValidator.validateImageEditMultipart(multipartRequest)
                    .withRequestContext(request.getRequestURI(), captureRequestHeaders(request));
            return RelayResponseEntityBuilder.from(imageRelayOrchestrator.relayImageEdit(
                    requireTokenContext(), validatedRequest, multipartRequest));
        }
        try (StoredRequestBody storedRequestBody = bodyStorageService.store(
                request,
                relayChatRequestValidator.resolveMaxRequestBodyBytes()
        )) {
            ValidatedImageRelayRequest validatedRequest = imageRelayRequestValidator.validateImageEditJson(storedRequestBody)
                    .withRequestContext(request.getRequestURI(), captureRequestHeaders(request));
            return RelayResponseEntityBuilder.from(imageRelayOrchestrator.relayImageEdit(
                    requireTokenContext(), validatedRequest));
        }
    }

    /** Go 当前会将该遗留入口落入错误处理器，Spring 保持其请求失败语义。 */
    @PostMapping("/v1/edits")
    public ResponseEntity<StreamingResponseBody> legacyEdits() {
        throw new I18nBusinessException(ErrorCode.INVALID_ARGUMENT, I18nMessageKeys.COMMON_INVALID_INPUT);
    }

    @PostMapping({"/v1/audio/transcriptions", "/v1/audio/translations"})
    public ResponseEntity<StreamingResponseBody> audioMultipart(HttpServletRequest request) {
        AudioRelayMode relayMode = request.getRequestURI().endsWith("/translations")
                ? AudioRelayMode.TRANSLATION
                : AudioRelayMode.TRANSCRIPTION;
        ValidatedAudioRelayRequest validatedRequest = audioRelayRequestValidator.validateMultipart(relayMode, request)
                .withRequestContext(new byte[0], captureRequestHeaders(request));
        if (!(request instanceof MultipartHttpServletRequest multipartRequest)) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Audio request must use multipart/form-data");
        }
        RelayHttpResponse relayHttpResponse = audioRelayOrchestrator.relayMultipart(
                requireTokenContext(),
                validatedRequest,
                multipartRequest
        );
        return RelayResponseEntityBuilder.from(relayHttpResponse);
    }

    private TokenContext requireTokenContext() {
        TokenContext tokenContext = TokenContextHolder.get();
        if (tokenContext == null) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED, "Token authentication required");
        }
        return tokenContext;
    }

    private Map<String, String> captureRequestHeaders(HttpServletRequest request) {
        Map<String, String> headers = new LinkedHashMap<>();
        request.getHeaderNames().asIterator().forEachRemaining(name -> headers.put(name, request.getHeader(name)));
        return headers;
    }

    private String captureRequestPath(HttpServletRequest request) {
        String queryString = request.getQueryString();
        return queryString == null || queryString.isBlank()
                ? request.getRequestURI() : request.getRequestURI() + "?" + queryString;
    }
}
