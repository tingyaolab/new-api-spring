package com.tingyao.ai.newapi.support.status.console;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.domain.option.OptionSnapshot;
import com.tingyao.ai.newapi.domain.option.constant.ConsoleOptionKeys;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;

/** 将 Console JSON 配置转换为公开状态响应内容。 */
@Component
public class ConsoleStatusContentResolver {

    private static final TypeReference<LinkedHashMap<String, Object>> MAP_TYPE = new TypeReference<>() {
    };

    private final ObjectMapper objectMapper;

    public ConsoleStatusContentResolver(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public List<Map<String, Object>> resolveApiInfo(OptionSnapshot optionSnapshot) {
        return resolveJsonArray(optionSnapshot.get(ConsoleOptionKeys.API_INFO));
    }

    public List<Map<String, Object>> resolveAnnouncements(OptionSnapshot optionSnapshot) {
        List<Map<String, Object>> announcements = resolveJsonArray(optionSnapshot.get(ConsoleOptionKeys.ANNOUNCEMENTS));
        if (announcements != null && announcements.size() > 1) {
            // List.sort 保持稳定性，与 Go 的 sort.SliceStable 一致。
            announcements.sort((left, right) -> getPublishTime(right).compareTo(getPublishTime(left)));
        }
        return announcements;
    }

    public List<Map<String, Object>> resolveFaq(OptionSnapshot optionSnapshot) {
        return resolveJsonArray(optionSnapshot.get(ConsoleOptionKeys.FAQ));
    }

    private List<Map<String, Object>> resolveJsonArray(String rawContent) {
        if (rawContent == null || rawContent.isEmpty()) {
            return new ArrayList<>();
        }
        try {
            JsonNode root = objectMapper.readTree(rawContent);
            if (root == null || !root.isArray()) {
                return null;
            }
            List<Map<String, Object>> items = new ArrayList<>();
            for (JsonNode item : root) {
                items.add(item.isObject() ? objectMapper.convertValue(item, MAP_TYPE) : null);
            }
            return items;
        } catch (Exception exception) {
            // Go 读取历史非法 JSON 时忽略反序列化错误并返回 nil。
            return null;
        }
    }

    private Instant getPublishTime(Map<String, Object> announcement) {
        if (announcement == null || !(announcement.get("publishDate") instanceof String publishDate)) {
            return Instant.MIN;
        }
        try {
            return OffsetDateTime.parse(publishDate, DateTimeFormatter.ISO_OFFSET_DATE_TIME).toInstant();
        } catch (DateTimeParseException exception) {
            return Instant.MIN;
        }
    }
}
