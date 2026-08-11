package com.tingyao.ai.newapi.domain.option;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

public class OptionSnapshot {

    private final Map<String, String> values;

    public OptionSnapshot(Map<String, String> values) {
        this.values = Collections.unmodifiableMap(new LinkedHashMap<>(values));
    }

    public static OptionSnapshot empty() {
        return new OptionSnapshot(Map.of());
    }

    public Map<String, String> getValues() {
        return values;
    }

    public String get(String key) {
        return values.get(key);
    }

    public boolean contains(String key) {
        return values.containsKey(key);
    }

    public Map<String, String> toMutableMap() {
        return new LinkedHashMap<>(values);
    }
}
