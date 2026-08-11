package com.tingyao.ai.newapi.web.controller.misc;

import com.tingyao.ai.newapi.domain.content.FrontendContentService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class FrontendContentControllerHttpTest {

    private FrontendContentService frontendContentService;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        frontendContentService = mock(FrontendContentService.class);
        mockMvc = MockMvcBuilders.standaloneSetup(new FrontendContentController(frontendContentService)).build();
    }

    @Test
    void exposesAllGoStaticContentPaths() throws Exception {
        when(frontendContentService.getHomePageContent()).thenReturn("home");
        when(frontendContentService.getNotice()).thenReturn("notice");
        when(frontendContentService.getAbout()).thenReturn("about");
        when(frontendContentService.getUserAgreement()).thenReturn("agreement");
        when(frontendContentService.getPrivacyPolicy()).thenReturn("privacy");

        assertContent("/api/home_page_content", "home");
        assertContent("/api/notice", "notice");
        assertContent("/api/about", "about");
        assertContent("/api/user-agreement", "agreement");
        assertContent("/api/privacy-policy", "privacy");
    }

    @Test
    void returnsGoCompatibleEmptyContentEnvelope() throws Exception {
        when(frontendContentService.getAbout()).thenReturn("");

        assertContent("/api/about", "");
    }

    private void assertContent(String path, String content) throws Exception {
        mockMvc.perform(get(path))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.message").value(""))
                .andExpect(jsonPath("$.data").value(content));
    }
}
