package com.tingyao.ai.newapi.domain.systemsetting;

import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;
import org.springframework.util.FileCopyUtils;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

@Component
public class DefaultModelRatioProvider {

    private static final String DEFAULT_MODEL_RATIO_RESOURCE = "defaults/model_ratio.json";

    public String getDefaultModelRatioJson() {
        ClassPathResource resource = new ClassPathResource(DEFAULT_MODEL_RATIO_RESOURCE);
        try (InputStreamReader reader = new InputStreamReader(resource.getInputStream(), StandardCharsets.UTF_8)) {
            return FileCopyUtils.copyToString(reader).trim();
        } catch (IOException exception) {
            throw new IllegalStateException("Failed to load default model ratio", exception);
        }
    }
}
