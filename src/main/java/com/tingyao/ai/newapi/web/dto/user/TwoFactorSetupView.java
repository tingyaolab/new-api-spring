package com.tingyao.ai.newapi.web.dto.user;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Getter;

import java.util.List;

/** 仅在初始化时返回一次的 2FA 凭据。 */
@Getter
public class TwoFactorSetupView {

    /** Base32 TOTP 密钥 */
    private final String secret;

    /** 认证器二维码原始 URI */
    @JsonProperty("qr_code_data")
    private final String qrCodeData;

    /** 四个明文备用码 */
    @JsonProperty("backup_codes")
    private final List<String> backupCodes;

    public TwoFactorSetupView(String secret, String qrCodeData, List<String> backupCodes) {
        this.secret = secret;
        this.qrCodeData = qrCodeData;
        this.backupCodes = backupCodes;
    }
}
