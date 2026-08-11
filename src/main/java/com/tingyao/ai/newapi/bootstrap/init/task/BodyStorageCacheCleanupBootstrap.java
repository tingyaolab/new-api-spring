package com.tingyao.ai.newapi.bootstrap.init.task;

import com.tingyao.ai.newapi.bootstrap.init.lifecycle.StartupHook;
import com.tingyao.ai.newapi.bootstrap.init.lifecycle.StartupStage;
import com.tingyao.ai.newapi.support.web.body.BodyStorageCacheManager;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.time.Duration;

/** 启动时清理 Go 规定的五分钟前请求体缓存残留。 */
@Component
public class BodyStorageCacheCleanupBootstrap implements StartupHook {

    private static final Logger log = LoggerFactory.getLogger(BodyStorageCacheCleanupBootstrap.class);
    private static final Duration STARTUP_CACHE_MAX_AGE = Duration.ofMinutes(5);

    private final BodyStorageCacheManager cacheManager;

    public BodyStorageCacheCleanupBootstrap(BodyStorageCacheManager cacheManager) {
        this.cacheManager = cacheManager;
    }

    @Override
    public StartupStage stage() {
        return StartupStage.RUNTIME_STARTUP;
    }

    @Override
    public void run() {
        try {
            int deletedFiles = cacheManager.cleanupOlderThan(STARTUP_CACHE_MAX_AGE);
            log.info("Body cache startup cleanup completed, deletedFiles={}", deletedFiles);
        } catch (IOException exception) {
            log.warn("Body cache startup cleanup failed, reason={}", exception.getClass().getSimpleName());
        }
    }
}
