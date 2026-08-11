package com.tingyao.ai.newapi.domain.channel.upstream;

import java.util.List;

public class ChannelUpstreamModelChange {

    private final List<String> addModels;
    private final List<String> removeModels;

    public ChannelUpstreamModelChange(List<String> addModels, List<String> removeModels) {
        this.addModels = addModels == null ? List.of() : List.copyOf(addModels);
        this.removeModels = removeModels == null ? List.of() : List.copyOf(removeModels);
    }

    public List<String> getAddModels() {
        return addModels;
    }

    public List<String> getRemoveModels() {
        return removeModels;
    }
}
