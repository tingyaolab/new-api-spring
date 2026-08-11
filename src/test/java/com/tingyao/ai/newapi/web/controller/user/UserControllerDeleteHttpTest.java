package com.tingyao.ai.newapi.web.controller.user;

import com.tingyao.ai.newapi.common.context.AuthContext;
import com.tingyao.ai.newapi.common.context.AuthContextHolder;
import com.tingyao.ai.newapi.domain.security.passkey.PasskeyService;
import com.tingyao.ai.newapi.domain.user.UserCommandService;
import com.tingyao.ai.newapi.domain.user.UserQueryService;
import com.tingyao.ai.newapi.domain.user.admin.AdminUserDeletionService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class UserControllerDeleteHttpTest {

    private AdminUserDeletionService adminUserDeletionService;
    private AuthContext actor;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        adminUserDeletionService = mock(AdminUserDeletionService.class);
        actor = new AuthContext(7, "admin", "Admin", 10, 1, "default", false);
        AuthContextHolder.set(actor);
        UserController controller = new UserController(
                mock(UserQueryService.class),
                mock(UserCommandService.class),
                mock(PasskeyService.class),
                adminUserDeletionService
        );
        mockMvc = MockMvcBuilders.standaloneSetup(controller).build();
    }

    @AfterEach
    void tearDown() {
        AuthContextHolder.clear();
    }

    @Test
    void delegatesAdministratorHardDelete() throws Exception {
        mockMvc.perform(delete("/api/user/8/"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));

        verify(adminUserDeletionService).delete(8, actor);
    }
}
