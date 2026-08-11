package com.tingyao.ai.newapi.domain.systemtask.runtime;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.domain.systemtask.model.SystemTask;
import org.springframework.stereotype.Service;
@Service
public class SystemTaskJsonService {

    private final ObjectMapper objectMapper;

    public SystemTaskJsonService(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public String writeJson(Object value) {
        if (value == null) {
            return "";
        }
        try {
            return objectMapper.writeValueAsString(value);
        } catch (Exception exception) {
            throw new IllegalArgumentException("Invalid system task JSON value", exception);
        }
    }

    public <T> T readJson(String json, Class<T> valueType) {
        try {
            T value = valueType.getDeclaredConstructor().newInstance();
            if (json == null || json.isBlank()) {
                return value;
            }
            return objectMapper.readValue(json, valueType);
        } catch (Exception exception) {
            throw new IllegalArgumentException("Invalid system task JSON payload", exception);
        }
    }

    public Object readJsonValue(String json) {
        if (json == null || json.isBlank()) {
            return null;
        }
        try {
            return objectMapper.readValue(json, Object.class);
        } catch (Exception exception) {
            return json;
        }
    }
}
