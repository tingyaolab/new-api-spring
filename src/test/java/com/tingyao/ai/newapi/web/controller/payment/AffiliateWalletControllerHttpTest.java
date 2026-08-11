package com.tingyao.ai.newapi.web.controller.payment;

import com.tingyao.ai.newapi.common.context.AuthContext;
import com.tingyao.ai.newapi.common.context.AuthContextHolder;
import com.tingyao.ai.newapi.domain.payment.affiliate.AffiliateWalletService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class AffiliateWalletControllerHttpTest {

    private AffiliateWalletService affiliateWalletService;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        affiliateWalletService = mock(AffiliateWalletService.class);
        mockMvc = MockMvcBuilders.standaloneSetup(new AffiliateWalletController(affiliateWalletService)).build();
        AuthContextHolder.set(new AuthContext(7, "user", "User", 1, 1, "default", false));
    }

    @AfterEach
    void tearDown() {
        AuthContextHolder.clear();
    }

    @Test
    void shouldServeGoWalletAffiliateRoutes() throws Exception {
        when(affiliateWalletService.getAffiliateCode(7)).thenReturn("Ab12");

        mockMvc.perform(get("/api/user/aff"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data").value("Ab12"));
        mockMvc.perform(post("/api/user/aff_transfer")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"quota\":500000}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.message").value("转移成功"));

        verify(affiliateWalletService).transferAffiliateQuota(7, 500000);
    }
}
