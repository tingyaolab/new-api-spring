package com.tingyao.ai.newapi.domain.payment.topup;

import com.tingyao.ai.newapi.domain.payment.topup.model.MockPaymentSession;
import org.springframework.stereotype.Service;

import java.util.UUID;

@Service
public class MockPaymentSessionService {

    public static final String PAYMENT_METHOD = "mock";
    public static final String PAYMENT_PROVIDER = "mock";

    public MockPaymentSession createSession(Integer userId) {
        String identifier = UUID.randomUUID().toString().replace("-", "");
        String tradeNo = "MOCK-" + userId + "-" + identifier;
        return new MockPaymentSession(tradeNo, "mock_" + identifier);
    }

    public MockPaymentSession createSubscriptionSession(Integer userId) {
        String identifier = UUID.randomUUID().toString().replace("-", "");
        String tradeNo = "MOCK-SUB-" + userId + "-" + identifier;
        return new MockPaymentSession(tradeNo, "mock_sub_" + identifier);
    }
}
