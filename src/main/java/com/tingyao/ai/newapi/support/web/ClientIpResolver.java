package com.tingyao.ai.newapi.support.web;

import com.tingyao.ai.newapi.support.util.IpLiteralParser;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Component;

/** 复刻当前 Go 使用的 Gin 1.9.1 ClientIP 解析规则。 */
@Component
public class ClientIpResolver {

    private static final String[] CLIENT_IP_HEADERS = {"X-Forwarded-For", "X-Real-IP"};

    public String resolve(HttpServletRequest request) {
        if (request == null) {
            return "";
        }
        String remoteIp = IpLiteralParser.normalize(request.getRemoteAddr());
        if (remoteIp.isEmpty()) {
            // Gin 在远端地址非法时不会继续信任转发头。
            return "";
        }
        for (String headerName : CLIENT_IP_HEADERS) {
            String headerIp = parseTrustedHeader(request.getHeader(headerName));
            if (headerIp != null) {
                return headerIp;
            }
        }
        return remoteIp;
    }

    private String parseTrustedHeader(String headerValue) {
        if (headerValue == null || headerValue.isEmpty()) {
            return null;
        }
        String[] items = headerValue.split(",", -1);
        // Gin 从右向左校验；当前 Go 信任所有代理，成功时最终返回首项。
        for (int index = items.length - 1; index >= 0; index--) {
            String candidate = items[index].trim();
            if (IpLiteralParser.parse(candidate) == null) {
                return null;
            }
        }
        return items[0].trim();
    }
}
