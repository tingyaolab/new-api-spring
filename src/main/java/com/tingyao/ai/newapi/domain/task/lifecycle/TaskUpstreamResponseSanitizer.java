package com.tingyao.ai.newapi.domain.task.lifecycle;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.nio.charset.StandardCharsets;
import org.springframework.stereotype.Component;

/** 脱敏任务上游响应中的大型视频 Base64 内容。 */
@Component
public class TaskUpstreamResponseSanitizer {

    private static final int MAX_VIDEO_BASE64_LENGTH = 256;

    private final ObjectMapper objectMapper;

    public TaskUpstreamResponseSanitizer(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public String sanitize(byte[] rawData) {
        if (rawData == null) {
            return null;
        }
        try {
            JsonNode root = objectMapper.readTree(rawData);
            if (root == null || !root.isObject()) {
                return new String(rawData, StandardCharsets.UTF_8);
            }
            JsonNode responseNode = root.path("response");
            if (responseNode instanceof ObjectNode response) {
                response.remove("bytesBase64Encoded");
                truncateVideoField(response);
                removeVideoBase64(response.path("videos"));
            }
            return objectMapper.writeValueAsString(root);
        } catch (Exception exception) {
            // 无法解析的历史上游响应保持原样，不能阻断终态推进。
            return new String(rawData, StandardCharsets.UTF_8);
        }
    }

    private void removeVideoBase64(JsonNode videosNode) {
        if (!(videosNode instanceof ArrayNode videos)) {
            return;
        }
        for (JsonNode videoNode : videos) {
            if (videoNode instanceof ObjectNode video) {
                video.remove("bytesBase64Encoded");
            }
        }
    }

    private void truncateVideoField(ObjectNode response) {
        JsonNode videoNode = response.get("video");
        if (videoNode == null || !videoNode.isTextual()) {
            return;
        }
        String video = videoNode.asText();
        if (video.length() > MAX_VIDEO_BASE64_LENGTH) {
            response.put("video", video.substring(0, MAX_VIDEO_BASE64_LENGTH) + "...");
        }
    }
}
