package com.tingyao.ai.newapi.support.auth;

import com.tingyao.ai.newapi.domain.token.auth.TokenAuthService;
import com.tingyao.ai.newapi.support.web.ClientIpResolver;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Service;
@Service
public class TaskContentAuthenticationService {

    private final UserSessionService userSessionService;
    private final TokenAuthService tokenAuthService;
    private final ClientIpResolver clientIpResolver;

    public TaskContentAuthenticationService(UserSessionService userSessionService,
                                            TokenAuthService tokenAuthService,
                                            ClientIpResolver clientIpResolver) {
        this.userSessionService = userSessionService;
        this.tokenAuthService = tokenAuthService;
        this.clientIpResolver = clientIpResolver;
    }

    public Integer authenticate(HttpServletRequest request) {
        return userSessionService.readEnabledUserId(request)
                .orElseGet(() -> authenticateToken(request));
    }

    private Integer authenticateToken(HttpServletRequest request) {
        return tokenAuthService.validate(
                        tokenAuthService.extractToken(request).orElse(null),
                        false,
                        clientIpResolver.resolve(request)
                )
                .getTokenEntity()
                .getUserId();
    }
}
