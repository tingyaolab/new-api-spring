package com.tingyao.ai.newapi.domain.channel.codex;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.domain.channel.ChannelCacheRefreshService;
import com.tingyao.ai.newapi.domain.channel.codex.model.CodexOAuthCredential;
import com.tingyao.ai.newapi.domain.relay.helper.ChannelKeyCodec;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.entity.ChannelEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.repository.ChannelRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

/** 扫描并刷新即将过期的 Codex OAuth 凭证。 */
@Service
public class CodexCredentialAutoRefreshService {

    private static final Logger log = LoggerFactory.getLogger(CodexCredentialAutoRefreshService.class);
    private static final int BATCH_SIZE = 200;
    private static final Duration REFRESH_THRESHOLD = Duration.ofDays(1);

    private final ChannelRepository channelRepository;
    private final ChannelKeyCodec channelKeyCodec;
    private final CodexChannelService codexChannelService;
    private final ChannelCacheRefreshService channelCacheRefreshService;
    private final ObjectMapper objectMapper;
    private final Clock clock;
    private final AtomicBoolean running = new AtomicBoolean(false);

    public CodexCredentialAutoRefreshService(ChannelRepository channelRepository,
                                             ChannelKeyCodec channelKeyCodec,
                                             CodexChannelService codexChannelService,
                                             ChannelCacheRefreshService channelCacheRefreshService,
                                             ObjectMapper objectMapper,
                                             Clock clock) {
        this.channelRepository = channelRepository;
        this.channelKeyCodec = channelKeyCodec;
        this.codexChannelService = codexChannelService;
        this.channelCacheRefreshService = channelCacheRefreshService;
        this.objectMapper = objectMapper;
        this.clock = clock;
    }

    public int refreshExpiringCredentials() {
        if (!running.compareAndSet(false, true)) {
            return 0;
        }
        try {
            int refreshedCount = scanCandidates();
            if (refreshedCount > 0) {
                // 批次结束后统一刷新，避免每个渠道都重建全量路由缓存。
                channelCacheRefreshService.refresh();
            }
            return refreshedCount;
        } finally {
            running.set(false);
        }
    }

    private int scanCandidates() {
        int refreshedCount = 0;
        Integer afterId = null;
        while (true) {
            List<ChannelEntity> channels = channelRepository
                    .listCodexCredentialRefreshCandidates(afterId, BATCH_SIZE);
            if (channels.isEmpty()) {
                return refreshedCount;
            }
            for (ChannelEntity channel : channels) {
                afterId = channel.getId();
                if (shouldRefresh(channel) && codexChannelService.refreshCredentialForAutoRefresh(channel)) {
                    refreshedCount++;
                    log.info("Codex credential auto-refreshed, channelId={}, channelName={}",
                            channel.getId(), channel.getName());
                }
            }
            if (channels.size() < BATCH_SIZE) {
                return refreshedCount;
            }
        }
    }

    private boolean shouldRefresh(ChannelEntity channel) {
        try {
            if (isMultiKey(channel)) {
                return false;
            }
            String rawKey = channelKeyCodec.decode(channel);
            if (rawKey == null || rawKey.isBlank()) {
                return false;
            }
            CodexOAuthCredential credential = objectMapper.readValue(rawKey, CodexOAuthCredential.class);
            if (credential == null || credential.getRefreshToken() == null || credential.getRefreshToken().isBlank()) {
                return false;
            }
            return isWithinRefreshThreshold(credential.getExpired());
        } catch (Exception exception) {
            return false;
        }
    }

    private boolean isWithinRefreshThreshold(String expired) {
        if (expired == null || expired.isBlank()) {
            return true;
        }
        try {
            Instant expiresAt = Instant.parse(expired.trim());
            return !expiresAt.isAfter(clock.instant().plus(REFRESH_THRESHOLD));
        } catch (DateTimeParseException exception) {
            // Go 对无法解析的过期时间也尝试刷新。
            return true;
        }
    }

    private boolean isMultiKey(ChannelEntity channel) {
        try {
            return objectMapper.readTree(channel.getChannelInfo()).path("is_multi_key").asBoolean(false);
        } catch (Exception exception) {
            return false;
        }
    }
}
