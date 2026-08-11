package com.tingyao.ai.newapi.infrastructure.persistence.log.repository;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.tingyao.ai.newapi.domain.log.LogSearchCriteria;
import com.tingyao.ai.newapi.domain.log.LogStatResult;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.entity.ChannelEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.repository.ChannelRepository;
import com.tingyao.ai.newapi.infrastructure.persistence.log.clickhouse.ClickHouseLogStore;
import com.tingyao.ai.newapi.infrastructure.persistence.log.entity.LogEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.log.mapper.LogMapper;
import com.tingyao.ai.newapi.support.util.RequestIdGenerator;
import org.springframework.beans.factory.ObjectProvider;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Repository;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Repository
public class LogRepository {

    private static final Logger log = LoggerFactory.getLogger(LogRepository.class);

    private final ObjectProvider<LogMapper> logMapperProvider;
    private final ClickHouseLogStore clickHouseLogStore;
    private final ChannelRepository channelRepository;
    private final RequestIdGenerator requestIdGenerator;

    public LogRepository(ObjectProvider<LogMapper> logMapperProvider,
                         ClickHouseLogStore clickHouseLogStore,
                         ChannelRepository channelRepository,
                         RequestIdGenerator requestIdGenerator) {
        this.logMapperProvider = logMapperProvider;
        this.clickHouseLogStore = clickHouseLogStore;
        this.channelRepository = channelRepository;
        this.requestIdGenerator = requestIdGenerator;
    }

    public boolean isPersistenceAvailable() {
        return clickHouseLogStore.isEnabled() || logMapperProvider.getIfAvailable() != null;
    }

    public void insert(LogEntity logEntity) {
        if (logEntity == null) {
            return;
        }
        if (logEntity.getRequestId() == null || logEntity.getRequestId().isBlank()) {
            logEntity.setRequestId(requestIdGenerator.generate());
        }
        try {
            if (clickHouseLogStore.isEnabled()) {
                clickHouseLogStore.insert(logEntity);
                return;
            }
            LogMapper logMapper = logMapperProvider.getIfAvailable();
            if (logMapper != null) {
                logMapper.insert(logEntity);
            }
        } catch (RuntimeException exception) {
            // 对齐 Go：日志失败只进入诊断日志，不回滚已经完成的主业务。
            log.error("Failed to persist usage log, type={}, requestId={}",
                    logEntity.getType(), logEntity.getRequestId(), exception);
        }
    }

    public List<LogEntity> listRecentByTokenId(Integer tokenId, int maxItems) {
        if (clickHouseLogStore.isEnabled()) {
            if (tokenId == null || tokenId <= 0 || maxItems <= 0) {
                return List.of();
            }
            return clickHouseLogStore.listRecentByTokenId(tokenId, maxItems);
        }
        LogMapper logMapper = logMapperProvider.getIfAvailable();
        if (logMapper == null || tokenId == null || tokenId <= 0 || maxItems <= 0) {
            return List.of();
        }

        LambdaQueryWrapper<LogEntity> queryWrapper = new LambdaQueryWrapper<LogEntity>()
                .eq(LogEntity::getTokenId, tokenId)
                .orderByDesc(LogEntity::getId)
                .last("LIMIT " + maxItems);
        return logMapper.selectList(queryWrapper);
    }

    public List<LogEntity> searchLogs(LogSearchCriteria criteria,
                                      int offset,
                                      int limit,
                                      boolean withChannelName,
                                      boolean userView) {
        if (clickHouseLogStore.isEnabled()) {
            if (criteria == null || offset < 0 || limit <= 0) {
                return List.of();
            }
            List<LogEntity> logs = clickHouseLogStore.searchLogs(criteria, offset, limit);
            if (withChannelName) {
                populateChannelNames(logs);
            }
            return logs;
        }
        LogMapper logMapper = logMapperProvider.getIfAvailable();
        if (logMapper == null || criteria == null || offset < 0 || limit <= 0) {
            return List.of();
        }
        return logMapper.selectLogs(criteria, offset, limit, withChannelName, userView);
    }

    public long countLogs(LogSearchCriteria criteria, boolean userView) {
        if (clickHouseLogStore.isEnabled()) {
            return criteria == null ? 0L : clickHouseLogStore.countLogs(criteria, userView);
        }
        LogMapper logMapper = logMapperProvider.getIfAvailable();
        if (logMapper == null || criteria == null) {
            return 0L;
        }
        return logMapper.countLogs(criteria, userView);
    }

    public LogStatResult sumUsageStat(LogSearchCriteria criteria, long recentSince) {
        if (clickHouseLogStore.isEnabled()) {
            return criteria == null ? new LogStatResult() : clickHouseLogStore.sumUsageStat(criteria, recentSince);
        }
        LogMapper logMapper = logMapperProvider.getIfAvailable();
        if (logMapper == null || criteria == null) {
            return new LogStatResult();
        }
        Integer quota = logMapper.sumQuota(criteria);
        LogStatResult statResult = logMapper.sumRpmTpm(criteria, recentSince);
        if (statResult == null) {
            statResult = new LogStatResult();
        }
        statResult.setQuota(quota == null ? 0 : quota);
        return statResult;
    }

    public long countBefore(long targetTimestamp) {
        if (clickHouseLogStore.isEnabled()) {
            return targetTimestamp <= 0L ? 0L : clickHouseLogStore.countBefore(targetTimestamp);
        }
        LogMapper logMapper = logMapperProvider.getIfAvailable();
        if (logMapper == null || targetTimestamp <= 0L) {
            return 0L;
        }
        return logMapper.countBefore(targetTimestamp);
    }

    public int deleteBatchBefore(long targetTimestamp, int batchSize) {
        if (clickHouseLogStore.isEnabled()) {
            if (targetTimestamp <= 0L || batchSize <= 0) {
                return 0;
            }
            return clickHouseLogStore.deleteBefore(targetTimestamp);
        }
        LogMapper logMapper = logMapperProvider.getIfAvailable();
        if (logMapper == null || targetTimestamp <= 0L || batchSize <= 0) {
            return 0;
        }
        return logMapper.deleteBatchBefore(targetTimestamp, batchSize);
    }

    private void populateChannelNames(List<LogEntity> logs) {
        LinkedHashSet<Integer> channelIds = logs.stream()
                .map(LogEntity::getChannelId)
                .filter(channelId -> channelId != null && channelId > 0)
                .collect(Collectors.toCollection(LinkedHashSet::new));
        if (channelIds.isEmpty()) {
            return;
        }
        Map<Integer, ChannelEntity> channels = channelRepository.listByIds(channelIds).stream()
                .collect(Collectors.toMap(ChannelEntity::getId, Function.identity(), (left, right) -> left));
        for (LogEntity logEntity : logs) {
            ChannelEntity channelEntity = channels.get(logEntity.getChannelId());
            if (channelEntity != null) {
                logEntity.setChannelName(channelEntity.getName());
            }
        }
    }
}
