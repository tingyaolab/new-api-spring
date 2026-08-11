package com.tingyao.ai.newapi.web.dto.channel;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Getter;
import lombok.Setter;

import java.util.List;

@Getter
@Setter
public class ChannelUpstreamModelUpdateRequest {

    private Integer id;

    @JsonProperty("add_models")
    private List<String> addModels;

    @JsonProperty("remove_models")
    private List<String> removeModels;

    @JsonProperty("ignore_models")
    private List<String> ignoreModels;
}
