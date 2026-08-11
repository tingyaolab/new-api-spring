package com.tingyao.ai.newapi.bootstrap.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

@Getter
@Setter
@ConfigurationProperties(prefix = "newapi.oauth.linuxdo")
public class LinuxDoOAuthProperties {

    /** LinuxDO token 端点 */
    private String tokenEndpoint = "https://connect.linux.do/oauth2/token";

    /** LinuxDO 用户信息端点 */
    private String userEndpoint = "https://connect.linux.do/api/user";

    /** 单次外部调用超时秒数 */
    private int timeoutSeconds = 5;
}
