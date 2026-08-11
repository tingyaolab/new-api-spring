package com.tingyao.ai.newapi.web.controller.billing;

import com.tingyao.ai.newapi.common.context.TokenContext;
import com.tingyao.ai.newapi.common.context.TokenContextHolder;
import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.domain.billing.openai.OpenAiBillingQueryService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
public class BillingController {

    private final OpenAiBillingQueryService openAiBillingQueryService;

    public BillingController(OpenAiBillingQueryService openAiBillingQueryService) {
        this.openAiBillingQueryService = openAiBillingQueryService;
    }

    @GetMapping({"/dashboard/billing/subscription", "/v1/dashboard/billing/subscription"})
    public Map<String, Object> getSubscription() {
        return openAiBillingQueryService.buildSubscriptionResponse(requireTokenContext());
    }

    @GetMapping({"/dashboard/billing/usage", "/v1/dashboard/billing/usage"})
    public Map<String, Object> getUsage() {
        return openAiBillingQueryService.buildUsageResponse(requireTokenContext());
    }

    private TokenContext requireTokenContext() {
        TokenContext tokenContext = TokenContextHolder.get();
        if (tokenContext == null) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED, "Token authentication required");
        }
        return tokenContext;
    }
}
