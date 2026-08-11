package com.tingyao.ai.newapi.web.controller.payment;

import com.tingyao.ai.newapi.support.web.ClientIpResolver;

import com.tingyao.ai.newapi.domain.payment.epay.EpayPaymentUrlBuilder;
import com.tingyao.ai.newapi.domain.payment.epay.EpayTopupService;
import com.tingyao.ai.newapi.domain.subscription.payment.epay.EpaySubscriptionService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.Map;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class EpayCallbackControllerHttpTest {

    private EpayTopupService topupService;
    private EpaySubscriptionService subscriptionService;
    private EpayPaymentUrlBuilder paymentUrlBuilder;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        topupService = mock(EpayTopupService.class);
        subscriptionService = mock(EpaySubscriptionService.class);
        paymentUrlBuilder = mock(EpayPaymentUrlBuilder.class);
        mockMvc = MockMvcBuilders.standaloneSetup(
                new EpayCallbackController(
                        topupService, subscriptionService, paymentUrlBuilder, new ClientIpResolver())).build();
    }

    @Test
    void walletNotifySupportsFormPostAndReturnsPlainText() throws Exception {
        when(topupService.handleNotify(any(Map.class), eq("127.0.0.1"))).thenReturn(true);

        mockMvc.perform(post("/api/user/epay/notify")
                        .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                        .param("out_trade_no", "USR7NOabc")
                        .param("sign", "signed"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.TEXT_PLAIN))
                .andExpect(content().string("success"));
    }

    @Test
    void subscriptionReturnSupportsQueryAndRedirectsToResolvedConsole() throws Exception {
        when(subscriptionService.handleReturn(any(Map.class), eq("127.0.0.1"))).thenReturn("pending");
        when(paymentUrlBuilder.buildSubscriptionConsoleUrl("pending"))
                .thenReturn("https://app.example.com/console/topup?pay=pending");

        mockMvc.perform(get("/api/subscription/epay/return")
                        .param("out_trade_no", "SUBUSR7NOabc")
                        .param("sign", "signed"))
                .andExpect(status().isFound())
                .andExpect(header().string(
                        "Location", "https://app.example.com/console/topup?pay=pending"));
    }
}
