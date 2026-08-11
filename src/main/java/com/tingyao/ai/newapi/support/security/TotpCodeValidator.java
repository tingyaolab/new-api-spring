package com.tingyao.ai.newapi.support.security;

import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.time.Clock;

/** 对齐 Go pquerna/otp 默认参数的 TOTP 校验器。 */
@Component
public class TotpCodeValidator {

    private static final int CODE_DIGITS = 6;
    private static final int PERIOD_SECONDS = 30;
    /** Go totp.Validate 默认允许前后一个时间片。 */
    private static final int ALLOWED_TIME_STEPS = 1;

    private final Clock clock;

    public TotpCodeValidator(Clock clock) {
        this.clock = clock;
    }

    /** 接受当前时间片及相邻一个时间片，保持 Go totp.Validate 的容错窗口。 */
    public boolean isValid(String secret, String code) {
        String normalizedCode = normalizeNumericCode(code);
        if (normalizedCode == null || secret == null || secret.isBlank()) {
            return false;
        }

        byte[] secretBytes = decodeBase32(secret);
        if (secretBytes.length == 0) {
            return false;
        }
        long currentTimeStep = clock.instant().getEpochSecond() / PERIOD_SECONDS;
        for (int offset = -ALLOWED_TIME_STEPS; offset <= ALLOWED_TIME_STEPS; offset++) {
            if (normalizedCode.equals(generateCode(secretBytes, currentTimeStep + offset))) {
                return true;
            }
        }
        return false;
    }

    private String normalizeNumericCode(String code) {
        if (code == null) {
            return null;
        }
        String normalized = code.replace(" ", "");
        if (normalized.length() != CODE_DIGITS) {
            return null;
        }
        for (int index = 0; index < normalized.length(); index++) {
            if (!Character.isDigit(normalized.charAt(index))) {
                return null;
            }
        }
        return normalized;
    }

    private String generateCode(byte[] secret, long timeStep) {
        try {
            // RFC 6238：以八字节计数器作为 HMAC-SHA1 输入。
            Mac mac = Mac.getInstance("HmacSHA1");
            mac.init(new SecretKeySpec(secret, "HmacSHA1"));
            byte[] hash = mac.doFinal(ByteBuffer.allocate(Long.BYTES).putLong(timeStep).array());
            int offset = hash[hash.length - 1] & 0x0F;
            int binary = ((hash[offset] & 0x7F) << 24)
                    | ((hash[offset + 1] & 0xFF) << 16)
                    | ((hash[offset + 2] & 0xFF) << 8)
                    | (hash[offset + 3] & 0xFF);
            return String.format("%0" + CODE_DIGITS + "d", binary % 1_000_000);
        } catch (Exception exception) {
            return "";
        }
    }

    private byte[] decodeBase32(String secret) {
        // otpauth URI 中的密钥使用不带填充的 Base32。
        String normalized = secret.replace("=", "")
                .replace(" ", "")
                .toUpperCase(java.util.Locale.ROOT);
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        int buffer = 0;
        int bits = 0;
        for (int index = 0; index < normalized.length(); index++) {
            int value = base32Value(normalized.charAt(index));
            if (value < 0) {
                return new byte[0];
            }
            buffer = (buffer << 5) | value;
            bits += 5;
            // 积累满一个字节后立即写出，尾部不足八位按 Base32 规则舍弃。
            while (bits >= Byte.SIZE) {
                output.write((buffer >> (bits - Byte.SIZE)) & 0xFF);
                bits -= Byte.SIZE;
            }
        }
        return output.toByteArray();
    }

    private int base32Value(char character) {
        if (character >= 'A' && character <= 'Z') {
            return character - 'A';
        }
        if (character >= '2' && character <= '7') {
            return character - '2' + 26;
        }
        return -1;
    }
}
