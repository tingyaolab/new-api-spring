package com.tingyao.ai.newapi.infrastructure.persistence.auth.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;

/** 自定义 OAuth 提供商的公开配置。 */
@Getter
@Setter
@TableName("custom_oauth_providers")
public class CustomOAuthProviderEntity {
    private Integer id;
    private String name;
    private String slug;
    private String icon;
    private Boolean enabled;
    private String clientId;
    private String authorizationEndpoint;
    private String scopes;
}
