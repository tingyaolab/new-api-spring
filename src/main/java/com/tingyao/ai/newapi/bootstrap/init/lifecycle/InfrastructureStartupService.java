package com.tingyao.ai.newapi.bootstrap.init.lifecycle;

import com.tingyao.ai.newapi.bootstrap.config.NewApiProperties;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import javax.sql.DataSource;
import org.flywaydb.core.api.MigrationInfo;
import org.flywaydb.core.Flyway;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
@Service
public class InfrastructureStartupService implements StartupHook {

    private static final Logger log = LoggerFactory.getLogger(InfrastructureStartupService.class);

    private final ObjectProvider<DataSource> dataSourceProvider;
    private final ObjectProvider<Flyway> flywayProvider;
    private final NewApiProperties newApiProperties;

    public InfrastructureStartupService(ObjectProvider<DataSource> dataSourceProvider,
                                        ObjectProvider<Flyway> flywayProvider,
                                        NewApiProperties newApiProperties) {
        this.dataSourceProvider = dataSourceProvider;
        this.flywayProvider = flywayProvider;
        this.newApiProperties = newApiProperties;
    }

    @Override
    public StartupStage stage() {
        return StartupStage.INFRASTRUCTURE_BOOTSTRAP;
    }

    @Override
    public void run() {
        validateDatasource();
        logRedisBootstrapPoint();
        log.info("Infrastructure bootstrap completed");
    }

    private void validateDatasource() {
        if (!newApiProperties.getDatasource().isEnabled()) {
            log.info("Datasource bootstrap skipped because datasource is disabled");
            return;
        }

        DataSource dataSource = dataSourceProvider.getIfAvailable();
        if (dataSource == null) {
            throw new IllegalStateException("Datasource is enabled but no DataSource bean is available");
        }

        try (Connection connection = dataSource.getConnection()) {
            DatabaseMetaData metaData = connection.getMetaData();
            log.info("Datasource bootstrap completed, product={}, url={}",
                    metaData.getDatabaseProductName(),
                    metaData.getURL());
        } catch (Exception exception) {
            throw new IllegalStateException("Datasource bootstrap failed", exception);
        }

        Flyway flyway = flywayProvider.getIfAvailable();
        if (flyway == null) {
            log.info("Flyway bootstrap skipped because Flyway bean is unavailable");
            return;
        }

        MigrationInfo current = flyway.info().current();
        String version = current == null ? "NONE" : current.getVersion().getVersion();
        log.info("Flyway bootstrap completed, currentVersion={}", version);
    }

    private void logRedisBootstrapPoint() {
        if (!newApiProperties.getRedis().isEnabled()) {
            log.info("Redis bootstrap hook skipped because redis is disabled");
            return;
        }
        log.info("Redis bootstrap hook is ready");
    }
}
