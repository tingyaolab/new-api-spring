package com.tingyao.ai.newapi.domain.task.lifecycle;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class TaskUpstreamResponseSanitizerTest {

    @Test
    void removesVideoBase64AndTruncatesFallbackVideoField() {
        String longVideo = "x".repeat(300);
        byte[] response = ("{\"response\":{\"bytesBase64Encoded\":\"root-video\",\"video\":\""
                + longVideo + "\",\"videos\":[{\"bytesBase64Encoded\":\"child-video\"}]}}")
                .getBytes(StandardCharsets.UTF_8);

        String sanitized = new TaskUpstreamResponseSanitizer(new ObjectMapper()).sanitize(response);

        assertThat(sanitized).doesNotContain("root-video").doesNotContain("child-video");
        assertThat(sanitized).contains("x".repeat(256) + "...");
    }
}
