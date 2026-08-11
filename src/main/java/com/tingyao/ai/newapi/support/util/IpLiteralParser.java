package com.tingyao.ai.newapi.support.util;

import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.UnknownHostException;

/** 解析 IP 字面量且禁止触发域名查询。 */
public final class IpLiteralParser {

    private IpLiteralParser() {
    }

    public static InetAddress parse(String rawIp) {
        if (rawIp == null || rawIp.isBlank()) {
            return null;
        }
        String normalizedIp = rawIp.trim();
        if (!normalizedIp.matches("[0-9a-fA-F:.]+")) {
            return null;
        }
        if (!normalizedIp.contains(":")) {
            return parseIpv4(normalizedIp);
        }
        try {
            return InetAddress.getByName(normalizedIp);
        } catch (UnknownHostException exception) {
            return null;
        }
    }

    private static InetAddress parseIpv4(String rawIp) {
        String[] octets = rawIp.split("\\.", -1);
        if (octets.length != 4) {
            return null;
        }
        byte[] address = new byte[4];
        for (int index = 0; index < octets.length; index++) {
            String octet = octets[index];
            if (octet.isEmpty() || (octet.length() > 1 && octet.startsWith("0"))) {
                return null;
            }
            try {
                int value = Integer.parseInt(octet);
                if (value < 0 || value > 255) {
                    return null;
                }
                address[index] = (byte) value;
            } catch (NumberFormatException exception) {
                return null;
            }
        }
        try {
            return InetAddress.getByAddress(address);
        } catch (UnknownHostException exception) {
            return null;
        }
    }

    /** 使用 Go net.IP.String 等价格式规范化连接远端地址。 */
    public static String normalize(String rawIp) {
        InetAddress address = parse(rawIp);
        if (address == null) {
            return "";
        }
        if (address instanceof Inet4Address) {
            return address.getHostAddress();
        }
        return formatIpv6(address.getAddress());
    }

    private static String formatIpv6(byte[] bytes) {
        int[] words = new int[8];
        for (int index = 0; index < words.length; index++) {
            words[index] = Byte.toUnsignedInt(bytes[index * 2]) << 8
                    | Byte.toUnsignedInt(bytes[index * 2 + 1]);
        }
        int zeroStart = -1;
        int zeroLength = 0;
        for (int index = 0; index < words.length; ) {
            if (words[index] != 0) {
                index++;
                continue;
            }
            int end = index;
            while (end < words.length && words[end] == 0) {
                end++;
            }
            int length = end - index;
            if (length > zeroLength && length >= 2) {
                zeroStart = index;
                zeroLength = length;
            }
            index = end;
        }
        return joinIpv6Words(words, zeroStart, zeroLength);
    }

    private static String joinIpv6Words(int[] words, int zeroStart, int zeroLength) {
        StringBuilder result = new StringBuilder();
        for (int index = 0; index < words.length; index++) {
            if (index == zeroStart) {
                result.append("::");
                index += zeroLength - 1;
                continue;
            }
            if (!result.isEmpty() && result.charAt(result.length() - 1) != ':') {
                result.append(':');
            }
            result.append(Integer.toHexString(words[index]));
        }
        return result.toString();
    }
}
