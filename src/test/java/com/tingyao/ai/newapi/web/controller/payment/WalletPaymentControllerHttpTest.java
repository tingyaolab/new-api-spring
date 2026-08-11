package com.tingyao.ai.newapi.web.controller.payment;

import com.tingyao.ai.newapi.common.context.AuthContext;
import com.tingyao.ai.newapi.common.context.AuthContextHolder;
import com.tingyao.ai.newapi.domain.payment.topup.TopupOrderService;
import com.tingyao.ai.newapi.domain.payment.epay.EpayTopupService;
import com.tingyao.ai.newapi.domain.payment.topup.model.MockTopupOrderResult;
import com.tingyao.ai.newapi.domain.payment.topup.model.TopupPricing;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.math.BigDecimal;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class WalletPaymentControllerHttpTest {

    private TopupOrderService topupOrderService;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        topupOrderService = mock(TopupOrderService.class);
        mockMvc = MockMvcBuilders.standaloneSetup(
                new WalletPaymentController(topupOrderService, mock(EpayTopupService.class))).build();
        AuthContextHolder.set(new AuthContext(7, "user", "User", 1, 1, "default", false));
    }

    @AfterEach
    void tearDown() {
        AuthContextHolder.clear();
    }

    @Test
    void shouldServeGoWalletPaymentRoutes() throws Exception {
        when(topupOrderService.previewMockOrder(2L, "default"))
                .thenReturn(new TopupPricing(2L, new BigDecimal("2.50")));
        when(topupOrderService.createMockOrder(7, 2L, "default"))
                .thenReturn(new MockTopupOrderResult("MOCK-7-abc", "mock_abc", "pending", new BigDecimal("2.50")));

        mockMvc.perform(post("/api/user/amount")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"amount\":2}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("success"))
                .andExpect(jsonPath("$.data").value("2.50"));
        mockMvc.perform(post("/api/user/pay")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"amount\":2,\"payment_method\":\"mock\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("success"))
                .andExpect(jsonPath("$.data.trade_no").value("MOCK-7-abc"))
                .andExpect(jsonPath("$.url").value("/api/user/topup/mock/checkout"));

        verify(topupOrderService).previewMockOrder(2L, "default");
        verify(topupOrderService).createMockOrder(7, 2L, "default");
    }
}
