package com.tingyao.ai.newapi.web.controller.user.self;

import com.tingyao.ai.newapi.bootstrap.config.JacksonConfig;
import com.tingyao.ai.newapi.common.context.AuthContext;
import com.tingyao.ai.newapi.common.context.AuthContextHolder;
import com.tingyao.ai.newapi.domain.user.self.UserSelfUpdateService;
import com.tingyao.ai.newapi.domain.user.self.model.UserSelfUpdateCommand;
import com.tingyao.ai.newapi.domain.user.self.model.UserSelfUpdateMode;
import com.tingyao.ai.newapi.support.i18n.I18nService;
import com.tingyao.ai.newapi.support.i18n.constant.I18nMessageKeys;
import com.tingyao.ai.newapi.web.advice.GlobalExceptionHandler;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class UserSelfUpdateControllerHttpTest {

    private UserSelfUpdateService userSelfUpdateService;
    private I18nService i18nService;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        userSelfUpdateService = mock(UserSelfUpdateService.class);
        i18nService = mock(I18nService.class);
        JacksonConfig jacksonConfig = new JacksonConfig();
        UserSelfUpdateController controller = new UserSelfUpdateController(
                userSelfUpdateService, i18nService, jacksonConfig.objectMapper());
        mockMvc = MockMvcBuilders.standaloneSetup(controller)
                .setControllerAdvice(new GlobalExceptionHandler(i18nService))
                .build();
        AuthContextHolder.set(new AuthContext(7, "alice", "Alice", 1, 1, "default", false));
    }

    @AfterEach
    void tearDown() {
        AuthContextHolder.clear();
    }

    @Test
    void updatesProfileThroughGoCompatibleRouteAndIgnoresSensitiveFields() throws Exception {
        when(userSelfUpdateService.update(eq(7), any(UserSelfUpdateCommand.class)))
                .thenReturn(UserSelfUpdateMode.PROFILE);

        mockMvc.perform(put("/api/user/self")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "display_name": "Alice New",
                                  "role": 100,
                                  "quota": 999999,
                                  "group": "vip",
                                  "email": "attacker@example.com"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.message").value(""));

        ArgumentCaptor<UserSelfUpdateCommand> commandCaptor = ArgumentCaptor.forClass(UserSelfUpdateCommand.class);
        verify(userSelfUpdateService).update(eq(7), commandCaptor.capture());
        assertThat(commandCaptor.getValue().getDisplayName()).isEqualTo("Alice New");
        assertThat(commandCaptor.getValue().getUsername()).isNull();
        assertThat(commandCaptor.getValue().getPassword()).isNull();
    }

    @Test
    void returnsLocalizedSuccessForLanguageUpdate() throws Exception {
        when(userSelfUpdateService.update(eq(7), any(UserSelfUpdateCommand.class)))
                .thenReturn(UserSelfUpdateMode.LANGUAGE);
        when(i18nService.translate(I18nMessageKeys.COMMON_UPDATE_SUCCESS)).thenReturn("更新成功");

        mockMvc.perform(put("/api/user/self")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"language\":\"zh-CN\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.message").value("更新成功"));

        ArgumentCaptor<UserSelfUpdateCommand> commandCaptor = ArgumentCaptor.forClass(UserSelfUpdateCommand.class);
        verify(userSelfUpdateService).update(eq(7), commandCaptor.capture());
        assertThat(commandCaptor.getValue().isLanguagePresent()).isTrue();
        assertThat(commandCaptor.getValue().getLanguage()).isEqualTo("zh-CN");
    }

    @Test
    void preservesBothPresenceFlagsForServicePriorityDecision() throws Exception {
        when(userSelfUpdateService.update(eq(7), any(UserSelfUpdateCommand.class)))
                .thenReturn(UserSelfUpdateMode.SIDEBAR);
        when(i18nService.translate(I18nMessageKeys.COMMON_UPDATE_SUCCESS)).thenReturn("Updated");

        mockMvc.perform(put("/api/user/self")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sidebar_modules\":\"{}\",\"language\":\"en\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));

        ArgumentCaptor<UserSelfUpdateCommand> commandCaptor = ArgumentCaptor.forClass(UserSelfUpdateCommand.class);
        verify(userSelfUpdateService).update(eq(7), commandCaptor.capture());
        assertThat(commandCaptor.getValue().isSidebarModulesPresent()).isTrue();
        assertThat(commandCaptor.getValue().isLanguagePresent()).isTrue();
    }

    @Test
    void rejectsInvalidProfileFieldTypeWithLocalizedError() throws Exception {
        when(i18nService.translate(eq(I18nMessageKeys.COMMON_INVALID_PARAMS), any()))
                .thenReturn("参数无效");

        mockMvc.perform(put("/api/user/self")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":123}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("参数无效"));

        verify(userSelfUpdateService, never()).update(eq(7), any(UserSelfUpdateCommand.class));
    }

    @Test
    void settingBranchIgnoresInvalidUnrelatedProfileFieldType() throws Exception {
        when(userSelfUpdateService.update(eq(7), any(UserSelfUpdateCommand.class)))
                .thenReturn(UserSelfUpdateMode.LANGUAGE);
        when(i18nService.translate(I18nMessageKeys.COMMON_UPDATE_SUCCESS)).thenReturn("Updated");

        mockMvc.perform(put("/api/user/self")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"language\":\"en\",\"username\":123}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));

        verify(userSelfUpdateService).update(eq(7), any(UserSelfUpdateCommand.class));
    }
}
