package com.tingyao.ai.newapi.web.controller.model;

import com.tingyao.ai.newapi.domain.model.UserModelQueryService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.math.BigDecimal;
import java.util.Map;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class UserGroupControllerHttpTest {

    private UserModelQueryService userModelQueryService;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        userModelQueryService = mock(UserModelQueryService.class);
        mockMvc = MockMvcBuilders.standaloneSetup(new UserGroupController(userModelQueryService)).build();
    }

    @Test
    void exposesPublicGroupsWithoutAuthenticationContext() throws Exception {
        when(userModelQueryService.listPublicUserGroups()).thenReturn(Map.of(
                "default", Map.of("ratio", BigDecimal.ONE, "desc", "默认分组")
        ));

        mockMvc.perform(get("/api/user/groups"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.default.ratio").value(1))
                .andExpect(jsonPath("$.data.default.desc").value("默认分组"));

        verify(userModelQueryService).listPublicUserGroups();
    }
}
