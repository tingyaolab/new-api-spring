package com.tingyao.ai.newapi.domain.quota;

import com.tingyao.ai.newapi.infrastructure.persistence.quota.entity.QuotaDataEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.quota.repository.QuotaDataRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

/** 将额度聚合缓冲区安全写入数据库。 */
@Service
public class QuotaDataFlushService {

    private static final Logger log = LoggerFactory.getLogger(QuotaDataFlushService.class);

    private final QuotaDataBuffer quotaDataBuffer;
    private final QuotaDataRepository quotaDataRepository;
    private final AtomicBoolean flushing = new AtomicBoolean(false);

    public QuotaDataFlushService(QuotaDataBuffer quotaDataBuffer,
                                 QuotaDataRepository quotaDataRepository) {
        this.quotaDataBuffer = quotaDataBuffer;
        this.quotaDataRepository = quotaDataRepository;
    }

    public int flush() {
        if (!quotaDataRepository.isPersistenceAvailable() || !flushing.compareAndSet(false, true)) {
            return 0;
        }
        try {
            List<QuotaDataEntity> snapshot = quotaDataBuffer.drain();
            List<QuotaDataEntity> failedEntries = new ArrayList<>();
            int flushedCount = 0;
            for (QuotaDataEntity quotaDataEntity : snapshot) {
                try {
                    quotaDataRepository.aggregate(quotaDataEntity);
                    flushedCount++;
                } catch (RuntimeException exception) {
                    failedEntries.add(quotaDataEntity);
                    log.warn("Quota data flush entry failed, userId={}, model={}, reason={}",
                            quotaDataEntity.getUserId(), quotaDataEntity.getModelName(), exception.getMessage());
                }
            }
            // 单条失败时重新放回缓冲区，避免一次数据库抖动造成统计数据丢失。
            quotaDataBuffer.restore(failedEntries);
            return flushedCount;
        } finally {
            flushing.set(false);
        }
    }
}
