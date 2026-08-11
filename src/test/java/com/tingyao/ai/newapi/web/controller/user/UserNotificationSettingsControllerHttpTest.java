package com.tingyao.ai.newapi.web.controller.user;

import com.tingyao.ai.newapi.bootstrap.config.JacksonConfig;
import com.tingyao.ai.newapi.common.context.AuthContext;
import com.tingyao.ai.newapi.common.context.AuthContextHolder;
import com.tingyao.ai.newapi.domain.notification.UserNotificationSettingsService;
import com.tingyao.ai.newapi.domain.notification.model.UserNotificationSettingsUpdateCommand;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.MediaType;
import org.springframework.http.converter.json.MappingJackson2HttpMessageConverter;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class UserNotificationSettingsControllerHttpTest {

    private UserNotificationSettingsService userNotificationSettingsService;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        userNotificationSettingsService = mock(UserNotificationSettingsService.class);
        mockMvc = MockMvcBuilders.standaloneSetup(
                        new UserNotificationSettingsController(userNotificationSettingsService))
                .setMessageConverters(new MappingJackson2HttpMessageConverter(new JacksonConfig().objectMapper()))
                .build();
        AuthContextHolder.set(new AuthContext(7, "user", "User", 1, 1, "default", false));
    }

    @AfterEach
    void tearDown() {
        AuthContextHolder.clear();
    }

    @Test
    void updatesSettingsThroughGoCompatibleRoute() throws Exception {
        mockMvc.perform(put("/api/user/setting")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "notify_type": "email",
                                  "quota_warning_threshold": 100,
                                  "notification_email": "notify@example.com"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));

        ArgumentCaptor<UserNotificationSettingsUpdateCommand> commandCaptor = ArgumentCaptor.forClass(
                UserNotificationSettingsUpdateCommand.class);
        verify(userNotificationSettingsService).update(eq(7), commandCaptor.capture());
        assertThat(commandCaptor.getValue().getNotifyType()).isEqualTo("email");
        assertThat(commandCaptor.getValue().getQuotaWarningThreshold()).isEqualByComparingTo("100");
        assertThat(commandCaptor.getValue().getNotificationEmail()).isEqualTo("notify@example.com");
    }

    @Test
    void doesNotExposeIncorrectSelfSettingRoute() throws Exception {
        mockMvc.perform(put("/api/user/self/setting")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isNotFound());

        verifyNoInteractions(userNotificationSettingsService);
    }
}
