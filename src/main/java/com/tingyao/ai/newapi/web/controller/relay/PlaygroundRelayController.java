package com.tingyao.ai.newapi.web.controller.relay;

import com.tingyao.ai.newapi.common.context.AuthContext;
import com.tingyao.ai.newapi.common.context.AuthContextHolder;
import com.tingyao.ai.newapi.common.context.TokenContext;
import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.domain.relay.common.RelayHttpResponse;
import com.tingyao.ai.newapi.domain.relay.common.RelayStreamHttpResponse;
import com.tingyao.ai.newapi.domain.relay.common.ValidatedRelayChatRequest;
import com.tingyao.ai.newapi.domain.relay.helper.RelayChatRequestValidator;
import com.tingyao.ai.newapi.domain.relay.playground.PlaygroundRelayContextService;
import com.tingyao.ai.newapi.domain.relay.service.RelayOrchestrator;
import com.tingyao.ai.newapi.support.web.BodyStorageService;
import com.tingyao.ai.newapi.support.web.StoredRequestBody;
import com.tingyao.ai.newapi.web.annotation.UserAuth;
import com.tingyao.ai.newapi.web.controller.relay.support.RelayResponseEntityBuilder;
import jakarta.servlet.http.HttpServletRequest;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;

/** Playground 聊天入口，仅补齐会话上下文后复用标准 Relay 编排。 */
@RestController
public class PlaygroundRelayController {

    private final BodyStorageService bodyStorageService;
    private final RelayChatRequestValidator relayChatRequestValidator;
    private final PlaygroundRelayContextService playgroundRelayContextService;
    private final RelayOrchestrator relayOrchestrator;

    public PlaygroundRelayController(BodyStorageService bodyStorageService,
                                     RelayChatRequestValidator relayChatRequestValidator,
                                     PlaygroundRelayContextService playgroundRelayContextService,
                                     RelayOrchestrator relayOrchestrator) {
        this.bodyStorageService = bodyStorageService;
        this.relayChatRequestValidator = relayChatRequestValidator;
        this.playgroundRelayContextService = playgroundRelayContextService;
        this.relayOrchestrator = relayOrchestrator;
    }

    @UserAuth
    @PostMapping("/pg/chat/completions")
    public ResponseEntity<StreamingResponseBody> chatCompletions(HttpServletRequest request) {
        // UserAuth 拦截器已在请求进入控制器前写入会话身份。
        AuthContext authContext = requireAuthContext();
        if (authContext.isUseAccessToken()) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "暂不支持使用 access token");
        }

        try (StoredRequestBody storedRequestBody = bodyStorageService.store(
                request,
                relayChatRequestValidator.resolveMaxRequestBodyBytes()
        )) {
            // 复用聊天校验，但仅 Playground 请求允许携带 group。
            ValidatedRelayChatRequest validatedRequest = relayChatRequestValidator.validatePlayground(storedRequestBody)
                    .withRequestContext(request.getRequestURI(), captureRequestHeaders(request));
            TokenContext temporaryTokenContext = playgroundRelayContextService.create(
                    authContext,
                    validatedRequest.getRequest().getGroup()
            );
            if (Boolean.TRUE.equals(validatedRequest.getRequest().getStream())) {
                // Relay 编排负责 SSE 生命周期和流式结算，控制器不自行消费响应流。
                RelayStreamHttpResponse relayStreamHttpResponse = relayOrchestrator.relayStreamChatCompletion(
                        temporaryTokenContext,
                        validatedRequest
                );
                return RelayResponseEntityBuilder.from(relayStreamHttpResponse);
            }
            RelayHttpResponse relayHttpResponse = relayOrchestrator.relayChatCompletion(
                    temporaryTokenContext,
                    validatedRequest
            );
            return RelayResponseEntityBuilder.from(relayHttpResponse);
        }
    }

    private AuthContext requireAuthContext() {
        AuthContext authContext = AuthContextHolder.get();
        if (authContext == null) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED, "Authentication required");
        }
        return authContext;
    }

    private Map<String, String> captureRequestHeaders(HttpServletRequest request) {
        Map<String, String> headers = new LinkedHashMap<>();
        request.getHeaderNames().asIterator().forEachRemaining(name -> headers.put(name, request.getHeader(name)));
        return headers;
    }
}
