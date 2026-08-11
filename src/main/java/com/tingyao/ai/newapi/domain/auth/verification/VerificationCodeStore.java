package com.tingyao.ai.newapi.domain.auth.verification;

import com.tingyao.ai.newapi.domain.auth.verification.model.VerificationCodeValue;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** 复刻 Go verificationMap 的多用途进程内验证码存储。 */
@Component
public class VerificationCodeStore {

    public static final String EMAIL_VERIFICATION_PURPOSE = "v";
    public static final String PASSWORD_RESET_PURPOSE = "r";
    public static final int VALID_MINUTES = 10;
    private static final int MAX_ENTRY_COUNT = 10;

    private final Map<String, VerificationCodeValue> codeValues = new HashMap<>();
    private final Clock clock;

    public VerificationCodeStore(Clock clock) {
        this.clock = clock;
    }

    /** 长度为零时返回完整 UUID 去横线值。 */
    public String generateCode(int length) {
        String code = UUID.randomUUID().toString().replace("-", "");
        return length == 0 ? code : code.substring(0, length);
    }

    public synchronized String generateAndRegister(String key, int length, String purpose) {
        String code = generateCode(length);
        codeValues.put(buildKey(key, purpose), new VerificationCodeValue(code, currentEpochSecond()));
        if (codeValues.size() > MAX_ENTRY_COUNT) {
            removeExpiredValues();
        }
        return code;
    }

    /** 校验不消费验证码，密码重置成功后由调用方显式删除。 */
    public synchronized boolean isCodeValid(String key, String code, String purpose) {
        VerificationCodeValue codeValue = codeValues.get(buildKey(key, purpose));
        if (codeValue == null || isExpired(codeValue)) {
            return false;
        }
        return codeValue.getCode().equals(code);
    }

    public synchronized void delete(String key, String purpose) {
        codeValues.remove(buildKey(key, purpose));
    }

    private String buildKey(String key, String purpose) {
        return purpose + key;
    }

    private boolean isExpired(VerificationCodeValue codeValue) {
        return currentEpochSecond() - codeValue.getCreatedAt() >= VALID_MINUTES * 60L;
    }

    private void removeExpiredValues() {
        codeValues.entrySet().removeIf(entry -> isExpired(entry.getValue()));
    }

    private long currentEpochSecond() {
        return clock.instant().getEpochSecond();
    }
}
