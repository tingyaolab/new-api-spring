package com.tingyao.ai.newapi.domain.quota;

import com.tingyao.ai.newapi.infrastructure.persistence.quota.entity.QuotaDataEntity;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.locks.ReentrantLock;

/** 聚合高频额度用量，等待后台批量落库。 */
@Component
public class QuotaDataBuffer {

    private static final char KEY_SEPARATOR = '\0';

    private final ReentrantLock lock = new ReentrantLock();
    private final Map<String, QuotaDataEntity> entries = new LinkedHashMap<>();

    public void add(QuotaDataEntity quotaDataEntity) {
        if (quotaDataEntity == null) {
            return;
        }
        lock.lock();
        try {
            entries.merge(buildKey(quotaDataEntity), quotaDataEntity, this::merge);
        } finally {
            lock.unlock();
        }
    }

    public List<QuotaDataEntity> drain() {
        lock.lock();
        try {
            List<QuotaDataEntity> snapshot = new ArrayList<>(entries.values());
            entries.clear();
            return snapshot;
        } finally {
            lock.unlock();
        }
    }

    public void restore(List<QuotaDataEntity> quotaDataEntities) {
        if (quotaDataEntities == null || quotaDataEntities.isEmpty()) {
            return;
        }
        for (QuotaDataEntity quotaDataEntity : quotaDataEntities) {
            add(quotaDataEntity);
        }
    }

    public int size() {
        lock.lock();
        try {
            return entries.size();
        } finally {
            lock.unlock();
        }
    }

    private QuotaDataEntity merge(QuotaDataEntity current, QuotaDataEntity increment) {
        int mergedCount = Math.addExact(current.getCount(), increment.getCount());
        int mergedQuota = Math.addExact(current.getQuota(), increment.getQuota());
        int mergedTokenUsed = Math.addExact(current.getTokenUsed(), increment.getTokenUsed());
        current.setCount(mergedCount);
        current.setQuota(mergedQuota);
        current.setTokenUsed(mergedTokenUsed);
        return current;
    }

    private String buildKey(QuotaDataEntity quotaDataEntity) {
        return String.join(String.valueOf(KEY_SEPARATOR),
                String.valueOf(quotaDataEntity.getUserId()),
                normalizeKeyPart(quotaDataEntity.getUsername()),
                normalizeKeyPart(quotaDataEntity.getModelName()),
                String.valueOf(quotaDataEntity.getCreatedAt()),
                normalizeKeyPart(quotaDataEntity.getUseGroup()),
                String.valueOf(quotaDataEntity.getTokenId()),
                String.valueOf(quotaDataEntity.getChannelId()),
                normalizeKeyPart(quotaDataEntity.getNodeName()));
    }

    private String normalizeKeyPart(String value) {
        return value == null ? "" : value;
    }
}
