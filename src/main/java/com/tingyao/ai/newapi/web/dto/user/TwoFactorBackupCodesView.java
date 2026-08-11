package com.tingyao.ai.newapi.web.dto.user;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Getter;

import java.util.List;

/** 重新生成后仅返回一次的备用码。 */
@Getter
public class TwoFactorBackupCodesView {

    @JsonProperty("backup_codes")
    private final List<String> backupCodes;

    public TwoFactorBackupCodesView(List<String> backupCodes) {
        this.backupCodes = backupCodes;
    }
}
