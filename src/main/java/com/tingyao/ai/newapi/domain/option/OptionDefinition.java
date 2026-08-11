package com.tingyao.ai.newapi.domain.option;

import java.util.Objects;
import java.util.Set;

public class OptionDefinition {

    private final String key;
    private final String envKey;
    private final String defaultValue;
    private final boolean required;
    private final boolean sensitive;
    private final String description;
    private final Set<String> allowedValues;

    private OptionDefinition(Builder builder) {
        this.key = builder.key;
        this.envKey = builder.envKey;
        this.defaultValue = builder.defaultValue;
        this.required = builder.required;
        this.sensitive = builder.sensitive;
        this.description = builder.description;
        this.allowedValues = builder.allowedValues;
    }

    public static Builder builder(String key) {
        return new Builder(key);
    }

    public String getKey() {
        return key;
    }

    public String getEnvKey() {
        return envKey;
    }

    public String getDefaultValue() {
        return defaultValue;
    }

    public boolean isRequired() {
        return required;
    }

    public boolean isSensitive() {
        return sensitive;
    }

    public String getDescription() {
        return description;
    }

    public Set<String> getAllowedValues() {
        return allowedValues;
    }

    public boolean hasAllowedValues() {
        return allowedValues != null && !allowedValues.isEmpty();
    }

    public static class Builder {

        private final String key;
        private String envKey;
        private String defaultValue;
        private boolean required;
        private boolean sensitive;
        private String description = "";
        private Set<String> allowedValues = Set.of();

        private Builder(String key) {
            this.key = Objects.requireNonNull(key, "key must not be null");
        }

        public Builder envKey(String envKey) {
            this.envKey = envKey;
            return this;
        }

        public Builder defaultValue(String defaultValue) {
            this.defaultValue = defaultValue;
            return this;
        }

        public Builder required(boolean required) {
            this.required = required;
            return this;
        }

        public Builder sensitive(boolean sensitive) {
            this.sensitive = sensitive;
            return this;
        }

        public Builder description(String description) {
            this.description = description;
            return this;
        }

        public Builder allowedValues(Set<String> allowedValues) {
            this.allowedValues = allowedValues;
            return this;
        }

        public OptionDefinition build() {
            return new OptionDefinition(this);
        }
    }
}
