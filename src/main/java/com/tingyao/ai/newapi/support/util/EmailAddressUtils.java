package com.tingyao.ai.newapi.support.util;

import java.util.Locale;
import java.util.regex.Pattern;

/** 统一公开认证接口的邮箱规范化与格式校验。 */
public final class EmailAddressUtils {

    private static final Pattern EMAIL_PATTERN = Pattern.compile("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$");

    private EmailAddressUtils() {
    }

    public static String normalize(String rawEmail) {
        return rawEmail == null ? "" : rawEmail.trim().toLowerCase(Locale.ROOT);
    }

    public static boolean isFormatValid(String normalizedEmail) {
        return normalizedEmail != null && EMAIL_PATTERN.matcher(normalizedEmail).matches();
    }
}
