package com.tingyao.ai.newapi.infrastructure.security.ssrf;

import com.tingyao.ai.newapi.bootstrap.config.SsrfProperties;
import java.net.URI;
import java.util.HashSet;
import java.util.Set;
import org.springframework.stereotype.Component;

/** 出站请求前的纯 URL 结构校验，不进行网络连接。 */
@Component
public class SsrfUrlPolicy {

    private final SsrfProperties ssrfProperties;
    private final SsrfAddressPolicy ssrfAddressPolicy;

    public SsrfUrlPolicy(SsrfProperties ssrfProperties, SsrfAddressPolicy ssrfAddressPolicy) {
        this.ssrfProperties = ssrfProperties;
        this.ssrfAddressPolicy = ssrfAddressPolicy;
    }

    /** 校验协议、主机、userinfo 与端口，返回已标准化 URI。 */
    public URI validate(String rawUrl) {
        try {
            URI uri = new URI(rawUrl == null ? "" : rawUrl.trim());
            if (!"http".equalsIgnoreCase(uri.getScheme()) && !"https".equalsIgnoreCase(uri.getScheme())) {
                throw rejected("URL scheme is not allowed");
            }
            if (uri.getHost() == null || uri.getHost().isBlank()) {
                throw rejected("URL host is required");
            }
            // userinfo 容易造成日志和目标地址歧义，统一拒绝。
            if (uri.getUserInfo() != null) {
                throw rejected("URL user info is not allowed");
            }
            if (ssrfProperties.isEnabled()) {
                ssrfAddressPolicy.validateHost(uri.getHost());
            }
            if (ssrfProperties.isEnabled() && !isAllowedPort(uri)) {
                throw rejected("URL port is not allowed");
            }
            return uri.normalize();
        } catch (IllegalArgumentException exception) {
            throw exception;
        } catch (Exception exception) {
            throw rejected("URL is invalid");
        }
    }

    private boolean isAllowedPort(URI uri) {
        int port = uri.getPort();
        int effectivePort = port < 0 ? ("https".equalsIgnoreCase(uri.getScheme()) ? 443 : 80) : port;
        return allowedPorts().contains(effectivePort);
    }

    private Set<Integer> allowedPorts() {
        Set<Integer> ports = new HashSet<>();
        for (String rule : ssrfProperties.getAllowedPorts()) {
            addPortRule(ports, rule);
        }
        return ports;
    }

    private void addPortRule(Set<Integer> ports, String rule) {
        if (rule == null || rule.isBlank()) {
            return;
        }
        String[] parts = rule.trim().split("-", 2);
        int start = Integer.parseInt(parts[0].trim());
        int end = parts.length == 1 ? start : Integer.parseInt(parts[1].trim());
        if (start < 1 || end > 65535 || start > end) {
            throw rejected("SSRF port configuration is invalid");
        }
        for (int port = start; port <= end; port++) {
            ports.add(port);
        }
    }

    private IllegalArgumentException rejected(String message) {
        return new IllegalArgumentException(message);
    }
}
