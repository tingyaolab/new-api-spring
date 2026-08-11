package com.tingyao.ai.newapi.web.dto.channel;

import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class ChannelUpdateRequest extends ChannelPayloadRequest {

    private String keyMode;
    private String multiKeyMode;
}
