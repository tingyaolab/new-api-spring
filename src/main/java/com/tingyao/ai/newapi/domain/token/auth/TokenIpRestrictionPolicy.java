package com.tingyao.ai.newapi.domain.token.auth;

import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.common.error.I18nBusinessException;
import com.tingyao.ai.newapi.support.i18n.constant.I18nMessageKeys;
import com.tingyao.ai.newapi.support.util.IpLiteralParser;
import java.net.InetAddress;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Component;

/** 按令牌白名单校验客户端 IP。 */
@Component
public class TokenIpRestrictionPolicy {

    public void validate(String allowIps, String clientIp) {
        List<String> ipRules = parseIpRules(allowIps);
        if (ipRules.isEmpty()) {
            return;
        }

        InetAddress clientAddress = IpLiteralParser.parse(clientIp);
        if (clientAddress == null) {
            throw new I18nBusinessException(
                    ErrorCode.FORBIDDEN, I18nMessageKeys.TOKEN_CLIENT_IP_INVALID
            );
        }

        for (String ipRule : ipRules) {
            if (matchesRule(clientAddress, ipRule)) {
                return;
            }
        }
        throw new I18nBusinessException(
                ErrorCode.FORBIDDEN, I18nMessageKeys.TOKEN_IP_NOT_ALLOWED
        );
    }

    private List<String> parseIpRules(String allowIps) {
        List<String> ipRules = new ArrayList<>();
        if (allowIps == null || allowIps.isBlank()) {
            return ipRules;
        }

        // 对齐 Go：去除空格，按换行拆分，并移除每行中的逗号。
        String[] lines = allowIps.replace(" ", "").split("\\R");
        for (String line : lines) {
            String ipRule = line.trim().replace(",", "");
            if (!ipRule.isEmpty()) {
                ipRules.add(ipRule);
            }
        }
        return ipRules;
    }

    private boolean matchesRule(InetAddress clientAddress, String ipRule) {
        String[] parts = ipRule.split("/", -1);
        if (parts.length > 2) {
            return false;
        }

        InetAddress networkAddress = IpLiteralParser.parse(parts[0]);
        if (networkAddress == null) {
            return false;
        }
        byte[] clientBytes = clientAddress.getAddress();
        byte[] networkBytes = networkAddress.getAddress();
        if (clientBytes.length != networkBytes.length) {
            return false;
        }

        int prefixLength = clientBytes.length * 8;
        if (parts.length == 2) {
            prefixLength = parsePrefixLength(parts[1], prefixLength);
            if (prefixLength < 0) {
                return false;
            }
        }
        return matchesPrefix(clientBytes, networkBytes, prefixLength);
    }

    private int parsePrefixLength(String rawPrefix, int maxPrefixLength) {
        try {
            int prefixLength = Integer.parseInt(rawPrefix);
            return prefixLength >= 0 && prefixLength <= maxPrefixLength ? prefixLength : -1;
        } catch (NumberFormatException exception) {
            return -1;
        }
    }

    private boolean matchesPrefix(byte[] clientBytes, byte[] networkBytes, int prefixLength) {
        int fullBytes = prefixLength / 8;
        for (int index = 0; index < fullBytes; index++) {
            if (clientBytes[index] != networkBytes[index]) {
                return false;
            }
        }

        int remainingBits = prefixLength % 8;
        if (remainingBits == 0) {
            return true;
        }
        int mask = 0xFF << (8 - remainingBits);
        return (clientBytes[fullBytes] & mask) == (networkBytes[fullBytes] & mask);
    }

}
