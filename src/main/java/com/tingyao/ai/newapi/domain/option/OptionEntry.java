package com.tingyao.ai.newapi.domain.option;

public class OptionEntry {

    private final String key;
    private final String value;
    private final boolean defined;
    private final boolean required;
    private final boolean sensitive;
    private final boolean hasDefaultValue;
    private final String description;

    public OptionEntry(String key,
                       String value,
                       boolean defined,
                       boolean required,
                       boolean sensitive,
                       boolean hasDefaultValue,
                       String description) {
        this.key = key;
        this.value = value;
        this.defined = defined;
        this.required = required;
        this.sensitive = sensitive;
        this.hasDefaultValue = hasDefaultValue;
        this.description = description;
    }

    public String getKey() {
        return key;
    }

    public String getValue() {
        return value;
    }

    public boolean isDefined() {
        return defined;
    }

    public boolean isRequired() {
        return required;
    }

    public boolean isSensitive() {
        return sensitive;
    }

    public boolean isHasDefaultValue() {
        return hasDefaultValue;
    }

    public String getDescription() {
        return description;
    }
}
