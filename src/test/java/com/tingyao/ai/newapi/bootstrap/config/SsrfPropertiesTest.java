package com.tingyao.ai.newapi.bootstrap.config;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** 验证 SSRF 配置默认值与 Go FetchSetting 保持一致。 */
class SsrfPropertiesTest {

    @Test
    void usesGoFetchSettingDefaults() {
        SsrfProperties properties = new SsrfProperties();

        assertThat(properties.isEnabled()).isTrue();
        assertThat(properties.isAllowPrivateIp()).isFalse();
        assertThat(properties.isDomainFilterMode()).isFalse();
        assertThat(properties.isIpFilterMode()).isFalse();
        assertThat(properties.getAllowedPorts()).containsExactly("80", "443", "8080", "8443");
        assertThat(properties.isApplyIpFilterForDomain()).isTrue();
    }
}
