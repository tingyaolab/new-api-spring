package com.tingyao.ai.newapi.domain.payment.topup;

import com.tingyao.ai.newapi.infrastructure.persistence.log.entity.LogEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.log.repository.LogRepository;
import com.tingyao.ai.newapi.infrastructure.persistence.topup.entity.TopupEntity;
import org.springframework.stereotype.Service;

import java.time.Instant;

@Service
public class TopupLogService {

    private static final int TOPUP_LOG_TYPE = 1;

    private final LogRepository logRepository;

    public TopupLogService(LogRepository logRepository) {
        this.logRepository = logRepository;
    }

    public void recordMockCompletion(TopupEntity topupEntity, int creditedQuota, String clientIp) {
        LogEntity logEntity = new LogEntity();
        logEntity.setUserId(topupEntity.getUserId());
        logEntity.setType(TOPUP_LOG_TYPE);
        logEntity.setQuota(creditedQuota);
        logEntity.setIp(clientIp == null ? "" : clientIp.trim());
        logEntity.setContent("Mock topup completed by administrator, tradeNo="
                + topupEntity.getTradeNo() + ", creditedQuota=" + creditedQuota);
        logEntity.setCreatedAt(Instant.now().getEpochSecond());
        logRepository.insert(logEntity);
    }

    public void recordEpayCompletion(TopupEntity topupEntity, int creditedQuota, String clientIp) {
        LogEntity logEntity = new LogEntity();
        logEntity.setUserId(topupEntity.getUserId());
        logEntity.setType(TOPUP_LOG_TYPE);
        logEntity.setQuota(creditedQuota);
        logEntity.setIp(clientIp == null ? "" : clientIp.trim());
        logEntity.setContent("Epay topup completed, tradeNo=" + topupEntity.getTradeNo()
                + ", money=" + topupEntity.getMoney()
                + ", paymentMethod=" + topupEntity.getPaymentMethod());
        logEntity.setCreatedAt(Instant.now().getEpochSecond());
        logRepository.insert(logEntity);
    }
}
