package com.tingyao.ai.newapi.infrastructure.security.ssrf;

import com.tingyao.ai.newapi.bootstrap.config.SsrfProperties;
import java.net.InetAddress;
import java.net.URI;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** 验证 DNS 返回多个地址时必须全部通过策略检查。 */
class SsrfDnsPolicyTest {

    @Test
    void rejectsHostnameWhenAnyResolvedAddressIsPrivate() throws Exception {
        SsrfProperties properties = new SsrfProperties();
        SsrfAddressPolicy addressPolicy = new SsrfAddressPolicy(properties);
        SsrfDnsPolicy dnsPolicy = new SsrfDnsPolicy(addressPolicy, host -> new InetAddress[]{
                InetAddress.getByName("203.0.113.8"), InetAddress.getByName("127.0.0.1")});

        assertThatThrownBy(() -> dnsPolicy.resolveAndValidate(new URI("https://example.com/video.mp4")))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void returnsOnlyValidatedResolvedAddresses() throws Exception {
        SsrfProperties properties = new SsrfProperties();
        SsrfAddressPolicy addressPolicy = new SsrfAddressPolicy(properties);
        SsrfDnsPolicy dnsPolicy = new SsrfDnsPolicy(addressPolicy,
                host -> new InetAddress[]{InetAddress.getByName("203.0.113.8")});

        assertThat(dnsPolicy.resolveAndValidate(new URI("https://example.com/video.mp4"))).hasSize(1);
    }
}
