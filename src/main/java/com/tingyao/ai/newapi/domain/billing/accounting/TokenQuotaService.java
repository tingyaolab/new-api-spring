package com.tingyao.ai.newapi.domain.billing.accounting;

import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.infrastructure.persistence.token.repository.TokenRepository;
import org.springframework.stereotype.Service;

@Service
public class TokenQuotaService {

    private final TokenRepository tokenRepository;

    public TokenQuotaService(TokenRepository tokenRepository) {
        this.tokenRepository = tokenRepository;
    }

    /** 预扣失败必须阻断后续资金源扣减。 */
    public void reserve(Integer tokenId, int quota) {
        if (tokenId == null || quota <= 0) {
            return;
        }
        if (!tokenRepository.reserveQuota(tokenId, quota)) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "Token quota is not enough");
        }
    }

    /** 资金源结算完成后，令牌调整失败不应回滚资金源。 */
    public boolean adjustAfterFundingSettled(Integer tokenId, int delta) {
        if (tokenId == null || delta == 0) {
            return true;
        }
        if (delta > 0) {
            return tokenRepository.reserveQuota(tokenId, delta);
        }
        return tokenRepository.refundQuota(tokenId, -delta);
    }

    /** 退款资金源后尽力返还令牌额度。 */
    public boolean refund(Integer tokenId, int quota) {
        if (tokenId == null || quota <= 0) {
            return true;
        }
        return tokenRepository.refundQuota(tokenId, quota);
    }
}
