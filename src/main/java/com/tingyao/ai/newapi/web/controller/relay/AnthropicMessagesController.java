package com.tingyao.ai.newapi.web.controller.relay;

import com.tingyao.ai.newapi.common.context.TokenContext;
import com.tingyao.ai.newapi.common.context.TokenContextHolder;
import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.domain.relay.common.RelayHttpResponse;
import com.tingyao.ai.newapi.domain.relay.common.RelayStreamHttpResponse;
import com.tingyao.ai.newapi.domain.relay.common.ValidatedRelayChatRequest;
import com.tingyao.ai.newapi.domain.relay.helper.RelayChatRequestValidator;
import com.tingyao.ai.newapi.domain.relay.protocol.anthropic.AnthropicMessageRequestValidator;
import com.tingyao.ai.newapi.domain.relay.protocol.anthropic.AnthropicMessagesRelayAdapter;
import com.tingyao.ai.newapi.domain.relay.protocol.anthropic.AnthropicMessagesStreamAdapter;
import com.tingyao.ai.newapi.domain.relay.protocol.anthropic.AnthropicMessagesStreamLineProcessorFactory;
import com.tingyao.ai.newapi.domain.relay.service.RelayOrchestrator;
import com.tingyao.ai.newapi.support.web.BodyStorageService;
import com.tingyao.ai.newapi.support.web.StoredRequestBody;
import com.tingyao.ai.newapi.web.controller.relay.support.RelayResponseEntityBuilder;
import jakarta.servlet.http.HttpServletRequest;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;

/** Anthropic 原生 Messages 入口。 */
@RestController
public class AnthropicMessagesController {

    private final BodyStorageService bodyStorageService;
    private final RelayChatRequestValidator relayChatRequestValidator;
    private final AnthropicMessageRequestValidator anthropicMessageRequestValidator;
    private final RelayOrchestrator relayOrchestrator;
    private final AnthropicMessagesRelayAdapter anthropicMessagesRelayAdapter;
    private final AnthropicMessagesStreamAdapter anthropicMessagesStreamAdapter;
    private final AnthropicMessagesStreamLineProcessorFactory anthropicMessagesStreamLineProcessorFactory;

    public AnthropicMessagesController(BodyStorageService bodyStorageService,
                                       RelayChatRequestValidator relayChatRequestValidator,
                                       AnthropicMessageRequestValidator anthropicMessageRequestValidator,
                                       RelayOrchestrator relayOrchestrator,
                                       AnthropicMessagesRelayAdapter anthropicMessagesRelayAdapter,
                                       AnthropicMessagesStreamAdapter anthropicMessagesStreamAdapter,
                                       AnthropicMessagesStreamLineProcessorFactory anthropicMessagesStreamLineProcessorFactory) {
        this.bodyStorageService = bodyStorageService;
        this.relayChatRequestValidator = relayChatRequestValidator;
        this.anthropicMessageRequestValidator = anthropicMessageRequestValidator;
        this.relayOrchestrator = relayOrchestrator;
        this.anthropicMessagesRelayAdapter = anthropicMessagesRelayAdapter;
        this.anthropicMessagesStreamAdapter = anthropicMessagesStreamAdapter;
        this.anthropicMessagesStreamLineProcessorFactory = anthropicMessagesStreamLineProcessorFactory;
    }

    @PostMapping("/v1/messages")
    public ResponseEntity<StreamingResponseBody> messages(HttpServletRequest request) {
        try (StoredRequestBody storedRequestBody = bodyStorageService.store(
                request, relayChatRequestValidator.resolveMaxRequestBodyBytes())) {
            ValidatedRelayChatRequest validatedRequest = anthropicMessageRequestValidator.validate(storedRequestBody)
                    .withRequestContext(request.getRequestURI(), captureRequestHeaders(request));
            if (Boolean.TRUE.equals(validatedRequest.getRequest().getStream())) {
                RelayStreamHttpResponse relayStreamHttpResponse = relayOrchestrator.relayStreamChatCompletion(
                        requireTokenContext(),
                        validatedRequest,
                        anthropicMessagesStreamAdapter,
                        anthropicMessagesStreamLineProcessorFactory.create()
                );
                return RelayResponseEntityBuilder.from(relayStreamHttpResponse);
            }
            RelayHttpResponse relayHttpResponse = relayOrchestrator.relayChatCompletion(
                    requireTokenContext(), validatedRequest, anthropicMessagesRelayAdapter);
            return RelayResponseEntityBuilder.from(relayHttpResponse);
        }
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
}
