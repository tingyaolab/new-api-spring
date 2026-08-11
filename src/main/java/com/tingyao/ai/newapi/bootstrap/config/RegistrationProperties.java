package com.tingyao.ai.newapi.bootstrap.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** 注册时创建初始令牌的环境配置。 */
@ConfigurationProperties(prefix = "newapi.registration")
public class RegistrationProperties {

    /** 对齐 Go 的 GENERATE_DEFAULT_TOKEN，默认不创建。 */
    private boolean generateDefaultToken;

    public boolean isGenerateDefaultToken() {
        return generateDefaultToken;
    }

    public void setGenerateDefaultToken(boolean generateDefaultToken) {
        this.generateDefaultToken = generateDefaultToken;
    }
}
