package com.tingyao.ai.newapi.support.web;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

import static org.assertj.core.api.Assertions.assertThat;

class ClientIpResolverTest {

    private final ClientIpResolver clientIpResolver = new ClientIpResolver();

    @Test
    void returnsFirstIpWhenWholeForwardedChainIsValid() {
        MockHttpServletRequest request = request("10.0.0.8");
        request.addHeader("X-Forwarded-For", "203.0.113.4, 192.0.2.8, 10.0.0.7");

        assertThat(clientIpResolver.resolve(request)).isEqualTo("203.0.113.4");
    }

    @Test
    void fallsBackToRealIpWhenForwardedChainContainsInvalidItem() {
        MockHttpServletRequest request = request("10.0.0.8");
        request.addHeader("X-Forwarded-For", "spoofed, 10.0.0.7");
        request.addHeader("X-Real-IP", "198.51.100.9");

        assertThat(clientIpResolver.resolve(request)).isEqualTo("198.51.100.9");
    }

    @Test
    void fallsBackToRemoteIpWhenBothForwardedHeadersAreInvalid() {
        MockHttpServletRequest request = request("10.0.0.8");
        request.addHeader("X-Forwarded-For", "203.0.113.4,");
        request.addHeader("X-Real-IP", "unknown");

        assertThat(clientIpResolver.resolve(request)).isEqualTo("10.0.0.8");
    }

    @Test
    void ignoresForwardedHeadersWhenRemoteAddressIsInvalid() {
        MockHttpServletRequest request = request("proxy.internal");
        request.addHeader("X-Forwarded-For", "203.0.113.4");

        assertThat(clientIpResolver.resolve(request)).isEmpty();
    }

    @Test
    void normalizesRemoteIpv6LikeGoNetIpString() {
        MockHttpServletRequest request = request("2001:0db8:0000:0000:0000:0000:0000:0001");

        assertThat(clientIpResolver.resolve(request)).isEqualTo("2001:db8::1");
    }

    @Test
    void rejectsNonCanonicalShortIpv4Literal() {
        MockHttpServletRequest request = request("10.0.0.8");
        request.addHeader("X-Forwarded-For", "127.1");

        assertThat(clientIpResolver.resolve(request)).isEqualTo("10.0.0.8");
    }

    @Test
    void handlesNullRequest() {
        assertThat(clientIpResolver.resolve(null)).isEmpty();
    }

    private MockHttpServletRequest request(String remoteAddress) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr(remoteAddress);
        return request;
    }
}
