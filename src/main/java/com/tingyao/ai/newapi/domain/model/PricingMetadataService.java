package com.tingyao.ai.newapi.domain.model;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

@Service
public class PricingMetadataService {

    private static final Logger log = LoggerFactory.getLogger(PricingMetadataService.class);

    public void refreshPricing() {
        log.info("Pricing metadata refresh requested");
    }
}
