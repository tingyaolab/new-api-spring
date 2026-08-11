package com.tingyao.ai.newapi.support.util;

import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.HexFormat;
import java.util.concurrent.ThreadLocalRandom;

@Component
public class RequestIdGenerator {

    private static final DateTimeFormatter UTC_SECOND_FORMATTER =
            DateTimeFormatter.ofPattern("yyyyMMddHHmmss").withZone(ZoneOffset.UTC);
    private static final String ALPHANUMERIC_CHARS = "0123456789abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ";
    private static final String BUILD_PATH_FALLBACK = "com.tingyao.ai:new-api-spring";

    private final Clock clock;
    private final String requestIdPrefix;

    public RequestIdGenerator(Clock clock) {
        this.clock = clock;
        this.requestIdPrefix = buildRequestIdPrefix();
    }

    public String generate() {
        Instant now = clock.instant();
        return buildTimeString(now) + requestIdPrefix + randomAlphanumeric(8);
    }

    private String buildTimeString(Instant instant) {
        return UTC_SECOND_FORMATTER.format(instant) + String.format("%09d", instant.getNano());
    }

    private String buildRequestIdPrefix() {
        try {
            MessageDigest messageDigest = MessageDigest.getInstance("SHA-256");
            byte[] digest = messageDigest.digest(resolveBuildPath().getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest, 0, 4);
        } catch (Exception exception) {
            return randomAlphanumeric(8);
        }
    }

    private String resolveBuildPath() {
        Package applicationPackage = getClass().getPackage();
        if (applicationPackage != null) {
            String implementationTitle = trimToNull(applicationPackage.getImplementationTitle());
            if (implementationTitle != null) {
                String implementationVendor = trimToNull(applicationPackage.getImplementationVendor());
                if (implementationVendor != null) {
                    return implementationVendor + ":" + implementationTitle;
                }
                return implementationTitle;
            }
        }
        return BUILD_PATH_FALLBACK;
    }

    private String randomAlphanumeric(int length) {
        StringBuilder builder = new StringBuilder(length);
        ThreadLocalRandom random = ThreadLocalRandom.current();
        for (int index = 0; index < length; index++) {
            builder.append(ALPHANUMERIC_CHARS.charAt(random.nextInt(ALPHANUMERIC_CHARS.length())));
        }
        return builder.toString();
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmedValue = value.trim();
        return trimmedValue.isEmpty() ? null : trimmedValue;
    }
}
