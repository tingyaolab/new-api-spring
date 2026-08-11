package com.tingyao.ai.newapi.domain.channel;

import java.util.Objects;

final class ChannelCacheKey {

    private final String group;
    private final String model;

    ChannelCacheKey(String group, String model) {
        this.group = group;
        this.model = model;
    }

    String getGroup() {
        return group;
    }

    String getModel() {
        return model;
    }

    @Override
    public boolean equals(Object object) {
        if (this == object) {
            return true;
        }
        if (!(object instanceof ChannelCacheKey that)) {
            return false;
        }
        return Objects.equals(group, that.group) && Objects.equals(model, that.model);
    }

    @Override
    public int hashCode() {
        return Objects.hash(group, model);
    }
}
