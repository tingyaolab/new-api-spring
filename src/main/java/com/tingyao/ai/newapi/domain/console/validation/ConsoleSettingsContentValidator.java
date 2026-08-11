package com.tingyao.ai.newapi.domain.console.validation;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.domain.option.constant.ConsoleOptionKeys;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.HashSet;
import java.util.Set;
import java.util.regex.Pattern;

/** 对齐 Go console_setting/validation.go 的控制台内容保存校验。 */
@Component
public class ConsoleSettingsContentValidator {

    private static final Pattern HTTP_URL_PATTERN = Pattern.compile(
            "^https?://(?:(?:[a-zA-Z0-9](?:[a-zA-Z0-9-]{0,61}[a-zA-Z0-9])?\\.)*"
                    + "[a-zA-Z0-9](?:[a-zA-Z0-9-]{0,61}[a-zA-Z0-9])?|"
                    + "(?:(?:25[0-5]|2[0-4][0-9]|[01]?[0-9][0-9]?)\\.){3}"
                    + "(?:25[0-5]|2[0-4][0-9]|[01]?[0-9][0-9]?))"
                    + "(?::[0-9]{1,5})?(?:/.*)?\\z");
    private static final Pattern SLUG_PATTERN = Pattern.compile("^[a-zA-Z0-9_-]+$");
    private static final Pattern RFC3339_PATTERN = Pattern.compile(
            "^\\d{4}-\\d{2}-\\d{2}T\\d{2}:\\d{2}:\\d{2}(?:[.,]\\d+)?(?:Z|[+-]\\d{2}:\\d{2})$");
    private static final Set<String> API_INFO_COLORS = Set.of(
            "blue", "green", "cyan", "purple", "pink", "red", "orange", "amber", "yellow", "lime",
            "light-green", "teal", "light-blue", "indigo", "violet", "grey", "slate");
    private static final Set<String> ANNOUNCEMENT_TYPES = Set.of(
            "default", "ongoing", "success", "warning", "error");
    private static final String[] DANGEROUS_CONTENT_MARKERS = {
            "<script", "<iframe", "javascript:", "onload=", "onerror=", "onclick="
    };

    private final ObjectMapper objectMapper;

    public ConsoleSettingsContentValidator(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public boolean isValid(String key, String value) {
        // Go 仅将精确空字符串作为空配置接受，纯空白仍会进入 JSON 解析失败路径。
        if (value == null || value.isEmpty()) {
            return true;
        }
        JsonNode items = readArray(value);
        if (items == null) {
            return false;
        }
        if (ConsoleOptionKeys.API_INFO.equals(key)) {
            return isApiInfoValid(items);
        }
        if (ConsoleOptionKeys.ANNOUNCEMENTS.equals(key)) {
            return areAnnouncementsValid(items);
        }
        if (ConsoleOptionKeys.FAQ.equals(key)) {
            return isFaqValid(items);
        }
        if (ConsoleOptionKeys.UPTIME_KUMA_GROUPS.equals(key)) {
            return areUptimeKumaGroupsValid(items);
        }
        return false;
    }

    private JsonNode readArray(String value) {
        try {
            JsonNode rootNode = objectMapper.readTree(value);
            if (rootNode == null) {
                return null;
            }
            // json.Unmarshal 到切片时，JSON null 表示空切片。
            if (rootNode.isNull()) {
                return objectMapper.createArrayNode();
            }
            return rootNode.isArray() ? rootNode : null;
        } catch (Exception exception) {
            return null;
        }
    }

    private boolean isApiInfoValid(JsonNode items) {
        // Go 对 API 信息的数组上限为 50。
        if (items.size() > 50) {
            return false;
        }
        for (JsonNode item : items) {
            if (!item.isObject()) {
                return false;
            }
            String url = requiredText(item, "url");
            String route = requiredText(item, "route");
            String description = requiredText(item, "description");
            String color = requiredText(item, "color");
            if (url == null || route == null || description == null || color == null) {
                return false;
            }
            if (!isHttpUrlValid(url) || byteLength(url) > 500 || byteLength(route) > 100
                    || byteLength(description) > 200 || !API_INFO_COLORS.contains(color)) {
                return false;
            }
            if (containsDangerousContent(route) || containsDangerousContent(description)) {
                return false;
            }
        }
        return true;
    }

    private boolean areAnnouncementsValid(JsonNode items) {
        // 公告 type、extra 仅在它们是字符串时才进一步限制。
        if (items.size() > 100) {
            return false;
        }
        for (JsonNode item : items) {
            if (!item.isObject()) {
                return false;
            }
            String content = requiredText(item, "content");
            String publishDate = requiredText(item, "publishDate");
            if (content == null || publishDate == null || !isRfc3339(publishDate) || byteLength(content) > 500) {
                return false;
            }
            if (item.has("type") && item.get("type").isTextual()
                    && !ANNOUNCEMENT_TYPES.contains(item.get("type").textValue())) {
                return false;
            }
            if (item.has("extra") && item.get("extra").isTextual()
                    && byteLength(item.get("extra").textValue()) > 200) {
                return false;
            }
        }
        return true;
    }

    private boolean isFaqValid(JsonNode items) {
        // FAQ 问答均为必填字符串，长度按 UTF-8 字节而不是字符数计算。
        if (items.size() > 100) {
            return false;
        }
        for (JsonNode item : items) {
            if (!item.isObject()) {
                return false;
            }
            String question = requiredText(item, "question");
            String answer = requiredText(item, "answer");
            if (question == null || answer == null || byteLength(question) > 200 || byteLength(answer) > 1000) {
                return false;
            }
        }
        return true;
    }

    private boolean areUptimeKumaGroupsValid(JsonNode items) {
        // 分类名称去重使用 Go map 的精确字符串语义，大小写敏感。
        if (items.size() > 20) {
            return false;
        }
        Set<String> categoryNames = new HashSet<>();
        for (JsonNode item : items) {
            if (!item.isObject()) {
                return false;
            }
            String categoryName = requiredText(item, "categoryName");
            String url = requiredText(item, "url");
            String slug = requiredText(item, "slug");
            String description = optionalText(item, "description");
            if (categoryName == null || url == null || slug == null || !categoryNames.add(categoryName)) {
                return false;
            }
            if (!isHttpUrlValid(url) || byteLength(categoryName) > 50 || byteLength(url) > 500
                    || byteLength(slug) > 100 || byteLength(description) > 200 || !SLUG_PATTERN.matcher(slug).matches()) {
                return false;
            }
            if (containsDangerousContent(categoryName) || containsDangerousContent(description)) {
                return false;
            }
        }
        return true;
    }

    private String requiredText(JsonNode item, String fieldName) {
        JsonNode fieldValue = item.get(fieldName);
        if (fieldValue == null || !fieldValue.isTextual() || fieldValue.textValue().isEmpty()) {
            return null;
        }
        return fieldValue.textValue();
    }

    private String optionalText(JsonNode item, String fieldName) {
        JsonNode fieldValue = item.get(fieldName);
        return fieldValue != null && fieldValue.isTextual() ? fieldValue.textValue() : "";
    }

    private boolean isHttpUrlValid(String value) {
        // 正则复现 Go 规则；额外检查百分号转义以模拟 url.Parse 的失败条件。
        return HTTP_URL_PATTERN.matcher(value).matches() && hasOnlyValidPercentEscapes(value);
    }

    private boolean hasOnlyValidPercentEscapes(String value) {
        for (int index = 0; index < value.length(); index++) {
            if (value.charAt(index) != '%') {
                continue;
            }
            if (index + 2 >= value.length() || !isHex(value.charAt(index + 1)) || !isHex(value.charAt(index + 2))) {
                return false;
            }
            index += 2;
        }
        return true;
    }

    private boolean isRfc3339(String value) {
        // 先限制 RFC3339 的秒和时区，再交给时间解析器检查真实日期范围。
        if (!RFC3339_PATTERN.matcher(value).matches()) {
            return false;
        }
        try {
            OffsetDateTime.parse(value.replace(',', '.'), DateTimeFormatter.ISO_OFFSET_DATE_TIME);
            return true;
        } catch (DateTimeParseException exception) {
            return false;
        }
    }

    private boolean containsDangerousContent(String value) {
        String normalizedValue = value.toLowerCase(java.util.Locale.ROOT);
        for (String marker : DANGEROUS_CONTENT_MARKERS) {
            if (normalizedValue.contains(marker)) {
                return true;
            }
        }
        return false;
    }

    private int byteLength(String value) {
        // Go 的 len(string) 返回 UTF-8 字节数。
        return value.getBytes(StandardCharsets.UTF_8).length;
    }

    private boolean isHex(char value) {
        return (value >= '0' && value <= '9') || (value >= 'a' && value <= 'f') || (value >= 'A' && value <= 'F');
    }
}
