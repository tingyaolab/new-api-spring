package com.tingyao.ai.newapi.domain.log;

import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.infrastructure.persistence.log.repository.LogRepository;
import org.springframework.stereotype.Service;

@Service
public class LogCleanupService {

    private static final int DEFAULT_BATCH_SIZE = 100;

    private final LogRepository logRepository;

    public LogCleanupService(LogRepository logRepository) {
        this.logRepository = logRepository;
    }

    public long deleteHistoryLogs(long targetTimestamp) {
        if (targetTimestamp <= 0L) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "target timestamp is required");
        }
        // Legacy 清理依赖日志库
        if (!logRepository.isPersistenceAvailable()) {
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "Log persistence is not available");
        }

        long deletedCount = 0L;
        int deletedBatch;
        do {
            // Go legacy endpoint deletes in fixed batches.
            deletedBatch = logRepository.deleteBatchBefore(targetTimestamp, DEFAULT_BATCH_SIZE);
            deletedCount += deletedBatch;
        } while (deletedBatch >= DEFAULT_BATCH_SIZE);
        return deletedCount;
    }
}
