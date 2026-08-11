package com.tingyao.ai.newapi.domain.channel.azure.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/** Azure 渠道的公共协议配置。 */
@Component
@ConfigurationProperties(prefix = "newapi.azure")
public class AzureChannelProperties {

    /** 缺省 API 版本，对齐 Go 的 AZURE_DEFAULT_API_VERSION。 */
    private String defaultApiVersion = "2025-04-01-preview";

    public String getDefaultApiVersion() {
        return defaultApiVersion;
    }

    public void setDefaultApiVersion(String defaultApiVersion) {
        this.defaultApiVersion = defaultApiVersion;
    }
}
