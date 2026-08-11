package com.tingyao.ai.newapi.web.controller.relay;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.common.context.AuthContext;
import com.tingyao.ai.newapi.common.context.AuthContextHolder;
import com.tingyao.ai.newapi.common.context.TokenContext;
import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.domain.option.OptionService;
import com.tingyao.ai.newapi.domain.relay.common.RelayHttpResponse;
import com.tingyao.ai.newapi.domain.relay.common.ValidatedRelayChatRequest;
import com.tingyao.ai.newapi.domain.relay.helper.RelayChatRequestValidator;
import com.tingyao.ai.newapi.domain.relay.playground.PlaygroundRelayContextService;
import com.tingyao.ai.newapi.domain.relay.service.RelayOrchestrator;
import com.tingyao.ai.newapi.support.auth.OpenAiErrorResponseWriter;
import com.tingyao.ai.newapi.support.auth.ClaudeErrorResponseWriter;
import com.tingyao.ai.newapi.web.advice.OpenAiCompatibleExceptionHandler;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockFilterConfig;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class PlaygroundRelayControllerHttpTest {

    @AfterEach
    void clearAuthContext() {
        AuthContextHolder.clear();
    }

    @Test
    void relaysPlaygroundRequestWithTransientTokenAndRequestedGroup() throws Exception {
        RelayOrchestrator relayOrchestrator = mock(RelayOrchestrator.class);
        PlaygroundRelayContextService playgroundRelayContextService = mock(PlaygroundRelayContextService.class);
        TokenContext temporaryTokenContext = new TokenContext(null, 7, "playground-vip", 9000, 0,
                false, false, null, "default", "vip", false, null, -1L, false);
        when(playgroundRelayContextService.create(any(), eq("vip"))).thenReturn(temporaryTokenContext);
        when(relayOrchestrator.relayChatCompletion(any(), any())).thenReturn(new RelayHttpResponse(
                HttpStatus.OK,
                new HttpHeaders(),
                "{\"id\":\"chatcmpl-playground\"}",
                "upstream-1"
        ));

        MockMvc mockMvc = mockMvc(relayOrchestrator, playgroundRelayContextService, false);
        MvcResult result = mockMvc
                .perform(post("/pg/chat/completions")
                        .contentType("application/json")
                        .content("{\"model\":\"gpt-4o\",\"group\":\"vip\","
                                + "\"messages\":[{\"role\":\"user\",\"content\":\"hello\"}]}"))
                .andExpect(request().asyncStarted())
                .andReturn();
        mockMvc.perform(asyncDispatch(result))
                .andExpect(status().isOk())
                .andExpect(content().json("{\"id\":\"chatcmpl-playground\"}"));

        ArgumentCaptor<ValidatedRelayChatRequest> requestCaptor = ArgumentCaptor.forClass(ValidatedRelayChatRequest.class);
        ArgumentCaptor<TokenContext> tokenCaptor = ArgumentCaptor.forClass(TokenContext.class);
        verify(relayOrchestrator).relayChatCompletion(tokenCaptor.capture(), requestCaptor.capture());
        assertThat(tokenCaptor.getValue()).isSameAs(temporaryTokenContext);
        assertThat(requestCaptor.getValue().getRequest().getGroup()).isEqualTo("vip");
        assertThat(requestCaptor.getValue().getRequestPath()).isEqualTo("/pg/chat/completions");
    }

    @Test
    void rejectsAccessTokenWithOpenAiErrorEnvelope() throws Exception {
        MockMvc mockMvc = mockMvc(mock(RelayOrchestrator.class), mock(PlaygroundRelayContextService.class), true);

        mockMvc.perform(post("/pg/chat/completions")
                        .contentType("application/json")
                        .content("{\"model\":\"gpt-4o\",\"messages\":[{\"role\":\"user\",\"content\":\"hello\"}]}"))
                .andExpect(status().isForbidden())
                .andExpect(content().json("{\"error\":{\"message\":\"暂不支持使用 access token\","
                        + "\"type\":\"new_api_error\",\"code\":\"access_denied\"}}"));
    }

    @Test
    void delegatesPlaygroundBusinessExceptionToOpenAiExceptionHandler() throws Exception {
        PlaygroundRelayContextService playgroundRelayContextService = mock(PlaygroundRelayContextService.class);
        when(playgroundRelayContextService.create(any(), any()))
                .thenThrow(new BusinessException(ErrorCode.INVALID_ARGUMENT, "Tiered expression is invalid"));

        mockMvc(mock(RelayOrchestrator.class), playgroundRelayContextService, false)
                .perform(post("/pg/chat/completions")
                        .contentType("application/json")
                        .content("{\"model\":\"gpt-4o\",\"messages\":[{\"role\":\"user\",\"content\":\"hello\"}]}"))
                .andExpect(status().isBadRequest())
                .andExpect(content().json("{\"error\":{\"message\":\"Tiered expression is invalid\","
                        + "\"type\":\"new_api_error\"}}"));
    }

    private MockMvc mockMvc(RelayOrchestrator relayOrchestrator,
                            PlaygroundRelayContextService playgroundRelayContextService,
                            boolean useAccessToken) throws Exception {
        OptionService optionService = mock(OptionService.class);
        when(optionService.getValue(any())).thenReturn(Optional.empty());
        PlaygroundRelayController controller = new PlaygroundRelayController(
                com.tingyao.ai.newapi.support.web.BodyStorageTestSupport.createService(),
                new RelayChatRequestValidator(new ObjectMapper(), optionService),
                playgroundRelayContextService,
                relayOrchestrator
        );
        OncePerRequestFilter authContextFilter = new OncePerRequestFilter() {
            @Override
            protected void doFilterInternal(jakarta.servlet.http.HttpServletRequest request,
                                            jakarta.servlet.http.HttpServletResponse response,
                                            jakarta.servlet.FilterChain filterChain)
                    throws java.io.IOException, jakarta.servlet.ServletException {
                AuthContextHolder.set(new AuthContext(7, "playground-user", "Playground User", 1, 1,
                        "default", useAccessToken));
                try {
                    filterChain.doFilter(request, response);
                } finally {
                    AuthContextHolder.clear();
                }
            }
        };
        authContextFilter.init(new MockFilterConfig());
        OpenAiCompatibleExceptionHandler exceptionHandler = new OpenAiCompatibleExceptionHandler(
                new OpenAiErrorResponseWriter(new ObjectMapper()),
                new ClaudeErrorResponseWriter(new ObjectMapper()));
        return MockMvcBuilders.standaloneSetup(controller)
                .setControllerAdvice(exceptionHandler)
                .addFilters(authContextFilter)
                .build();
    }
}
