package com.tingyao.ai.newapi.web.controller.setup;

import com.tingyao.ai.newapi.domain.setup.SetupInitializationService;
import com.tingyao.ai.newapi.domain.setup.model.SetupInitializationCommand;
import com.tingyao.ai.newapi.domain.setup.model.SetupInitializationResult;
import com.tingyao.ai.newapi.bootstrap.config.JacksonConfig;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.MediaType;
import org.springframework.http.converter.json.MappingJackson2HttpMessageConverter;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class SetupControllerHttpTest {

    @Test
    void postsFrontendSetupPayloadToInitializationService() throws Exception {
        SetupInitializationService setupInitializationService = mock(SetupInitializationService.class);
        when(setupInitializationService.initialize(any())).thenReturn(SetupInitializationResult.success());
        MockMvc mockMvc = MockMvcBuilders.standaloneSetup(
                new SetupController(setupInitializationService))
                .setMessageConverters(new MappingJackson2HttpMessageConverter(new JacksonConfig().objectMapper()))
                .build();

        mockMvc.perform(post("/api/setup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"root\",\"password\":\"password1\","
                                + "\"confirmPassword\":\"password1\",\"SelfUseModeEnabled\":true,"
                                + "\"DemoSiteEnabled\":false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.message").value("系统初始化成功"));

        ArgumentCaptor<SetupInitializationCommand> commandCaptor =
                ArgumentCaptor.forClass(SetupInitializationCommand.class);
        verify(setupInitializationService).initialize(commandCaptor.capture());
        SetupInitializationCommand command = commandCaptor.getValue();
        assertThat(command.isSelfUseModeEnabled()).isTrue();
        assertThat(command.isDemoSiteEnabled()).isFalse();
    }

    @Test
    void returnsGoStyleFailurePayloadWhenSetupIsAlreadyComplete() throws Exception {
        SetupInitializationService setupInitializationService = mock(SetupInitializationService.class);
        when(setupInitializationService.initialize(any())).thenReturn(
                SetupInitializationResult.failure("系统已经初始化完成"));
        MockMvc mockMvc = MockMvcBuilders.standaloneSetup(
                new SetupController(setupInitializationService))
                .setMessageConverters(new MappingJackson2HttpMessageConverter(new JacksonConfig().objectMapper()))
                .build();

        mockMvc.perform(post("/api/setup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("系统已经初始化完成"));
    }
}
