package com.tingyao.ai.newapi.web.dto.user;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Getter;

@Getter
public class TwoFactorStatusView {

    /** 是否已启用两步验证 */
    private final boolean enabled;

    /** 是否处于锁定状态 */
    private final boolean locked;

    /** 启用时返回剩余备用码数量 */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @JsonProperty("backup_codes_remaining")
    private final Integer backupCodesRemaining;

    public TwoFactorStatusView(boolean enabled, boolean locked, Integer backupCodesRemaining) {
        this.enabled = enabled;
        this.locked = locked;
        this.backupCodesRemaining = backupCodesRemaining;
    }
}
