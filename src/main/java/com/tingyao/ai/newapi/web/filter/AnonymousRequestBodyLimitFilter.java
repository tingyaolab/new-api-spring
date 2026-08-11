package com.tingyao.ai.newapi.web.filter;

import com.tingyao.ai.newapi.bootstrap.config.NewApiProperties;
import com.tingyao.ai.newapi.support.web.CachedBodyHttpServletRequest;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Set;

/** 对匿名提交入口复刻 Go 的读取、限长和请求体回放行为。 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 7)
public class AnonymousRequestBodyLimitFilter extends OncePerRequestFilter {

    private static final Set<String> PROTECTED_PATHS = Set.of(
            "/api/setup",
            "/api/user/reset",
            "/api/oauth/email/bind",
            "/api/oauth/wechat/bind",
            "/api/stripe/webhook",
            "/api/creem/webhook",
            "/api/waffo/webhook",
            "/api/user/register",
            "/api/user/login",
            "/api/user/login/2fa",
            "/api/user/passkey/login/begin",
            "/api/user/passkey/login/finish",
            "/api/user/epay/notify",
            "/api/subscription/epay/notify",
            "/api/subscription/epay/return"
    );

    private final NewApiProperties newApiProperties;

    public AnonymousRequestBodyLimitFilter(NewApiProperties newApiProperties) {
        this.newApiProperties = newApiProperties;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !"POST".equalsIgnoreCase(request.getMethod()) || !isProtectedPath(request.getRequestURI());
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        long maxBytes = resolveMaxBytes();
        if (maxBytes <= 0L || request.getInputStream() == null) {
            filterChain.doFilter(request, response);
            return;
        }
        // 已声明超长时无需继续读取，响应状态仍与 Go 限流读取结果一致。
        if (request.getContentLengthLong() > maxBytes) {
            response.setStatus(HttpServletResponse.SC_REQUEST_ENTITY_TOO_LARGE);
            return;
        }

        try {
            // 读取后包装回放，避免 Spring MVC 后续绑定得到空请求体。
            byte[] body = readBody(request.getInputStream(), maxBytes);
            filterChain.doFilter(new CachedBodyHttpServletRequest(request, body), response);
        } catch (AnonymousRequestBodyTooLargeException exception) {
            response.setStatus(HttpServletResponse.SC_REQUEST_ENTITY_TOO_LARGE);
        } catch (IOException exception) {
            response.setStatus(HttpServletResponse.SC_BAD_REQUEST);
        }
    }

    private boolean isProtectedPath(String path) {
        if (PROTECTED_PATHS.contains(path)) {
            return true;
        }
        return path != null && path.matches("/api/waffo-pancake/webhook/[^/]+");
    }

    private long resolveMaxBytes() {
        int limitKb = newApiProperties.getSecurity().getAnonymousRequestBodyLimitKb();
        // Go 仅把负数视为配置异常并回退默认值，零仍可显式关闭限制。
        if (limitKb < 0) {
            limitKb = 512;
        }
        if (limitKb == 0) {
            return 0L;
        }
        // 源码配置单位为 KB，统一在过滤器边界转换为字节数。
        return Math.multiplyExact((long) limitKb, 1024L);
    }

    private byte[] readBody(InputStream inputStream, long maxBytes) throws IOException, AnonymousRequestBodyTooLargeException {
        ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
        byte[] buffer = new byte[8 * 1024];
        long totalBytes = 0L;
        int readBytes;
        while ((readBytes = inputStream.read(buffer)) != -1) {
            totalBytes += readBytes;
            if (totalBytes > maxBytes) {
                throw new AnonymousRequestBodyTooLargeException();
            }
            outputStream.write(buffer, 0, readBytes);
        }
        return outputStream.toByteArray();
    }

}
