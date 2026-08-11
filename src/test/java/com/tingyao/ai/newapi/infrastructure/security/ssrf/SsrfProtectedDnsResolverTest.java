package com.tingyao.ai.newapi.infrastructure.security.ssrf;

import com.tingyao.ai.newapi.bootstrap.config.SsrfProperties;
import java.net.InetAddress;
import java.net.UnknownHostException;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** 验证 HTTP 客户端使用的 DNS 结果不会包含受限地址。 */
class SsrfProtectedDnsResolverTest {

    @Test
    void rejectsPrivateAddressReturnedForDomain() throws Exception {
        SsrfProperties properties = new SsrfProperties();
        SsrfProtectedDnsResolver resolver = new SsrfProtectedDnsResolver(properties,
                new SsrfAddressPolicy(properties), host -> new InetAddress[]{InetAddress.getByName("127.0.0.1")});

        assertThatThrownBy(() -> resolver.resolve("video.example.com"))
                .isInstanceOf(UnknownHostException.class)
                .hasMessageContaining("blocked");
    }

    @Test
    void returnsValidatedAddressToConnectionManager() throws Exception {
        SsrfProperties properties = new SsrfProperties();
        SsrfProtectedDnsResolver resolver = new SsrfProtectedDnsResolver(properties,
                new SsrfAddressPolicy(properties), host -> new InetAddress[]{InetAddress.getByName("203.0.113.8")});

        assertThat(resolver.resolve("video.example.com")).hasSize(1);
    }
}
