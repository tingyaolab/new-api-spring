package com.tingyao.ai.newapi.domain.relay.override;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Service;

import java.net.http.HttpRequest;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

@Service
public class HeaderOverrideEngine {

    private static final Set<String> PASSTHROUGH_DENYLIST = Set.of(
            "connection", "keep-alive", "proxy-authenticate", "proxy-authorization", "te", "trailer",
            "transfer-encoding", "upgrade", "cookie", "host", "content-length", "accept-encoding",
            "authorization", "x-api-key", "x-goog-api-key"
    );

    private final ObjectMapper objectMapper;

    public HeaderOverrideEngine(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    /**
     * 透传先执行，显式配置后执行。
     * 直配规则因此拥有最终优先级。
     */
    public Map<String, String> resolve(String configuredOverride,
                                       Map<String, String> runtimeHeaders,
                                       Map<String, String> clientHeaders,
                                       String channelKey,
                                       boolean channelTest) {
        return resolve(configuredOverride, runtimeHeaders, clientHeaders, channelKey, channelTest, false);
    }

    public Map<String, String> resolve(String configuredOverride,
                                       Map<String, String> runtimeHeaders,
                                       Map<String, String> clientHeaders,
                                       String channelKey,
                                       boolean channelTest,
                                       boolean runtimeHeadersFinal) {
        Map<String, String> resolvedHeaders = new LinkedHashMap<>();
        if (runtimeHeadersFinal) {
            // 参数覆盖运行时集合已包含渠道原配置，必须作为最终规则源解析。
            ObjectNode overrideNode = objectMapper.valueToTree(
                    runtimeHeaders == null ? Map.of() : runtimeHeaders);
            applyPassthroughRules(resolvedHeaders, overrideNode, clientHeaders, channelTest);
            applyExplicitOverrides(resolvedHeaders, overrideNode, clientHeaders, channelKey, channelTest);
            return resolvedHeaders;
        }
        applyRuntimeHeaders(resolvedHeaders, runtimeHeaders);
        if (configuredOverride == null || configuredOverride.isBlank()) {
            return resolvedHeaders;
        }
        ObjectNode overrideNode = readObject(configuredOverride);
        applyPassthroughRules(resolvedHeaders, overrideNode, clientHeaders, channelTest);
        applyExplicitOverrides(resolvedHeaders, overrideNode, clientHeaders, channelKey, channelTest);
        return resolvedHeaders;
    }

    public void apply(HttpHeaders headers, Map<String, String> resolvedHeaders) {
        resolvedHeaders.forEach(headers::set);
    }

    public void apply(HttpRequest.Builder requestBuilder, Map<String, String> resolvedHeaders) {
        resolvedHeaders.forEach(requestBuilder::setHeader);
    }

    private void applyRuntimeHeaders(Map<String, String> resolvedHeaders, Map<String, String> runtimeHeaders) {
        if (runtimeHeaders == null) {
            return;
        }
        runtimeHeaders.forEach((name, value) -> {
            if (name != null && !name.isBlank() && value != null && !value.isBlank()) {
                resolvedHeaders.put(normalize(name), value);
            }
        });
    }

    /**
     * 透传仅用于客户端可控扩展头。
     * 危险头统一在这里过滤。
     */
    private void applyPassthroughRules(Map<String, String> resolvedHeaders,
                                       ObjectNode overrideNode,
                                       Map<String, String> clientHeaders,
                                       boolean channelTest) {
        if (channelTest || clientHeaders == null || clientHeaders.isEmpty()) {
            return;
        }
        boolean passAll = false;
        List<Pattern> patterns = new ArrayList<>();
        var fields = overrideNode.fields();
        while (fields.hasNext()) {
            Map.Entry<String, JsonNode> field = fields.next();
            String ruleName = normalize(field.getKey());
            if ("*".equals(ruleName)) {
                passAll = true;
                continue;
            }
            String expression = regexExpression(ruleName);
            if (expression != null) {
                if (expression.isBlank()) {
                    throw invalid("header passthrough regex is empty");
                }
                try {
                    patterns.add(Pattern.compile(expression));
                } catch (Exception exception) {
                    throw invalid("header passthrough regex is invalid");
                }
            }
        }
        if (!passAll && patterns.isEmpty()) {
            return;
        }
        for (Map.Entry<String, String> clientHeader : clientHeaders.entrySet()) {
            String headerName = normalize(clientHeader.getKey());
            String headerValue = clientHeader.getValue();
            if (isUnsafePassthroughHeader(headerName) || headerValue == null || headerValue.isBlank()) {
                continue;
            }
            if (passAll || patterns.stream().anyMatch(pattern -> pattern.matcher(clientHeader.getKey()).find())) {
                resolvedHeaders.put(headerName, headerValue.trim());
            }
        }
    }

    private void applyExplicitOverrides(Map<String, String> resolvedHeaders,
                                        ObjectNode overrideNode,
                                        Map<String, String> clientHeaders,
                                        String channelKey,
                                        boolean channelTest) {
        var fields = overrideNode.fields();
        while (fields.hasNext()) {
            Map.Entry<String, JsonNode> field = fields.next();
            if (isPassthroughRule(field.getKey())) {
                continue;
            }
            if (!field.getValue().isTextual()) {
                throw invalid("header value must be a string");
            }
            String headerName = normalize(field.getKey());
            if (headerName.isBlank()) {
                continue;
            }
            String value = resolveValue(field.getValue().textValue(), clientHeaders, channelKey, channelTest);
            if (value != null && !value.isBlank()) {
                // Explicit values deliberately run after generated credentials and passthrough rules.
                resolvedHeaders.put(headerName, value);
            }
        }
    }

    /**
     * client_header 不支持插值拼接。
     * 这样不会解释用户提供的内容。
     */
    private String resolveValue(String template,
                                Map<String, String> clientHeaders,
                                String channelKey,
                                boolean channelTest) {
        String trimmed = template == null ? "" : template.trim();
        if (trimmed.startsWith("{client_header:")) {
            if (!trimmed.endsWith("}") || trimmed.indexOf('}') != trimmed.length() - 1) {
                throw invalid("client_header placeholder must occupy the full value");
            }
            if (channelTest) {
                return null;
            }
            String name = trimmed.substring("{client_header:".length(), trimmed.length() - 1).trim();
            if (name.isEmpty()) {
                throw invalid("client_header placeholder name is empty");
            }
            return findClientHeader(clientHeaders, name);
        }
        String resolved = template == null ? "" : template.replace("{api_key}", channelKey == null ? "" : channelKey);
        return resolved.trim().isEmpty() ? null : resolved;
    }

    private String findClientHeader(Map<String, String> clientHeaders, String name) {
        if (clientHeaders == null) {
            throw invalid("request headers are unavailable");
        }
        return clientHeaders.entrySet().stream()
                .filter(entry -> entry.getKey().equalsIgnoreCase(name))
                .map(Map.Entry::getValue)
                .filter(value -> value != null && !value.isBlank())
                .findFirst()
                .orElse(null);
    }

    private ObjectNode readObject(String json) {
        try {
            JsonNode node = objectMapper.readTree(json);
            if (node instanceof ObjectNode objectNode) {
                return objectNode;
            }
            throw invalid("header override must be a JSON object");
        } catch (BusinessException exception) {
            throw exception;
        } catch (Exception exception) {
            throw invalid("header override is invalid JSON");
        }
    }

    /**
     * 规则键不产生实际出站 header。
     * 其值仅作为透传开关存在。
     */
    private boolean isPassthroughRule(String headerName) {
        String normalized = normalize(headerName);
        return "*".equals(normalized) || regexExpression(normalized) != null;
    }

    private String regexExpression(String headerName) {
        if (headerName.startsWith("re:")) {
            return headerName.substring(3).trim();
        }
        if (headerName.startsWith("regex:")) {
            return headerName.substring(6).trim();
        }
        return null;
    }

    private boolean isUnsafePassthroughHeader(String headerName) {
        return PASSTHROUGH_DENYLIST.contains(headerName) || headerName.startsWith("sec-websocket-");
    }

    /**
     * 透传比较采用不区分大小写的名称。
     * 保证 Servlet 与 HTTP 客户端一致。
     */
    private String normalize(String headerName) {
        return headerName == null ? "" : headerName.trim().toLowerCase(Locale.ROOT);
    }

    private BusinessException invalid(String message) {
        return new BusinessException(ErrorCode.INVALID_ARGUMENT, "Channel header override invalid: " + message);
    }
}
