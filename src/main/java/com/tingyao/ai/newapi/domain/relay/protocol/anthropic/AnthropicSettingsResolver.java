package com.tingyao.ai.newapi.domain.relay.protocol.anthropic;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.domain.option.OptionService;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.Set;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Service;

/** 读取 Go claude 配置中的默认输出长度与按模型追加请求头。 */
@Service
public class AnthropicSettingsResolver {

    private static final String DEFAULT_MAX_TOKENS_OPTION = "claude.default_max_tokens";
    private static final String MODEL_HEADERS_OPTION = "claude.model_headers_settings";
    private static final int DEFAULT_MAX_TOKENS = 8192;

    private final OptionService optionService;
    private final ObjectMapper objectMapper;

    public AnthropicSettingsResolver(OptionService optionService, ObjectMapper objectMapper) {
        this.optionService = optionService;
        this.objectMapper = objectMapper;
    }

    public int resolveDefaultMaxTokens(String model) {
        JsonNode settings = readOption(DEFAULT_MAX_TOKENS_OPTION);
        Integer configuredValue = readConfiguredInteger(settings.get(model));
        if (configuredValue != null) {
            return configuredValue;
        }
        configuredValue = readConfiguredInteger(settings.get("default"));
        return configuredValue == null ? DEFAULT_MAX_TOKENS : configuredValue;
    }

    public void appendModelHeaders(String model, HttpHeaders headers) {
        JsonNode modelHeaders = readOption(MODEL_HEADERS_OPTION).path(model);
        if (!modelHeaders.isObject()) {
            return;
        }
        Iterator<java.util.Map.Entry<String, JsonNode>> fields = modelHeaders.fields();
        while (fields.hasNext()) {
            java.util.Map.Entry<String, JsonNode> field = fields.next();
            Set<String> values = collectHeaderValues(headers.get(field.getKey()), field.getValue());
            if (!values.isEmpty()) {
                headers.set(field.getKey(), String.join(",", values));
            }
        }
    }

    private JsonNode readOption(String optionKey) {
        String value = optionService.getValue(optionKey).orElse("");
        if (value.isBlank()) {
            return objectMapper.createObjectNode();
        }
        try {
            JsonNode rootNode = objectMapper.readTree(value);
            return rootNode != null && rootNode.isObject() ? rootNode : objectMapper.createObjectNode();
        } catch (Exception exception) {
            // 配置损坏时回退 Go 默认值，不能阻断已存在的渠道请求。
            return objectMapper.createObjectNode();
        }
    }

    private Integer readConfiguredInteger(JsonNode value) {
        if (value == null || !value.isIntegralNumber() || !value.canConvertToInt()) {
            return null;
        }
        return value.intValue();
    }

    private Set<String> collectHeaderValues(java.util.List<String> existingValues, JsonNode configuredValues) {
        Set<String> values = new LinkedHashSet<>();
        // Go 先保留客户端 beta，再合并模型配置并按首次出现顺序去重。
        if (existingValues != null) {
            existingValues.forEach(value -> addHeaderValues(values, value));
        }
        if (configuredValues.isArray()) {
            configuredValues.forEach(value -> addHeaderValues(values, value.asText("")));
        } else {
            addHeaderValues(values, configuredValues.asText(""));
        }
        return values;
    }

    private void addHeaderValues(Set<String> values, String rawValue) {
        if (rawValue == null || rawValue.isBlank()) {
            return;
        }
        for (String value : rawValue.split(",")) {
            String normalizedValue = value.trim();
            if (!normalizedValue.isEmpty()) {
                values.add(normalizedValue);
            }
        }
    }
}
