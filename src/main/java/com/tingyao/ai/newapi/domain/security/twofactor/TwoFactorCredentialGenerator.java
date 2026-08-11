package com.tingyao.ai.newapi.domain.security.twofactor;

import com.tingyao.ai.newapi.domain.option.OptionService;
import org.springframework.stereotype.Component;

import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.List;

/** 生成与 Go common/totp.go 一致的 TOTP 密钥和备用码。 */
@Component
public class TwoFactorCredentialGenerator {

    private static final char[] BASE32_ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567".toCharArray();
    private static final char[] BACKUP_CODE_ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789".toCharArray();
    private static final int SECRET_BYTE_LENGTH = 20;
    private static final int BACKUP_CODE_COUNT = 4;
    private static final int BACKUP_CODE_LENGTH = 8;

    private final SecureRandom secureRandom;
    private final OptionService optionService;

    public TwoFactorCredentialGenerator(SecureRandom secureRandom, OptionService optionService) {
        this.secureRandom = secureRandom;
        this.optionService = optionService;
    }

    public String generateSecret() {
        byte[] secretBytes = new byte[SECRET_BYTE_LENGTH];
        secureRandom.nextBytes(secretBytes);
        return encodeBase32(secretBytes);
    }

    public List<String> generateBackupCodes() {
        List<String> backupCodes = new ArrayList<>(BACKUP_CODE_COUNT);
        for (int codeIndex = 0; codeIndex < BACKUP_CODE_COUNT; codeIndex++) {
            backupCodes.add(generateBackupCode());
        }
        return backupCodes;
    }

    /** Go 直接拼接 issuer、用户名及固定 TOTP 参数，不额外 URL 编码。 */
    public String buildQrCodeData(String secret, String username) {
        String issuer = optionService.getValue("SystemName").orElse("New API");
        String accountName = username + " (" + issuer + ")";
        return "otpauth://totp/" + issuer + ":" + accountName
                + "?secret=" + secret + "&issuer=" + issuer + "&digits=6&period=30";
    }

    private String generateBackupCode() {
        char[] code = new char[BACKUP_CODE_LENGTH];
        byte[] randomByte = new byte[1];
        for (int index = 0; index < code.length; index++) {
            secureRandom.nextBytes(randomByte);
            code[index] = BACKUP_CODE_ALPHABET[Byte.toUnsignedInt(randomByte[0]) % BACKUP_CODE_ALPHABET.length];
        }
        return new String(code, 0, 4) + "-" + new String(code, 4, 4);
    }

    private String encodeBase32(byte[] source) {
        StringBuilder encoded = new StringBuilder((source.length * 8 + 4) / 5);
        int buffer = 0;
        int bitsInBuffer = 0;
        for (byte value : source) {
            buffer = (buffer << 8) | Byte.toUnsignedInt(value);
            bitsInBuffer += 8;
            while (bitsInBuffer >= 5) {
                encoded.append(BASE32_ALPHABET[(buffer >> (bitsInBuffer - 5)) & 0x1F]);
                bitsInBuffer -= 5;
            }
        }
        if (bitsInBuffer > 0) {
            encoded.append(BASE32_ALPHABET[(buffer << (5 - bitsInBuffer)) & 0x1F]);
        }
        return encoded.toString();
    }
}
