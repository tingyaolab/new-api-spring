package com.tingyao.ai.newapi.infrastructure.security.ssrf;

import com.tingyao.ai.newapi.bootstrap.config.SsrfProperties;
import java.net.InetAddress;
import java.net.UnknownHostException;
import org.apache.hc.client5.http.DnsResolver;
import org.springframework.stereotype.Component;

/** 将已校验的 DNS 结果交给 HTTP 客户端，避免连接阶段重新解析。 */
@Component
public class SsrfProtectedDnsResolver implements DnsResolver {

    private final SsrfProperties ssrfProperties;
    private final SsrfAddressPolicy ssrfAddressPolicy;
    private final HostAddressResolver hostAddressResolver;

    public SsrfProtectedDnsResolver(SsrfProperties ssrfProperties, SsrfAddressPolicy ssrfAddressPolicy,
                                    HostAddressResolver hostAddressResolver) {
        this.ssrfProperties = ssrfProperties;
        this.ssrfAddressPolicy = ssrfAddressPolicy;
        this.hostAddressResolver = hostAddressResolver;
    }

    @Override
    public InetAddress[] resolve(String host) throws UnknownHostException {
        try {
            if (ssrfProperties.isEnabled()) {
                ssrfAddressPolicy.validateHost(host);
            }
            InetAddress[] addresses = hostAddressResolver.resolve(host);
            if (addresses == null || addresses.length == 0) {
                throw new UnknownHostException("DNS resolution returned no addresses");
            }
            if (ssrfProperties.isEnabled() && ssrfProperties.isApplyIpFilterForDomain()) {
                validateAddresses(host, addresses);
            }
            return addresses;
        } catch (UnknownHostException exception) {
            throw exception;
        } catch (Exception exception) {
            UnknownHostException rejected = new UnknownHostException("DNS resolution blocked for " + host);
            rejected.initCause(exception);
            throw rejected;
        }
    }

    @Override
    public String resolveCanonicalHostname(String host) {
        return host;
    }

    private void validateAddresses(String host, InetAddress[] addresses) {
        // 所有解析结果都必须通过，避免域名混入一个内网候选地址。
        for (InetAddress address : addresses) {
            ssrfAddressPolicy.validateResolvedAddress(host, address);
        }
    }
}
