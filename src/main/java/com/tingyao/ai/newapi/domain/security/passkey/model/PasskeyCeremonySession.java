package com.tingyao.ai.newapi.domain.security.passkey.model;

import lombok.Getter;
import lombok.Setter;

import java.util.ArrayList;
import java.util.List;

/** 按 Go SessionData 保留 ceremony 所需的 challenge、用户和到期信息。 */
@Getter
@Setter
public class PasskeyCeremonySession {

    /** 服务端下发的 Base64URL challenge */
    private String challenge;

    /** ceremony 绑定的 RP ID */
    private String relyingPartyId;

    /** 发起者用户 ID；可发现登录为空 */
    private Integer userId;

    /** 指定凭证模式允许使用的标准 Base64 凭证 ID */
    private List<String> allowedCredentialIds = new ArrayList<>();

    /** 当值为 required 时服务端必须校验 UV 标志 */
    private String userVerification;

    /** 2 分钟 ceremony 的失效时间戳（毫秒） */
    private long expiresAtMillis;
}
