package com.tingyao.ai.newapi.web.controller.relay;

import com.tingyao.ai.newapi.common.context.TokenContext;
import com.tingyao.ai.newapi.common.context.TokenContextHolder;
import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.domain.relay.common.RelayHttpResponse;
import com.tingyao.ai.newapi.domain.relay.common.RelayStreamHttpResponse;
import com.tingyao.ai.newapi.domain.relay.helper.RelayChatRequestValidator;
import com.tingyao.ai.newapi.domain.relay.protocol.gemini.GeminiNativeOrchestrator;
import com.tingyao.ai.newapi.domain.relay.protocol.gemini.GeminiNativeRequest;
import com.tingyao.ai.newapi.domain.relay.protocol.gemini.GeminiNativeRequestParser;
import com.tingyao.ai.newapi.support.web.BodyStorageService;
import com.tingyao.ai.newapi.support.web.StoredRequestBody;
import jakarta.servlet.http.HttpServletRequest;
import java.nio.charset.StandardCharsets;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;
@RestController
public class GeminiNativeController {

    private final BodyStorageService bodyStorageService;
    private final RelayChatRequestValidator relayChatRequestValidator;
    private final GeminiNativeRequestParser geminiNativeRequestParser;
    private final GeminiNativeOrchestrator geminiNativeOrchestrator;

    public GeminiNativeController(BodyStorageService bodyStorageService,
                                  RelayChatRequestValidator relayChatRequestValidator,
                                  GeminiNativeRequestParser geminiNativeRequestParser,
                                  GeminiNativeOrchestrator geminiNativeOrchestrator) {
        this.bodyStorageService = bodyStorageService;
        this.relayChatRequestValidator = relayChatRequestValidator;
        this.geminiNativeRequestParser = geminiNativeRequestParser;
        this.geminiNativeOrchestrator = geminiNativeOrchestrator;
    }

    /** `/v1/models/*` 是 Go Gemini Relay 的兼容别名。 */
    @PostMapping({"/v1beta/models/{modelAction}", "/v1/models/{modelAction}"})
    public ResponseEntity<StreamingResponseBody> generateContent(@PathVariable("modelAction") String modelAction,
                                                                 HttpServletRequest request) {
        try (StoredRequestBody storedRequestBody = bodyStorageService.store(
                request,
                relayChatRequestValidator.resolveMaxRequestBodyBytes()
        )) {
            GeminiNativeRequest geminiNativeRequest = geminiNativeRequestParser.parse(modelAction, storedRequestBody, request);
            if (geminiNativeRequest.isStream()) {
                RelayStreamHttpResponse relayStreamHttpResponse = geminiNativeOrchestrator.relayStreamGenerateContent(
                        requireTokenContext(),
                        geminiNativeRequest
                );
                return buildStreamResponseEntity(relayStreamHttpResponse);
            }
            RelayHttpResponse relayHttpResponse = geminiNativeOrchestrator.relayGenerateContent(
                    requireTokenContext(),
                    geminiNativeRequest
            );
            return buildResponseEntity(relayHttpResponse);
        }
    }

    private ResponseEntity<StreamingResponseBody> buildResponseEntity(RelayHttpResponse relayHttpResponse) {
        HttpHeaders responseHeaders = copyRelayResponseHeaders(relayHttpResponse.getHeaders());
        return ResponseEntity.status(relayHttpResponse.getStatusCode())
                .headers(responseHeaders)
                .body(outputStream -> {
                    if (relayHttpResponse.getBodyBytes() != null) {
                        outputStream.write(relayHttpResponse.getBodyBytes());
                    } else {
                        outputStream.write(relayHttpResponse.getBody().getBytes(StandardCharsets.UTF_8));
                    }
                    outputStream.flush();
                });
    }

    private ResponseEntity<StreamingResponseBody> buildStreamResponseEntity(RelayStreamHttpResponse relayStreamHttpResponse) {
        HttpHeaders responseHeaders = copyRelayResponseHeaders(relayStreamHttpResponse.getHeaders());
        return ResponseEntity.status(relayStreamHttpResponse.getStatusCode())
                .headers(responseHeaders)
                .body(relayStreamHttpResponse.getStreamingResponseBody());
    }

    private HttpHeaders copyRelayResponseHeaders(HttpHeaders relayHeaders) {
        HttpHeaders responseHeaders = new HttpHeaders();
        relayHeaders.forEach((headerName, headerValues) -> headerValues.forEach(headerValue -> responseHeaders.add(headerName, headerValue)));
        return responseHeaders;
    }

    private TokenContext requireTokenContext() {
        TokenContext tokenContext = TokenContextHolder.get();
        if (tokenContext == null) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED, "Token authentication required");
        }
        return tokenContext;
    }
}
