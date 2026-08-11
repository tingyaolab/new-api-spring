package com.tingyao.ai.newapi.domain.token.management;

import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.domain.token.key.GeneratedToken;
import com.tingyao.ai.newapi.domain.token.key.TokenConstants;
import com.tingyao.ai.newapi.domain.token.key.TokenHashService;
import com.tingyao.ai.newapi.domain.token.key.TokenKeyCodec;
import com.tingyao.ai.newapi.domain.token.key.TokenKeyGenerator;
import com.tingyao.ai.newapi.infrastructure.persistence.token.entity.TokenEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.token.repository.TokenRepository;
import com.tingyao.ai.newapi.web.dto.token.TokenCreateRequest;
import com.tingyao.ai.newapi.web.dto.token.TokenUpdateRequest;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
@Service
public class TokenCommandService {

    private static final Logger log = LoggerFactory.getLogger(TokenCommandService.class);

    private final TokenRepository tokenRepository;
    private final TokenKeyGenerator tokenKeyGenerator;
    private final TokenHashService tokenHashService;
    private final TokenKeyCodec tokenKeyCodec;

    public TokenCommandService(TokenRepository tokenRepository,
                               TokenKeyGenerator tokenKeyGenerator,
                               TokenHashService tokenHashService,
                               TokenKeyCodec tokenKeyCodec) {
        this.tokenRepository = tokenRepository;
        this.tokenKeyGenerator = tokenKeyGenerator;
        this.tokenHashService = tokenHashService;
        this.tokenKeyCodec = tokenKeyCodec;
    }

    public void createToken(Integer userId, TokenCreateRequest request) {
        ensurePersistenceAvailable();
        validateQuota(request.getRemainQuota(), request.getUnlimitedQuota());

        long currentTokenCount = tokenRepository.countByUserId(userId);
        if (currentTokenCount >= TokenConstants.MAX_TOKENS_PER_USER) {
            throw new BusinessException(ErrorCode.BUSINESS_ERROR, "Maximum token count reached");
        }

        GeneratedToken generatedToken = generateUniqueToken();
        long currentTime = Instant.now().getEpochSecond();

        TokenEntity tokenEntity = new TokenEntity();
        tokenEntity.setUserId(userId);
        tokenEntity.setKeyPrefix(generatedToken.getKeyPrefix());
        // 哈希与密文均使用 Go 持久化语义中的裸 Key。
        tokenEntity.setKeyHash(tokenHashService.hashNormalizedKey(generatedToken.getRawKey()));
        tokenEntity.setKeyCiphertext(tokenKeyCodec.encode(generatedToken.getRawKey()));
        tokenEntity.setStatus(TokenConstants.STATUS_ENABLED);
        tokenEntity.setName(normalizeRequiredName(request.getName()));
        tokenEntity.setRemainQuota(resolveRemainQuota(request.getRemainQuota()));
        tokenEntity.setUnlimitedQuota(Boolean.TRUE.equals(request.getUnlimitedQuota()));
        tokenEntity.setUsedQuota(0);
        tokenEntity.setModelLimitsEnabled(Boolean.TRUE.equals(request.getModelLimitsEnabled()));
        tokenEntity.setModelLimits(normalizeOptional(request.getModelLimits(), ""));
        tokenEntity.setAllowIps(normalizeOptional(request.getAllowIps(), ""));
        tokenEntity.setTokenGroup(normalizeOptional(request.getTokenGroup(), ""));
        tokenEntity.setCrossGroupRetry(Boolean.TRUE.equals(request.getCrossGroupRetry()));
        tokenEntity.setCreatedTime(currentTime);
        tokenEntity.setAccessedTime(currentTime);
        tokenEntity.setExpiredTime(resolveExpiredTime(request.getExpiredTime()));

        tokenRepository.insert(tokenEntity);
        log.info("Token created, userId={}, tokenId={}", userId, tokenEntity.getId());
    }

    public void updateToken(Integer userId, TokenUpdateRequest request, boolean statusOnly) {
        ensurePersistenceAvailable();

        TokenEntity tokenEntity = tokenRepository.findByIdAndUserId(request.getId(), userId)
                .orElseThrow(() -> new BusinessException(ErrorCode.INVALID_ARGUMENT, "Token not found"));

        TokenEntity updateEntity = new TokenEntity();
        updateEntity.setId(tokenEntity.getId());

        if (statusOnly) {
            Integer status = request.getStatus();
            if (status == null) {
                throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "status must not be null");
            }
            validateEnableRequest(tokenEntity, status, tokenEntity.getExpiredTime(), tokenEntity.getRemainQuota(), tokenEntity.getUnlimitedQuota());
            updateEntity.setStatus(status);
            tokenRepository.update(updateEntity);
            return;
        }

        validateQuota(request.getRemainQuota(), request.getUnlimitedQuota());
        if (request.getStatus() == null) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "status must not be null");
        }
        validateEnableRequest(
                tokenEntity,
                request.getStatus(),
                resolveExpiredTime(request.getExpiredTime()),
                resolveRemainQuota(request.getRemainQuota()),
                Boolean.TRUE.equals(request.getUnlimitedQuota())
        );

        updateEntity.setName(normalizeRequiredName(request.getName()));
        updateEntity.setStatus(request.getStatus());
        updateEntity.setExpiredTime(resolveExpiredTime(request.getExpiredTime()));
        updateEntity.setRemainQuota(resolveRemainQuota(request.getRemainQuota()));
        updateEntity.setUnlimitedQuota(Boolean.TRUE.equals(request.getUnlimitedQuota()));
        updateEntity.setModelLimitsEnabled(Boolean.TRUE.equals(request.getModelLimitsEnabled()));
        updateEntity.setModelLimits(normalizeOptional(request.getModelLimits(), ""));
        updateEntity.setAllowIps(normalizeOptional(request.getAllowIps(), ""));
        updateEntity.setTokenGroup(normalizeOptional(request.getTokenGroup(), ""));
        updateEntity.setCrossGroupRetry(Boolean.TRUE.equals(request.getCrossGroupRetry()));
        tokenRepository.update(updateEntity);

        log.info("Token updated, userId={}, tokenId={}", userId, tokenEntity.getId());
    }

    public void deleteToken(Integer userId, Integer tokenId) {
        ensurePersistenceAvailable();

        TokenEntity tokenEntity = tokenRepository.findByIdAndUserId(tokenId, userId)
                .orElseThrow(() -> new BusinessException(ErrorCode.INVALID_ARGUMENT, "Token not found"));
        TokenEntity updateEntity = new TokenEntity();
        updateEntity.setId(tokenEntity.getId());
        updateEntity.setDeletedAt(LocalDateTime.ofInstant(Instant.now(), ZoneOffset.UTC));
        tokenRepository.update(updateEntity);
        log.info("Token deleted, userId={}, tokenId={}", userId, tokenId);
    }

    public int batchDeleteTokens(Integer userId, List<Integer> tokenIds) {
        ensurePersistenceAvailable();
        int deletedCount = tokenRepository.batchSoftDelete(
                userId,
                tokenIds,
                LocalDateTime.ofInstant(Instant.now(), ZoneOffset.UTC)
        );
        log.info("Tokens batch deleted, userId={}, deletedCount={}", userId, deletedCount);
        return deletedCount;
    }

    private GeneratedToken generateUniqueToken() {
        for (int attempt = 0; attempt < 5; attempt++) {
            GeneratedToken generatedToken = tokenKeyGenerator.generate();
            String keyHash = tokenHashService.hashNormalizedKey(generatedToken.getRawKey());
            if (tokenRepository.findByHash(keyHash).isEmpty()) {
                return generatedToken;
            }
        }
        throw new BusinessException(ErrorCode.SYSTEM_ERROR, "Failed to generate unique token");
    }

    private void validateQuota(Integer remainQuota, Boolean unlimitedQuota) {
        if (Boolean.TRUE.equals(unlimitedQuota)) {
            return;
        }
        if (remainQuota == null) {
            return;
        }
        if (remainQuota < 0) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "remain_quota must not be negative");
        }
    }

    private void validateEnableRequest(TokenEntity tokenEntity,
                                       Integer targetStatus,
                                       Long targetExpiredTime,
                                       Integer targetRemainQuota,
                                       Boolean targetUnlimitedQuota) {
        if (targetStatus == null || targetStatus != TokenConstants.STATUS_ENABLED) {
            return;
        }

        long expiredTime = targetExpiredTime == null ? -1L : targetExpiredTime;
        if (expiredTime != -1L && expiredTime <= Instant.now().getEpochSecond()) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Expired token cannot be enabled");
        }

        boolean unlimitedQuota = Boolean.TRUE.equals(targetUnlimitedQuota);
        int remainQuota = targetRemainQuota == null ? 0 : targetRemainQuota;
        if (!unlimitedQuota && remainQuota <= 0) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Exhausted token cannot be enabled");
        }
    }

    private String normalizeRequiredName(String name) {
        String normalizedName = normalizeOptional(name, null);
        if (normalizedName == null) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "name must not be blank");
        }
        if (normalizedName.length() > TokenConstants.MAX_TOKEN_NAME_LENGTH) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "name is too long");
        }
        return normalizedName;
    }

    private Integer resolveRemainQuota(Integer remainQuota) {
        return remainQuota == null ? 0 : remainQuota;
    }

    private long resolveExpiredTime(Long expiredTime) {
        if (expiredTime == null) {
            return -1L;
        }
        if (expiredTime != -1L && expiredTime <= Instant.now().getEpochSecond()) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "expired_time must be -1 or future time");
        }
        return expiredTime;
    }

    private String normalizeOptional(String text, String defaultValue) {
        if (text == null) {
            return defaultValue;
        }
        String trimmedText = text.trim();
        return trimmedText.isEmpty() ? defaultValue : trimmedText;
    }

    private void ensurePersistenceAvailable() {
        if (!tokenRepository.isPersistenceAvailable()) {
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "Token persistence is not available");
        }
    }
}
