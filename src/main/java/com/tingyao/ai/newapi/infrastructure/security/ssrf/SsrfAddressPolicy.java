package com.tingyao.ai.newapi.infrastructure.security.ssrf;

import com.tingyao.ai.newapi.bootstrap.config.SsrfProperties;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.Arrays;
import org.springframework.stereotype.Component;

/** 校验域名、IP/CIDR 与私有保留地址，供 DNS 解析和拨号前复用。 */
@Component
public class SsrfAddressPolicy {

    private final SsrfProperties ssrfProperties;

    public SsrfAddressPolicy(SsrfProperties ssrfProperties) {
        this.ssrfProperties = ssrfProperties;
    }

    public void validateHost(String host) {
        if (host == null || host.isBlank()) {
            throw rejected("URL host is required");
        }
        InetAddress literal = parseLiteral(host);
        if (literal != null) {
            validateAddress(literal);
            return;
        }
        if (!isDomainAllowed(host)) {
            throw rejected("URL domain is not allowed");
        }
    }

    public void validateResolvedAddress(String host, InetAddress address) {
        if (address == null) {
            throw rejected("DNS address is invalid");
        }
        validateAddress(address);
    }

    private void validateAddress(InetAddress address) {
        if (!ssrfProperties.isAllowPrivateIp() && isPrivateOrReserved(address)) {
            throw rejected("Private or reserved IP address is not allowed");
        }
        boolean listed = matchesCidrList(address, ssrfProperties.getIpList());
        if (ssrfProperties.isIpFilterMode() != listed) {
            throw rejected("IP address is not allowed");
        }
    }

    private boolean isDomainAllowed(String host) {
        boolean listed = ssrfProperties.getDomainList().stream().anyMatch(rule -> matchesDomain(host, rule));
        return ssrfProperties.isDomainFilterMode() == listed;
    }

    private boolean matchesDomain(String host, String rule) {
        if (rule == null || rule.isBlank()) {
            return false;
        }
        String normalizedHost = host.trim().toLowerCase();
        String normalizedRule = rule.trim().toLowerCase();
        if (normalizedRule.startsWith("*.")) {
            String suffix = normalizedRule.substring(2);
            return normalizedHost.equals(suffix) || normalizedHost.endsWith("." + suffix);
        }
        return normalizedHost.equals(normalizedRule);
    }

    private boolean matchesCidrList(InetAddress address, Iterable<String> rules) {
        for (String rule : rules) {
            if (matchesCidr(address, rule)) {
                return true;
            }
        }
        return false;
    }

    private boolean matchesCidr(InetAddress address, String rule) {
        try {
            if (rule == null || rule.isBlank()) {
                return false;
            }
            String[] parts = rule.trim().split("/", 2);
            InetAddress network = InetAddress.getByName(parts[0]);
            int prefix = parts.length == 1 ? network.getAddress().length * 8 : Integer.parseInt(parts[1]);
            byte[] addressBytes = address.getAddress();
            byte[] networkBytes = network.getAddress();
            if (addressBytes.length != networkBytes.length || prefix < 0 || prefix > addressBytes.length * 8) {
                return false;
            }
            int fullBytes = prefix / 8;
            int remainingBits = prefix % 8;
            if (!Arrays.equals(Arrays.copyOf(addressBytes, fullBytes), Arrays.copyOf(networkBytes, fullBytes))) {
                return false;
            }
            if (remainingBits == 0) {
                return true;
            }
            int mask = 0xFF << (8 - remainingBits);
            return (addressBytes[fullBytes] & mask) == (networkBytes[fullBytes] & mask);
        } catch (UnknownHostException | NumberFormatException exception) {
            throw rejected("SSRF IP configuration is invalid");
        }
    }

    private InetAddress parseLiteral(String host) {
        try {
            if (!host.matches("[0-9a-fA-F:.]+")) {
                return null;
            }
            return InetAddress.getByName(host);
        } catch (UnknownHostException exception) {
            return null;
        }
    }

    private boolean isPrivateOrReserved(InetAddress address) {
        byte[] bytes = address.getAddress();
        if (address.isAnyLocalAddress() || address.isLoopbackAddress() || address.isLinkLocalAddress()
                || address.isSiteLocalAddress() || address.isMulticastAddress()) {
            return true;
        }
        if (bytes.length == 4) {
            int first = Byte.toUnsignedInt(bytes[0]);
            int second = Byte.toUnsignedInt(bytes[1]);
            return first == 0 || first == 10 || first == 127 || (first == 100 && second >= 64 && second <= 127)
                    || (first == 169 && second == 254) || (first == 172 && second >= 16 && second <= 31)
                    || (first == 192 && (second == 0 || second == 168)) || first >= 224;
        }
        return true;
    }

    private IllegalArgumentException rejected(String message) {
        return new IllegalArgumentException(message);
    }
}
