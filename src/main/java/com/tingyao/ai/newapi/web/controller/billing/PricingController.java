package com.tingyao.ai.newapi.web.controller.billing;

import com.tingyao.ai.newapi.common.context.AuthContext;
import com.tingyao.ai.newapi.common.context.AuthContextHolder;
import com.tingyao.ai.newapi.domain.billing.query.PricingQueryService;
import com.tingyao.ai.newapi.web.annotation.HeaderNavModuleAuth;
import com.tingyao.ai.newapi.web.dto.billing.PricingResponse;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
public class PricingController {

    private final PricingQueryService pricingQueryService;

    public PricingController(PricingQueryService pricingQueryService) {
        this.pricingQueryService = pricingQueryService;
    }

    @GetMapping("/pricing")
    @HeaderNavModuleAuth("pricing")
    public PricingResponse getPricing() {
        AuthContext authContext = AuthContextHolder.get();
        String userGroup = authContext == null ? "" : authContext.getUserGroup();
        return pricingQueryService.getPricing(userGroup);
    }
}
