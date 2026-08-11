package com.tingyao.ai.newapi.web.controller.payment;

import com.tingyao.ai.newapi.common.context.AuthContext;
import com.tingyao.ai.newapi.common.context.AuthContextHolder;
import com.tingyao.ai.newapi.domain.payment.compliance.PaymentComplianceService;
import com.tingyao.ai.newapi.domain.payment.redemption.RedemptionRedeemService;
import com.tingyao.ai.newapi.domain.payment.redemption.RedemptionUserLockService;
import com.tingyao.ai.newapi.domain.payment.topup.MockTopupInfoService;
import com.tingyao.ai.newapi.domain.payment.topup.TopupOrderQueryService;
import com.tingyao.ai.newapi.domain.payment.topup.TopupOrderService;
import com.tingyao.ai.newapi.domain.payment.topup.model.MockTopupCheckout;
import com.tingyao.ai.newapi.domain.payment.topup.model.MockTopupInfo;
import com.tingyao.ai.newapi.domain.payment.topup.model.MockTopupPaymentMethod;
import com.tingyao.ai.newapi.support.web.ClientIpResolver;
import com.tingyao.ai.newapi.web.view.payment.MockTopupCheckoutPageRenderer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;
import java.util.Map;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class TopupControllerHttpTest {

    private TopupOrderService topupOrderService;
    private MockTopupInfoService mockTopupInfoService;
    private MockTopupCheckoutPageRenderer checkoutPageRenderer;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        topupOrderService = mock(TopupOrderService.class);
        mockTopupInfoService = mock(MockTopupInfoService.class);
        checkoutPageRenderer = mock(MockTopupCheckoutPageRenderer.class);
        TopupOrderQueryService topupOrderQueryService = mock(TopupOrderQueryService.class);
        PaymentComplianceService paymentComplianceService = mock(PaymentComplianceService.class);
        RedemptionUserLockService redemptionUserLockService = mock(RedemptionUserLockService.class);
        RedemptionRedeemService redemptionRedeemService = mock(RedemptionRedeemService.class);
        TopupController controller = new TopupController(
                topupOrderService,
                topupOrderQueryService,
                mockTopupInfoService,
                paymentComplianceService,
                redemptionUserLockService,
                redemptionRedeemService,
                checkoutPageRenderer,
                new ClientIpResolver());
        mockMvc = MockMvcBuilders.standaloneSetup(controller).build();
        AuthContextHolder.set(new AuthContext(7, "user", "User", 1, 1, "default", false));
    }

    @AfterEach
    void tearDown() {
        AuthContextHolder.clear();
    }

    @Test
    void shouldServeWalletTopupInfoAndLocalCheckout() throws Exception {
        MockTopupInfo info = new MockTopupInfo(
                true, false, List.of(new MockTopupPaymentMethod("Mock Payment", "mock", 2L)),
                2L, 2L, List.of(), Map.of(), false, false, false, true, true, "2026-07");
        when(mockTopupInfoService.getInfo()).thenReturn(info);
        MockTopupCheckout checkout = new MockTopupCheckout("MOCK-7-abc", null, "pending");
        when(topupOrderService.openMockCheckout(7, "MOCK-7-abc", "mock_abc")).thenReturn(checkout);
        when(checkoutPageRenderer.render(checkout)).thenReturn("<html>pending</html>");

        mockMvc.perform(get("/api/user/topup/info"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));
        mockMvc.perform(post("/api/user/topup/mock/checkout")
                        .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                        .param("trade_no", "MOCK-7-abc")
                        .param("mock_session_id", "mock_abc"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.TEXT_HTML))
                .andExpect(content().string("<html>pending</html>"));

        verify(topupOrderService).openMockCheckout(7, "MOCK-7-abc", "mock_abc");
    }
}
