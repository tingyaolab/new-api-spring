package com.tingyao.ai.newapi.domain.token.auth;

import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.common.error.I18nBusinessException;
import com.tingyao.ai.newapi.domain.token.key.TokenConstants;
import com.tingyao.ai.newapi.domain.token.key.TokenHashService;
import com.tingyao.ai.newapi.domain.token.key.TokenKeyCodec;
import com.tingyao.ai.newapi.infrastructure.persistence.token.entity.TokenEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.token.repository.TokenRepository;
import com.tingyao.ai.newapi.infrastructure.persistence.user.entity.UserEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.user.repository.UserRepository;
import com.tingyao.ai.newapi.support.auth.AuthConstants;
import com.tingyao.ai.newapi.support.i18n.constant.I18nMessageKeys;
import jakarta.servlet.http.HttpServletRequest;
import java.time.Instant;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
@Service
public class TokenAuthService {

    private static final Logger log = LoggerFactory.getLogger(TokenAuthService.class);

    private final TokenRepository tokenRepository;
    private final UserRepository userRepository;
    private final TokenHashService tokenHashService;
    private final TokenKeyCodec tokenKeyCodec;
    private final TokenIpRestrictionPolicy tokenIpRestrictionPolicy;
    private final TokenGroupRestrictionPolicy tokenGroupRestrictionPolicy;

    public TokenAuthService(TokenRepository tokenRepository,
                            UserRepository userRepository,
                            TokenHashService tokenHashService,
                            TokenKeyCodec tokenKeyCodec,
                            TokenIpRestrictionPolicy tokenIpRestrictionPolicy,
                            TokenGroupRestrictionPolicy tokenGroupRestrictionPolicy) {
        this.tokenRepository = tokenRepository;
        this.userRepository = userRepository;
        this.tokenHashService = tokenHashService;
        this.tokenKeyCodec = tokenKeyCodec;
        this.tokenIpRestrictionPolicy = tokenIpRestrictionPolicy;
        this.tokenGroupRestrictionPolicy = tokenGroupRestrictionPolicy;
    }

    public Optional<String> extractToken(HttpServletRequest request) {
        Optional<String> geminiToken = extractGeminiToken(request);
        if (geminiToken.isPresent()) {
            return geminiToken;
        }

        String authorization = request.getHeader(AuthConstants.HEADER_AUTHORIZATION);
        if (authorization != null && authorization.regionMatches(true, 0, "Bearer ", 0, 7)) {
            return Optional.of(authorization.substring(7).trim());
        }

        String apiKey = request.getHeader("x-api-key");
        if (apiKey != null && !apiKey.isBlank()) {
            return Optional.of(apiKey.trim());
        }
        return Optional.empty();
    }

    private Optional<String> extractGeminiToken(HttpServletRequest request) {
        if (!isGeminiCompatiblePath(request.getRequestURI())) {
            return Optional.empty();
        }

        String xGoogApiKey = request.getHeader("x-goog-api-key");
        if (xGoogApiKey != null && !xGoogApiKey.isBlank()) {
            return Optional.of(xGoogApiKey.trim());
        }

        String queryKey = request.getParameter("key");
        if (queryKey != null && !queryKey.isBlank()) {
            return Optional.of(queryKey.trim());
        }
        return Optional.empty();
    }

    private boolean isGeminiCompatiblePath(String requestUri) {
        return requestUri != null
                && (requestUri.startsWith("/v1beta/models")
                || requestUri.startsWith("/v1beta/openai/models")
                || requestUri.startsWith("/v1/models/"));
    }

    public ValidatedToken validate(String rawToken, boolean readOnly, String clientIp) {
        if (!tokenRepository.isPersistenceAvailable()) {
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "Token persistence is not available");
        }

        ParsedToken parsedToken = parseToken(rawToken);
        String keyHash = tokenHashService.hashNormalizedKey(parsedToken.getBaseKey());
        TokenEntity tokenEntity = tokenRepository.findByHash(keyHash)
                .orElseThrow(() -> new BusinessException(ErrorCode.UNAUTHORIZED, "Invalid token"));
        UserEntity userEntity = userRepository.findById(tokenEntity.getUserId())
                .orElseThrow(() -> new BusinessException(ErrorCode.UNAUTHORIZED, "Token owner not found"));

        validateUser(userEntity);
        validateToken(tokenEntity, readOnly);
        if (!readOnly) {
            tokenIpRestrictionPolicy.validate(tokenEntity.getAllowIps(), clientIp);
            tokenGroupRestrictionPolicy.validate(tokenEntity.getTokenGroup(), userEntity.getUserGroup());
        }
        Integer specificChannelId = resolveSpecificChannelId(parsedToken.getSpecificChannelPart(), userEntity);
        return new ValidatedToken(tokenEntity, userEntity, tokenKeyCodec.decode(tokenEntity.getKeyCiphertext()), specificChannelId);
    }

    private ParsedToken parseToken(String rawToken) {
        if (rawToken == null || rawToken.isBlank()) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED, "Token is required");
        }

        String normalizedToken = rawToken.trim();
        if (normalizedToken.startsWith(TokenConstants.TOKEN_PREFIX)) {
            normalizedToken = normalizedToken.substring(TokenConstants.TOKEN_PREFIX.length());
        }
        if (normalizedToken.isBlank()) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED, "Token is invalid");
        }
        String[] tokenParts = normalizedToken.split("-", 2);
        String baseKey = tokenParts[0].trim();
        if (baseKey.isBlank()) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED, "Token is invalid");
        }
        String specificChannelPart = tokenParts.length > 1 ? tokenParts[1].trim() : null;
        return new ParsedToken(baseKey, specificChannelPart);
    }

    private Integer resolveSpecificChannelId(String specificChannelPart, UserEntity userEntity) {
        if (specificChannelPart == null || specificChannelPart.isBlank()) {
            return null;
        }
        if (userEntity.getRole() == null || userEntity.getRole() < AuthConstants.ROLE_ADMIN_USER) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "Specific channel is only allowed for admin token users");
        }
        try {
            int channelId = Integer.parseInt(specificChannelPart);
            if (channelId <= 0) {
                throw new NumberFormatException("Channel id must be positive");
            }
            return channelId;
        } catch (NumberFormatException exception) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Specific channel id is invalid");
        }
    }

    private void validateUser(UserEntity userEntity) {
        if (userEntity.getStatus() != null && userEntity.getStatus() == AuthConstants.USER_STATUS_DISABLED) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED, "User is disabled");
        }
    }

    private void validateToken(TokenEntity tokenEntity, boolean readOnly) {
        Integer status = tokenEntity.getStatus();
        if (status == null || status == TokenConstants.STATUS_DISABLED) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED, "Token is disabled");
        }

        if (readOnly) {
            return;
        }

        long now = Instant.now().getEpochSecond();
        long expiredTime = tokenEntity.getExpiredTime() == null ? -1L : tokenEntity.getExpiredTime();
        if (status == TokenConstants.STATUS_EXPIRED) {
            throw invalidTokenException();
        }
        if (expiredTime != -1L && expiredTime < now) {
            persistRuntimeStatus(tokenEntity.getId(), TokenConstants.STATUS_EXPIRED);
            throw invalidTokenException();
        }

        boolean unlimitedQuota = Boolean.TRUE.equals(tokenEntity.getUnlimitedQuota());
        int remainQuota = tokenEntity.getRemainQuota() == null ? 0 : tokenEntity.getRemainQuota();
        if (status == TokenConstants.STATUS_EXHAUSTED) {
            throw invalidTokenException();
        }
        if (!unlimitedQuota && remainQuota <= 0) {
            persistRuntimeStatus(tokenEntity.getId(), TokenConstants.STATUS_EXHAUSTED);
            throw invalidTokenException();
        }
    }

    /** Go 对所有不可用令牌统一返回无效令牌，避免泄露具体状态。 */
    private I18nBusinessException invalidTokenException() {
        return new I18nBusinessException(ErrorCode.UNAUTHORIZED, I18nMessageKeys.TOKEN_INVALID);
    }

    /** 状态写回失败不改变本次认证拒绝结果。 */
    private void persistRuntimeStatus(Integer tokenId, int status) {
        try {
            if (!tokenRepository.updateStatus(tokenId, status)) {
                log.warn("Failed to update token runtime status, tokenId={}, status={}", tokenId, status);
            }
        } catch (RuntimeException exception) {
            log.warn("Failed to update token runtime status, tokenId={}, status={}",
                    tokenId, status, exception);
        }
    }

    private static class ParsedToken {

        private final String baseKey;
        private final String specificChannelPart;

        private ParsedToken(String baseKey, String specificChannelPart) {
            this.baseKey = baseKey;
            this.specificChannelPart = specificChannelPart;
        }

        public String getBaseKey() {
            return baseKey;
        }

        public String getSpecificChannelPart() {
            return specificChannelPart;
        }
    }
}
