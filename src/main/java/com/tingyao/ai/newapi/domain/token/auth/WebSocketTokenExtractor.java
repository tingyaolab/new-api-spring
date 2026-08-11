package com.tingyao.ai.newapi.domain.token.auth;

import jakarta.servlet.http.HttpServletRequest;
import java.util.Optional;
import org.springframework.stereotype.Component;

/** 统一提取 WebSocket 握手中的 Bearer、API Key 与 OpenAI 子协议令牌。 */
@Component
public class WebSocketTokenExtractor {

    private static final String INSECURE_API_KEY_PREFIX = "openai-insecure-api-key.";

    private final TokenAuthService tokenAuthService;

    public WebSocketTokenExtractor(TokenAuthService tokenAuthService) {
        this.tokenAuthService = tokenAuthService;
    }

    public Optional<String> extract(HttpServletRequest request) {
        String protocolHeader = request.getHeader("Sec-WebSocket-Protocol");
        if (protocolHeader != null && !protocolHeader.isBlank()) {
            for (String protocolPart : protocolHeader.split(",")) {
                String candidate = protocolPart.trim();
                if (candidate.startsWith(INSECURE_API_KEY_PREFIX)) {
                    String token = candidate.substring(INSECURE_API_KEY_PREFIX.length()).trim();
                    return token.isEmpty() ? Optional.empty() : Optional.of(token);
                }
            }
        }
        // 不复刻 Go 将整段子协议误当令牌的行为；仍允许合法 Bearer/x-api-key 兜底。
        return tokenAuthService.extractToken(request);
    }

    public boolean usesProtocolAuthentication(HttpServletRequest request) {
        String protocolHeader = request.getHeader("Sec-WebSocket-Protocol");
        if (protocolHeader == null || protocolHeader.isBlank()) {
            return false;
        }
        for (String protocolPart : protocolHeader.split(",")) {
            if (protocolPart.trim().startsWith(INSECURE_API_KEY_PREFIX)) {
                return true;
            }
        }
        return false;
    }
}
