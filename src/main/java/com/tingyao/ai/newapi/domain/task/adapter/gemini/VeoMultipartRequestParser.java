package com.tingyao.ai.newapi.domain.task.adapter.gemini;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.domain.task.model.TaskSubmitRequest;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Locale;
import org.springframework.stereotype.Component;

/** 将 Veo 所需的 multipart 字段转换为统一 JSON 请求。 */
@Component
public class VeoMultipartRequestParser {

    private static final int MAX_IMAGE_SIZE = 20 * 1024 * 1024;

    private final ObjectMapper objectMapper;

    public VeoMultipartRequestParser(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public ObjectNode parse(TaskSubmitRequest request) {
        String boundary = boundary(request);
        String body = new String(request.getBodyBytes(), StandardCharsets.ISO_8859_1);
        ObjectNode root = objectMapper.createObjectNode();
        String delimiter = "--" + boundary;
        for (String part : body.split(java.util.regex.Pattern.quote(delimiter))) {
            readPart(part, root);
        }
        return root;
    }

    private void readPart(String part, ObjectNode root) {
        int separator = part.indexOf("\r\n\r\n");
        if (separator < 0) {
            return;
        }
        String headers = part.substring(0, separator);
        String name = extractHeaderValue(headers, "name");
        if (name.isBlank()) {
            return;
        }
        String value = trimPartSuffix(part.substring(separator + 4));
        if ("input_reference".equals(name) && headers.toLowerCase(Locale.ROOT).contains("filename=")) {
            byte[] image = value.getBytes(StandardCharsets.ISO_8859_1);
            if (image.length > MAX_IMAGE_SIZE) {
                throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Veo input reference exceeds 20 MB");
            }
            String contentType = header(headers, "Content-Type");
            root.put("image", "data:" + (contentType.isBlank() ? "application/octet-stream" : contentType)
                    + ";base64," + Base64.getEncoder().encodeToString(image));
            return;
        }
        if ("prompt".equals(name) || "model".equals(name) || "size".equals(name)
                || "seconds".equals(name) || "duration".equals(name)) {
            root.put(name, value);
        }
    }

    private String boundary(TaskSubmitRequest request) {
        String contentType = request.getHeaders().entrySet().stream()
                .filter(entry -> "content-type".equalsIgnoreCase(entry.getKey()))
                .map(java.util.Map.Entry::getValue).findFirst().orElse("");
        int boundaryIndex = contentType.toLowerCase(Locale.ROOT).indexOf("boundary=");
        if (boundaryIndex < 0 || request.getBodyBytes() == null) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Veo multipart request is invalid");
        }
        String value = contentType.substring(boundaryIndex + 9).trim();
        return value.startsWith("\"") && value.endsWith("\"") ? value.substring(1, value.length() - 1) : value;
    }

    private String extractHeaderValue(String headers, String attribute) {
        String marker = attribute + "=\"";
        int start = headers.indexOf(marker);
        if (start < 0) return "";
        int valueStart = start + marker.length();
        int end = headers.indexOf('"', valueStart);
        return end < 0 ? "" : headers.substring(valueStart, end);
    }

    private String header(String headers, String name) {
        for (String line : headers.split("\r\n")) {
            if (line.regionMatches(true, 0, name + ":", 0, name.length() + 1)) {
                return line.substring(name.length() + 1).trim();
            }
        }
        return "";
    }

    private String trimPartSuffix(String value) {
        return value.endsWith("\r\n") ? value.substring(0, value.length() - 2) : value;
    }
}
