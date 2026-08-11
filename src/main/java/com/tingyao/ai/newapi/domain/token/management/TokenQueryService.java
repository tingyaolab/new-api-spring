package com.tingyao.ai.newapi.domain.token.management;

import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.domain.token.key.TokenConstants;
import com.tingyao.ai.newapi.domain.token.key.TokenKeyCodec;
import com.tingyao.ai.newapi.infrastructure.persistence.token.entity.TokenEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.token.repository.TokenRepository;
import com.tingyao.ai.newapi.web.dto.token.TokenView;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.stereotype.Service;
@Service
public class TokenQueryService {

    private final TokenRepository tokenRepository;
    private final TokenKeyCodec tokenKeyCodec;
    private final TokenMaskingService tokenMaskingService;

    public TokenQueryService(TokenRepository tokenRepository,
                             TokenKeyCodec tokenKeyCodec,
                             TokenMaskingService tokenMaskingService) {
        this.tokenRepository = tokenRepository;
        this.tokenKeyCodec = tokenKeyCodec;
        this.tokenMaskingService = tokenMaskingService;
    }

    public TokenPageResult<TokenView> listTokens(Integer userId, int page, int pageSize) {
        ensurePersistenceAvailable();
        int normalizedPageSize = normalizePageSize(pageSize);
        long total = tokenRepository.countByUserId(userId);
        List<TokenView> items = tokenRepository.listByUserId(userId, calculateOffset(page, normalizedPageSize), normalizedPageSize)
                .stream()
                .map(this::toView)
                .toList();
        return new TokenPageResult<>(items, total, page, normalizedPageSize);
    }

    public TokenPageResult<TokenView> searchTokens(Integer userId,
                                                   String keyword,
                                                   String token,
                                                   int page,
                                                   int pageSize) {
        ensurePersistenceAvailable();
        int normalizedPageSize = normalizePageSize(pageSize);
        String normalizedTokenPrefix = normalizeTokenKeyword(token);
        String keywordPattern = toLikePattern(normalizeText(keyword));
        String tokenPattern = toLikePattern(normalizedTokenPrefix);
        long total = tokenRepository.countBySearch(userId, keywordPattern, tokenPattern);
        List<TokenView> items = tokenRepository.search(
                        userId,
                        keywordPattern,
                        tokenPattern,
                        calculateOffset(page, normalizedPageSize),
                        normalizedPageSize
                ).stream()
                .map(this::toView)
                .toList();
        return new TokenPageResult<>(items, total, page, normalizedPageSize);
    }

    public TokenView getToken(Integer userId, Integer tokenId) {
        ensurePersistenceAvailable();
        TokenEntity tokenEntity = tokenRepository.findByIdAndUserId(tokenId, userId)
                .orElseThrow(() -> new BusinessException(ErrorCode.INVALID_ARGUMENT, "Token not found"));
        return toView(tokenEntity);
    }

    public String getRawKey(Integer userId, Integer tokenId) {
        ensurePersistenceAvailable();
        TokenEntity tokenEntity = tokenRepository.findByIdAndUserId(tokenId, userId)
                .orElseThrow(() -> new BusinessException(ErrorCode.INVALID_ARGUMENT, "Token not found"));
        return tokenKeyCodec.decode(tokenEntity.getKeyCiphertext());
    }

    /** 批量导出当前用户拥有的完整令牌，调用方负责限制批量大小。 */
    public Map<Integer, String> getRawKeys(Integer userId, List<Integer> tokenIds) {
        ensurePersistenceAvailable();
        Map<Integer, String> keys = new LinkedHashMap<>();
        for (TokenEntity tokenEntity : tokenRepository.findByIdsAndUserId(tokenIds, userId)) {
            keys.put(tokenEntity.getId(), tokenKeyCodec.decode(tokenEntity.getKeyCiphertext()));
        }
        return keys;
    }

    private TokenView toView(TokenEntity tokenEntity) {
        String rawKey = tokenKeyCodec.decode(tokenEntity.getKeyCiphertext());
        return new TokenView(
                tokenEntity.getId(),
                tokenEntity.getUserId(),
                tokenMaskingService.mask(rawKey),
                tokenEntity.getStatus(),
                tokenEntity.getName(),
                tokenEntity.getCreatedTime(),
                tokenEntity.getAccessedTime(),
                tokenEntity.getExpiredTime(),
                tokenEntity.getRemainQuota(),
                tokenEntity.getUnlimitedQuota(),
                tokenEntity.getUsedQuota(),
                tokenEntity.getModelLimitsEnabled(),
                tokenEntity.getModelLimits(),
                tokenEntity.getAllowIps(),
                tokenEntity.getTokenGroup(),
                tokenEntity.getCrossGroupRetry()
        );
    }

    private int normalizePageSize(int pageSize) {
        if (pageSize < 1) {
            return TokenConstants.DEFAULT_PAGE_SIZE;
        }
        return Math.min(pageSize, TokenConstants.MAX_PAGE_SIZE);
    }

    private int calculateOffset(int page, int pageSize) {
        if (page < 1) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "page must be greater than zero");
        }
        return (page - 1) * pageSize;
    }

    private String normalizeTokenKeyword(String tokenKeyword) {
        String normalizedText = normalizeText(tokenKeyword);
        if (normalizedText == null) {
            return null;
        }
        if (normalizedText.startsWith(TokenConstants.TOKEN_PREFIX)) {
            return normalizedText.substring(TokenConstants.TOKEN_PREFIX.length());
        }
        return normalizedText;
    }

    private String normalizeText(String text) {
        if (text == null) {
            return null;
        }
        String trimmedText = text.trim();
        return trimmedText.isEmpty() ? null : trimmedText;
    }

    private String toLikePattern(String value) {
        return value == null ? null : TokenLikePattern.sanitize(value);
    }

    private void ensurePersistenceAvailable() {
        if (!tokenRepository.isPersistenceAvailable()) {
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "Token persistence is not available");
        }
    }
}
