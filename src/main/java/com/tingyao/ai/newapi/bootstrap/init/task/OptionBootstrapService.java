package com.tingyao.ai.newapi.bootstrap.init.task;

import com.tingyao.ai.newapi.bootstrap.config.NewApiProperties;
import com.tingyao.ai.newapi.bootstrap.init.lifecycle.SetupStateService;
import com.tingyao.ai.newapi.bootstrap.init.lifecycle.SetupStateSnapshot;
import com.tingyao.ai.newapi.bootstrap.init.lifecycle.StartupHook;
import com.tingyao.ai.newapi.bootstrap.init.lifecycle.StartupStage;
import com.tingyao.ai.newapi.domain.option.OptionService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
@Service
public class OptionBootstrapService implements StartupHook {

    private static final Logger log = LoggerFactory.getLogger(OptionBootstrapService.class);

    private final OptionService optionService;
    private final SetupStateService setupStateService;
    private final NewApiProperties newApiProperties;

    public OptionBootstrapService(OptionService optionService,
                                  SetupStateService setupStateService,
                                  NewApiProperties newApiProperties) {
        this.optionService = optionService;
        this.setupStateService = setupStateService;
        this.newApiProperties = newApiProperties;
    }

    @Override
    public StartupStage stage() {
        return StartupStage.OPTION_BOOTSTRAP;
    }

    @Override
    public void run() {
        if (!newApiProperties.getOption().isBootstrapEnabled()) {
            log.info("Option bootstrap skipped because bootstrap is disabled");
            return;
        }

        SetupStateSnapshot setupStateSnapshot = setupStateService.refreshSnapshot();
        if (!setupStateSnapshot.isSetupRecordExists() && setupStateSnapshot.isRootUserExists()) {
            try {
                // 对齐 Go CheckSetup：启动时修复只有 Root 用户的历史状态。
                setupStateService.createSetupRecord();
                setupStateSnapshot = setupStateService.refreshSnapshot();
            } catch (RuntimeException exception) {
                log.warn("Setup record recovery failed for existing root user, reason={}",
                        exception.getClass().getSimpleName());
            }
        }
        log.info("Setup state bootstrap completed, initialized={}, setupRecordExists={}, rootUserExists={}",
                setupStateSnapshot.isInitialized(),
                setupStateSnapshot.isSetupRecordExists(),
                setupStateSnapshot.isRootUserExists());

        optionService.loadSnapshot();
        log.info("Option bootstrap completed, definitionCount={}, snapshotSize={}",
                optionService.getDefinitionCount(),
                optionService.getCurrentSnapshot().getValues().size());
    }
}
