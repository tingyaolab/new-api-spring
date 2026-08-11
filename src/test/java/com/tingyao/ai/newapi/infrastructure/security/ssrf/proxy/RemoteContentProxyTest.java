package com.tingyao.ai.newapi.infrastructure.security.ssrf.proxy;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class RemoteContentProxyTest {

    @Test
    void parsesAuthenticatedSocksProxy() {
        RemoteContentProxy proxy = RemoteContentProxy.parse("socks5h://user:password@proxy.example.com:1080");

        assertThat(proxy.getType()).isEqualTo(RemoteContentProxy.Type.SOCKS5);
        assertThat(proxy.getHost()).isEqualTo("proxy.example.com");
        assertThat(proxy.getPort()).isEqualTo(1080);
        assertThat(proxy.getUsername()).isEqualTo("user");
        assertThat(proxy.getPassword()).isEqualTo("password");
    }

    @Test
    void usesDefaultPortForHttpsProxy() {
        RemoteContentProxy proxy = RemoteContentProxy.parse("https://proxy.example.com");

        assertThat(proxy.getType()).isEqualTo(RemoteContentProxy.Type.HTTP);
        assertThat(proxy.getPort()).isEqualTo(443);
    }

    @Test
    void rejectsUnsupportedProxyScheme() {
        assertThatThrownBy(() -> RemoteContentProxy.parse("ftp://proxy.example.com:21"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("scheme");
    }
}
