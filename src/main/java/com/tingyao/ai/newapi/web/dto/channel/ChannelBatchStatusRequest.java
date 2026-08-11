package com.tingyao.ai.newapi.web.dto.channel;

import lombok.Getter;
import lombok.Setter;

import java.util.List;

@Getter
@Setter
public class ChannelBatchStatusRequest {

    private List<Integer> ids;
    private Integer status;
}
