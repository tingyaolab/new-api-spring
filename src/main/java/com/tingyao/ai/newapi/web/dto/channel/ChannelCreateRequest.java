package com.tingyao.ai.newapi.web.dto.channel;

import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class ChannelCreateRequest {

    private String mode;
    private String multiKeyMode;
    private Boolean batchAddSetKeyPrefix2Name;
    private ChannelPayloadRequest channel;
}
