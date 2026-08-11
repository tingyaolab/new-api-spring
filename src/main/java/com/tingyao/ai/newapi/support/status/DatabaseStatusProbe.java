package com.tingyao.ai.newapi.support.status;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;

import javax.sql.DataSource;
import java.sql.Connection;
import java.util.concurrent.TimeUnit;
import java.util.function.LongSupplier;

/** 复现 Go PingDB 的数据库探活和成功缓存。 */
@Service
public class DatabaseStatusProbe {

    private static final Logger log = LoggerFactory.getLogger(DatabaseStatusProbe.class);
    private static final long SUCCESS_CACHE_NANOS = TimeUnit.SECONDS.toNanos(10);
    private static final int VALIDATION_TIMEOUT_SECONDS = 5;

    private final ObjectProvider<DataSource> dataSourceProvider;
    private final LongSupplier nanoTimeSupplier;
    private boolean successfulPingRecorded;
    private long lastSuccessfulPingNanos;

    /** Spring 生产环境使用系统单调时钟。 */
    @Autowired
    public DatabaseStatusProbe(ObjectProvider<DataSource> dataSourceProvider) {
        this(dataSourceProvider, System::nanoTime);
    }

    DatabaseStatusProbe(ObjectProvider<DataSource> dataSourceProvider, LongSupplier nanoTimeSupplier) {
        this.dataSourceProvider = dataSourceProvider;
        this.nanoTimeSupplier = nanoTimeSupplier;
    }

    /** 同一时刻只执行一次探活，与 Go 的 pingMutex 一致。 */
    public synchronized boolean ping() {
        long currentNanos = nanoTimeSupplier.getAsLong();
        if (isSuccessCacheValid(currentNanos)) {
            return true;
        }

        try {
            DataSource dataSource = dataSourceProvider.getIfAvailable();
            if (dataSource == null) {
                log.warn("Database status probe failed because no DataSource is available");
                return false;
            }
            try (Connection connection = dataSource.getConnection()) {
                if (!connection.isValid(VALIDATION_TIMEOUT_SECONDS)) {
                    log.warn("Database status probe failed because the connection is invalid");
                    return false;
                }
            }
        } catch (Exception exception) {
            // 失败结果不缓存，后续管理员请求仍会重新探活。
            log.warn("Database status probe failed", exception);
            return false;
        }

        successfulPingRecorded = true;
        lastSuccessfulPingNanos = nanoTimeSupplier.getAsLong();
        log.info("Database status probe succeeded");
        return true;
    }

    private boolean isSuccessCacheValid(long currentNanos) {
        return successfulPingRecorded
                && currentNanos - lastSuccessfulPingNanos < SUCCESS_CACHE_NANOS;
    }
}
