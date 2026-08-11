package com.tingyao.ai.newapi.bootstrap.init.task;

import com.tingyao.ai.newapi.bootstrap.init.lifecycle.StartupHook;
import com.tingyao.ai.newapi.bootstrap.init.lifecycle.StartupStage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
@Service
public class PricingBootstrapService implements StartupHook {

    private static final Logger log = LoggerFactory.getLogger(PricingBootstrapService.class);

    @Override
    public StartupStage stage() {
        return StartupStage.PRICING_BOOTSTRAP;
    }

    @Override
    public void run() {
        log.info("Pricing bootstrap hook completed");
    }
}
