package com.tingyao.ai.newapi.domain.billing.accounting;

import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.infrastructure.persistence.token.repository.TokenRepository;
import com.tingyao.ai.newapi.infrastructure.persistence.user.repository.UserRepository;
import org.springframework.stereotype.Service;

@Service
public class WalletFundingService {

    private final UserRepository userRepository;
    private final TokenRepository tokenRepository;

    public WalletFundingService(UserRepository userRepository, TokenRepository tokenRepository) {
        this.userRepository = userRepository;
        this.tokenRepository = tokenRepository;
    }

    public void reserve(Integer userId, int quota) {
        reserve(userId, null, quota);
    }

    public void reserve(Integer userId, Integer tokenId, int quota) {
        if (quota <= 0) {
            return;
        }
        if (!userRepository.reserveQuota(userId, quota)) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "User quota is not enough");
        }
        if (tokenId != null && !tokenRepository.reserveQuota(tokenId, quota)) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "Token quota is not enough");
        }
    }

    public void refund(Integer userId, int quota) {
        refund(userId, null, quota);
    }

    public void refund(Integer userId, Integer tokenId, int quota) {
        if (quota <= 0) {
            return;
        }
        if (!userRepository.refundQuota(userId, quota)) {
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "User quota refund failed");
        }
        if (tokenId != null && !tokenRepository.refundQuota(tokenId, quota)) {
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "Token quota refund failed");
        }
    }
}
