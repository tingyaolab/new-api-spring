package com.tingyao.ai.newapi.domain.relay.helper;

import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.domain.option.OptionService;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.entity.ChannelEntity;
import org.springframework.stereotype.Component;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;

@Component
public class ChannelKeyCodec {

    private static final String OPTION_CRYPTO_SECRET = "CryptoSecret";
    private static final String CIPHER_ALGORITHM = "AES/GCM/NoPadding";
    private static final int GCM_TAG_LENGTH = 128;
    private static final int GCM_NONCE_LENGTH = 12;

    private final OptionService optionService;

    public ChannelKeyCodec(OptionService optionService) {
        this.optionService = optionService;
    }

    public String decode(ChannelEntity channelEntity) {
        if (channelEntity == null) {
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "Relay channel is not available");
        }
        if (channelEntity.getKeyCiphertext() == null || channelEntity.getKeyCiphertext().isBlank()) {
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "Relay channel key is not configured");
        }

        // Phase 1 keeps backward compatibility with fixture/plaintext records that were inserted before AES-GCM landed.
        if (channelEntity.getKeyNonce() == null || channelEntity.getKeyNonce().isBlank()) {
            return channelEntity.getKeyCiphertext();
        }

        String cryptoSecret = optionService.getValue(OPTION_CRYPTO_SECRET)
                .filter(value -> !value.isBlank())
                .orElseThrow(() -> new BusinessException(ErrorCode.SYSTEM_ERROR, "CryptoSecret is not configured"));
        try {
            byte[] cipherBytes = Base64.getDecoder().decode(channelEntity.getKeyCiphertext());
            byte[] nonceBytes = Base64.getDecoder().decode(channelEntity.getKeyNonce());

            Cipher cipher = Cipher.getInstance(CIPHER_ALGORITHM);
            cipher.init(Cipher.DECRYPT_MODE, buildSecretKey(cryptoSecret), new GCMParameterSpec(GCM_TAG_LENGTH, nonceBytes));
            byte[] plainBytes = cipher.doFinal(cipherBytes);
            return new String(plainBytes, StandardCharsets.UTF_8);
        } catch (Exception exception) {
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "Failed to decode relay channel key");
        }
    }

    /**
     * 写入渠道密钥，并保持已有数据的加密形态。
     * 旧的明文兼容数据仍保持明文，已加密数据则使用新随机数重新加密。
     */
    public void replace(ChannelEntity channelEntity, String plainText) {
        if (channelEntity == null || plainText == null || plainText.isBlank()) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Relay channel key is required");
        }
        if (channelEntity.getKeyNonce() == null || channelEntity.getKeyNonce().isBlank()) {
            channelEntity.setKeyCiphertext(plainText);
            channelEntity.setKeyNonce(null);
            channelEntity.setKeyVersion(1);
            return;
        }

        String cryptoSecret = optionService.getValue(OPTION_CRYPTO_SECRET)
                .filter(value -> !value.isBlank())
                .orElseThrow(() -> new BusinessException(ErrorCode.SYSTEM_ERROR, "CryptoSecret is not configured"));
        try {
            byte[] nonceBytes = new byte[GCM_NONCE_LENGTH];
            new SecureRandom().nextBytes(nonceBytes);
            Cipher cipher = Cipher.getInstance(CIPHER_ALGORITHM);
            cipher.init(Cipher.ENCRYPT_MODE, buildSecretKey(cryptoSecret), new GCMParameterSpec(GCM_TAG_LENGTH, nonceBytes));
            byte[] cipherBytes = cipher.doFinal(plainText.getBytes(StandardCharsets.UTF_8));
            channelEntity.setKeyCiphertext(Base64.getEncoder().encodeToString(cipherBytes));
            channelEntity.setKeyNonce(Base64.getEncoder().encodeToString(nonceBytes));
            channelEntity.setKeyVersion(1);
        } catch (BusinessException exception) {
            throw exception;
        } catch (Exception exception) {
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "Failed to encode relay channel key");
        }
    }

    private SecretKeySpec buildSecretKey(String cryptoSecret) throws Exception {
        MessageDigest messageDigest = MessageDigest.getInstance("SHA-256");
        byte[] keyBytes = messageDigest.digest(cryptoSecret.getBytes(StandardCharsets.UTF_8));
        return new SecretKeySpec(keyBytes, "AES");
    }
}
