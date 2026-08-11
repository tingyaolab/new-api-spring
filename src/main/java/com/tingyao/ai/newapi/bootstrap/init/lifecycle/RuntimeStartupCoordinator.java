package com.tingyao.ai.newapi.bootstrap.init.lifecycle;

import com.tingyao.ai.newapi.bootstrap.config.NewApiProperties;
import com.tingyao.ai.newapi.common.error.StartupException;
import java.util.Comparator;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
@Component
public class RuntimeStartupCoordinator implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(RuntimeStartupCoordinator.class);

    private final List<StartupHook> startupHooks;
    private final NewApiProperties newApiProperties;

    public RuntimeStartupCoordinator(List<StartupHook> startupHooks, NewApiProperties newApiProperties) {
        this.startupHooks = startupHooks;
        this.newApiProperties = newApiProperties;
    }

    @Override
    public void run(ApplicationArguments args) {
        log.info("Runtime startup started");

        for (StartupHook startupHook : startupHooks.stream()
                .sorted(Comparator.comparingInt(hook -> hook.stage().ordinal()))
                .toList()) {
            runStage(startupHook);
        }

        log.info("Runtime startup completed");
    }

    private void runStage(StartupHook startupHook) {
        StartupStage stage = startupHook.stage();

        try {
            startupHook.run();
        } catch (Exception exception) {
            log.error("Runtime startup failed, stage={}", stage.name(), exception);
            if (newApiProperties.getStartup().isFailFast()) {
                throw new StartupException(stage, exception);
            }
        }
    }
}
