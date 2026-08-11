package com.tingyao.ai.newapi.domain.security.turnstile;

import com.tingyao.ai.newapi.domain.option.OptionService;
import com.tingyao.ai.newapi.support.web.ClientIpResolver;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/** 复刻 Go TurnstileCheck 的配置开关、session 缓存和失败响应语义。 */
@Service
public class TurnstileVerificationService {

    private static final Logger log = LoggerFactory.getLogger(TurnstileVerificationService.class);
    private static final String OPTION_ENABLED = "TurnstileCheckEnabled";
    private static final String OPTION_SECRET_KEY = "TurnstileSecretKey";
    private static final String SESSION_KEY = "turnstile";

    private final OptionService optionService;
    private final TurnstileVerificationClient verificationClient;
    private final ClientIpResolver clientIpResolver;

    public TurnstileVerificationService(OptionService optionService,
                                        TurnstileVerificationClient verificationClient,
                                        ClientIpResolver clientIpResolver) {
        this.optionService = optionService;
        this.verificationClient = verificationClient;
        this.clientIpResolver = clientIpResolver;
    }

    /** token 仅从 Go 对应的 query 参数读取，不接受同名请求头。 */
    public TurnstileVerificationResult verify(HttpServletRequest request) {
        if (!isEnabled()) {
            return TurnstileVerificationResult.success();
        }
        HttpSession existingSession = request.getSession(false);
        if (existingSession != null && existingSession.getAttribute(SESSION_KEY) != null) {
            // Go 只判断标记是否存在，不重复校验已通过的同一会话。
            return TurnstileVerificationResult.success();
        }

        String token = request.getParameter("turnstile");
        if (token == null || token.isEmpty()) {
            return TurnstileVerificationResult.failure("Turnstile token 为空");
        }

        try {
            boolean verified = verificationClient.verify(
                    optionService.getValue(OPTION_SECRET_KEY).orElse(""),
                    token,
                    clientIpResolver.resolve(request)
            );
            if (!verified) {
                return TurnstileVerificationResult.failure("Turnstile 校验失败，请刷新重试！");
            }
            // 成功结果写入 session，后续标记接口可直接放行。
            request.getSession(true).setAttribute(SESSION_KEY, true);
            return TurnstileVerificationResult.success();
        } catch (RuntimeException exception) {
            // 不记录 token、密钥或远端响应，只留下可定位的请求来源。
            log.warn("Turnstile verification request failed, clientIp={}, reason={}",
                    clientIpResolver.resolve(request), exception.getMessage());
            String message = exception.getMessage();
            return TurnstileVerificationResult.failure(
                    message == null || message.isBlank() ? "Turnstile 校验失败，请刷新重试！" : message
            );
        }
    }

    private boolean isEnabled() {
        String value = optionService.getValue(OPTION_ENABLED).orElse("false");
        return "true".equalsIgnoreCase(value.trim()) || "1".equals(value.trim());
    }

}
