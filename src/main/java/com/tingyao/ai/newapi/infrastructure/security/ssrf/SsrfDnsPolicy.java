package com.tingyao.ai.newapi.infrastructure.security.ssrf;

import java.net.InetAddress;
import java.net.URI;
import org.springframework.stereotype.Component;

/** 在 DNS 解析后校验所有候选地址，拒绝混入内网地址的域名。 */
@Component
public class SsrfDnsPolicy {

    private final SsrfAddressPolicy ssrfAddressPolicy;
    private final HostAddressResolver hostAddressResolver;

    public SsrfDnsPolicy(SsrfAddressPolicy ssrfAddressPolicy, HostAddressResolver hostAddressResolver) {
        this.ssrfAddressPolicy = ssrfAddressPolicy;
        this.hostAddressResolver = hostAddressResolver;
    }

    /** 解析并验证域名；IP 字面量已由地址策略直接校验。 */
    public InetAddress[] resolveAndValidate(URI uri) {
        try {
            String host = uri.getHost();
            InetAddress[] addresses = hostAddressResolver.resolve(host);
            if (addresses == null || addresses.length == 0) {
                throw rejected("DNS resolution returned no addresses");
            }
            for (InetAddress address : addresses) {
                ssrfAddressPolicy.validateResolvedAddress(host, address);
            }
            return addresses;
        } catch (IllegalArgumentException exception) {
            throw exception;
        } catch (Exception exception) {
            throw rejected("DNS resolution failed");
        }
    }

    private IllegalArgumentException rejected(String message) {
        return new IllegalArgumentException(message);
    }
}
