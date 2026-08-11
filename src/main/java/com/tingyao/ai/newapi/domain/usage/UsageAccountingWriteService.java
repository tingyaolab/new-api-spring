package com.tingyao.ai.newapi.domain.usage;

import com.tingyao.ai.newapi.domain.option.OptionService;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.repository.ChannelRepository;
import com.tingyao.ai.newapi.infrastructure.persistence.user.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/** 在实时直写与安全批处理之间统一分发使用量统计。 */
@Service
public class UsageAccountingWriteService {

    private static final Logger log = LoggerFactory.getLogger(UsageAccountingWriteService.class);
    private static final String BATCH_UPDATE_ENABLED_OPTION = "BatchUpdateEnabled";

    private final OptionService optionService;
    private final UsageAccountingBuffer usageAccountingBuffer;
    private final UserRepository userRepository;
    private final ChannelRepository channelRepository;

    public UsageAccountingWriteService(OptionService optionService,
                                       UsageAccountingBuffer usageAccountingBuffer,
                                       UserRepository userRepository,
                                       ChannelRepository channelRepository) {
        this.optionService = optionService;
        this.usageAccountingBuffer = usageAccountingBuffer;
        this.userRepository = userRepository;
        this.channelRepository = channelRepository;
    }

    public void record(Integer userId, Integer channelId, int quota) {
        if (isBatchUpdateEnabled()
                && userRepository.isPersistenceAvailable()
                && channelRepository.isPersistenceAvailable()) {
            usageAccountingBuffer.add(userId, channelId, quota);
            return;
        }
        updateRequestCount(userId, 1L);
        if (quota > 0) {
            updateChannelUsedQuota(channelId, quota);
        }
    }

    boolean updateRequestCount(Integer userId, long count) {
        if (userId == null || count <= 0) {
            return true;
        }
        try {
            if (userRepository.increaseRequestCount(userId, count)) {
                return true;
            }
        } catch (RuntimeException exception) {
            log.warn("Usage request count update failed, userId={}, count={}, reason={}",
                    userId, count, exception.getMessage());
            return false;
        }
        log.warn("Usage request count update skipped, userId={}, count={}", userId, count);
        return false;
    }

    boolean updateChannelUsedQuota(Integer channelId, long quota) {
        if (channelId == null || quota <= 0) {
            return true;
        }
        try {
            if (channelRepository.increaseUsedQuota(channelId, quota)) {
                return true;
            }
        } catch (RuntimeException exception) {
            log.warn("Usage channel quota update failed, channelId={}, quota={}, reason={}",
                    channelId, quota, exception.getMessage());
            return false;
        }
        log.warn("Usage channel quota update skipped, channelId={}, quota={}", channelId, quota);
        return false;
    }

    public boolean isBatchUpdateEnabled() {
        return optionService.getValue(BATCH_UPDATE_ENABLED_OPTION)
                .map(Boolean::parseBoolean)
                .orElse(false);
    }
}
