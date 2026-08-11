package com.tingyao.ai.newapi.web.controller.relay;

import com.tingyao.ai.newapi.common.context.TokenContext;
import com.tingyao.ai.newapi.common.context.TokenContextHolder;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.common.error.I18nBusinessException;
import com.tingyao.ai.newapi.domain.relay.common.RelayHttpResponse;
import com.tingyao.ai.newapi.domain.relay.common.RelayStreamHttpResponse;
import com.tingyao.ai.newapi.domain.relay.common.ValidatedRelayChatRequest;
import com.tingyao.ai.newapi.domain.relay.completions.CompletionsRelayRequestValidator;
import com.tingyao.ai.newapi.domain.relay.completions.model.ValidatedCompletionsRelayRequest;
import com.tingyao.ai.newapi.domain.relay.service.RelayOrchestrator;
import com.tingyao.ai.newapi.support.i18n.constant.I18nMessageKeys;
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

/** 独立接入 OpenAI 旧版 Completions 协议。 */
@RestController
public class CompletionsRelayController {

    private final BodyStorageService bodyStorageService;
    private final CompletionsRelayRequestValidator requestValidator;
    private final RelayOrchestrator relayOrchestrator;

    public CompletionsRelayController(BodyStorageService bodyStorageService,
                                      CompletionsRelayRequestValidator requestValidator,
                                      RelayOrchestrator relayOrchestrator) {
        this.bodyStorageService = bodyStorageService;
        this.requestValidator = requestValidator;
        this.relayOrchestrator = relayOrchestrator;
    }

    @PostMapping("/v1/completions")
    public ResponseEntity<StreamingResponseBody> completions(HttpServletRequest request) {
        try (StoredRequestBody storedRequestBody = bodyStorageService.store(
                request, requestValidator.resolveMaxRequestBodyBytes())) {
            ValidatedCompletionsRelayRequest completionsRequest = requestValidator.validate(storedRequestBody)
                    .withRequestContext(request.getRequestURI(), captureRequestHeaders(request));
            ValidatedRelayChatRequest textRelayRequest = completionsRequest.toTextRelayRequest();
            if (Boolean.TRUE.equals(completionsRequest.getRequest().getStream())) {
                RelayStreamHttpResponse streamResponse = relayOrchestrator.relayStreamChatCompletion(
                        requireTokenContext(), textRelayRequest);
                return RelayResponseEntityBuilder.from(streamResponse);
            }
            RelayHttpResponse relayResponse = relayOrchestrator.relayChatCompletion(
                    requireTokenContext(), textRelayRequest);
            return RelayResponseEntityBuilder.from(relayResponse);
        }
    }

    private TokenContext requireTokenContext() {
        TokenContext tokenContext = TokenContextHolder.get();
        if (tokenContext == null) {
            throw new I18nBusinessException(ErrorCode.UNAUTHORIZED, I18nMessageKeys.AUTH_NOT_LOGGED_IN);
        }
        return tokenContext;
    }

    private Map<String, String> captureRequestHeaders(HttpServletRequest request) {
        Map<String, String> headers = new LinkedHashMap<>();
        request.getHeaderNames().asIterator().forEachRemaining(name -> headers.put(name, request.getHeader(name)));
        return headers;
    }
}
