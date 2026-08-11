package com.tingyao.ai.newapi.domain.uptime;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.domain.option.OptionService;
import com.tingyao.ai.newapi.domain.option.constant.ConsoleOptionKeys;
import com.tingyao.ai.newapi.domain.uptime.model.UptimeKumaGroupConfig;
import java.util.ArrayList;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/** 解析 Go console_setting 中的 Uptime Kuma 分组。 */
@Component
public class UptimeKumaSettingsResolver {

    /** 配置解析日志。 */
    private static final Logger LOGGER = LoggerFactory.getLogger(UptimeKumaSettingsResolver.class);

    private final OptionService optionService;
    private final ObjectMapper objectMapper;

    public UptimeKumaSettingsResolver(OptionService optionService, ObjectMapper objectMapper) {
        this.optionService = optionService;
        this.objectMapper = objectMapper;
    }

    public List<UptimeKumaGroupConfig> resolve() {
        String rawGroups = optionService.getValue(ConsoleOptionKeys.UPTIME_KUMA_GROUPS).orElse("");
        if (rawGroups.isEmpty()) {
            return List.of();
        }
        try {
            JsonNode rootNode = objectMapper.readTree(rawGroups);
            if (!rootNode.isArray()) {
                return List.of();
            }
            return mapGroups(rootNode);
        } catch (Exception exception) {
            LOGGER.warn("Failed to parse Uptime Kuma groups, using empty configuration");
            return List.of();
        }
    }

    private List<UptimeKumaGroupConfig> mapGroups(JsonNode rootNode) {
        List<UptimeKumaGroupConfig> groups = new ArrayList<>();
        for (JsonNode groupNode : rootNode) {
            // 非对象元素按空分组保留位置，对齐 Go 忽略反序列化错误后的切片行为。
            groups.add(new UptimeKumaGroupConfig(
                    readText(groupNode, "url"),
                    readText(groupNode, "slug"),
                    readText(groupNode, "categoryName")));
        }
        return groups;
    }

    private String readText(JsonNode node, String fieldName) {
        if (!node.isObject()) {
            return "";
        }
        JsonNode valueNode = node.get(fieldName);
        return valueNode != null && valueNode.isTextual() ? valueNode.textValue() : "";
    }
}
