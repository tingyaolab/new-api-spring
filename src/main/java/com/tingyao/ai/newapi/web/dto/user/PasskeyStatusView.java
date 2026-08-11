package com.tingyao.ai.newapi.web.dto.user;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Getter;

import java.time.LocalDateTime;

@Getter
public class PasskeyStatusView {

    /** 是否已绑定 Passkey */
    private final boolean enabled;

    /** 最后一次使用时间 */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @JsonProperty("last_used_at")
    private final LocalDateTime lastUsedAt;

    public PasskeyStatusView(boolean enabled, LocalDateTime lastUsedAt) {
        this.enabled = enabled;
        this.lastUsedAt = lastUsedAt;
    }
}
