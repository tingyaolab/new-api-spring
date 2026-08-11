package com.tingyao.ai.newapi.infrastructure.security.ssrf;

import com.tingyao.ai.newapi.bootstrap.config.SsrfProperties;
import java.net.InetAddress;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** 验证私有地址、域名规则与 CIDR 规则的出站访问边界。 */
class SsrfAddressPolicyTest {

    @Test
    void rejectsPrivateAddressAndDomainBlacklist() throws Exception {
        SsrfProperties properties = new SsrfProperties();
        properties.setDomainList(List.of("blocked.example"));
        SsrfAddressPolicy policy = new SsrfAddressPolicy(properties);

        assertThatThrownBy(() -> policy.validateHost("127.0.0.1")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> policy.validateHost("blocked.example")).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void supportsIpWhitelistCidr() throws Exception {
        SsrfProperties properties = new SsrfProperties();
        properties.setAllowPrivateIp(true);
        properties.setIpFilterMode(true);
        properties.setIpList(List.of("203.0.113.0/24"));
        SsrfAddressPolicy policy = new SsrfAddressPolicy(properties);

        assertThatCode(() -> policy.validateResolvedAddress("example.com", InetAddress.getByName("203.0.113.8")))
                .doesNotThrowAnyException();
        assertThatThrownBy(() -> policy.validateResolvedAddress("example.com", InetAddress.getByName("198.51.100.8")))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
