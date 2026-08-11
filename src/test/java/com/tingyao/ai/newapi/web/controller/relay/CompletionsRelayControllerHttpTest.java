package com.tingyao.ai.newapi.web.controller.relay;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.common.context.TokenContext;
import com.tingyao.ai.newapi.common.context.TokenContextHolder;
import com.tingyao.ai.newapi.domain.option.OptionService;
import com.tingyao.ai.newapi.domain.relay.common.RelayHttpResponse;
import com.tingyao.ai.newapi.domain.relay.common.RelayStreamHttpResponse;
import com.tingyao.ai.newapi.domain.relay.common.ValidatedRelayChatRequest;
import com.tingyao.ai.newapi.domain.relay.completions.CompletionsRelayRequestValidator;
import com.tingyao.ai.newapi.domain.relay.service.RelayOrchestrator;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockFilterConfig;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.filter.OncePerRequestFilter;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class CompletionsRelayControllerHttpTest {

    @AfterEach
    void clearTokenContext() {
        TokenContextHolder.clear();
    }

    @Test
    void shouldRelayPromptWithoutCreatingChatMessages() throws Exception {
        RelayOrchestrator relayOrchestrator = mock(RelayOrchestrator.class);
        when(relayOrchestrator.relayChatCompletion(any(), any())).thenReturn(new RelayHttpResponse(
                HttpStatus.OK, new HttpHeaders(),
                "{\"id\":\"cmpl-1\",\"choices\":[{\"text\":\" world\"}]}", "upstream-1"));
        MockMvc mockMvc = mockMvc(relayOrchestrator);

        MvcResult result = mockMvc.perform(post("/v1/completions")
                        .contentType("application/json")
                        .header("X-Test-Header", "completion")
                        .content("{\"model\":\"gpt-3.5-turbo-instruct\",\"prompt\":\"hello\"}"))
                .andExpect(request().asyncStarted())
                .andReturn();

        mockMvc.perform(asyncDispatch(result))
                .andExpect(status().isOk())
                .andExpect(content().json("{\"id\":\"cmpl-1\",\"choices\":[{\"text\":\" world\"}]}"));
        ArgumentCaptor<ValidatedRelayChatRequest> requestCaptor =
                ArgumentCaptor.forClass(ValidatedRelayChatRequest.class);
        verify(relayOrchestrator).relayChatCompletion(any(), requestCaptor.capture());
        assertThat(requestCaptor.getValue().getRequestPath()).isEqualTo("/v1/completions");
        assertThat(requestCaptor.getValue().getRequest().getMessages()).isNull();
        assertThat(requestCaptor.getValue().getRequest().getPrompt().asText()).isEqualTo("hello");
        assertThat(requestCaptor.getValue().getRequestHeaders()).containsEntry("X-Test-Header", "completion");
    }

    @Test
    void shouldDelegateStreamingCompletionsWithoutChangingSsePayload() throws Exception {
        RelayOrchestrator relayOrchestrator = mock(RelayOrchestrator.class);
        when(relayOrchestrator.relayStreamChatCompletion(any(), any())).thenReturn(new RelayStreamHttpResponse(
                HttpStatus.OK,
                new HttpHeaders(),
                outputStream -> outputStream.write(
                        "data: {\"choices\":[{\"text\":\"hello\"}]}\n\ndata: [DONE]\n\n".getBytes())
        ));
        MockMvc mockMvc = mockMvc(relayOrchestrator);

        MvcResult result = mockMvc.perform(post("/v1/completions")
                        .contentType("application/json")
                        .content("{\"model\":\"legacy\",\"prompt\":\"say hello\",\"stream\":true}"))
                .andExpect(request().asyncStarted())
                .andReturn();

        mockMvc.perform(asyncDispatch(result))
                .andExpect(status().isOk())
                .andExpect(content().string(
                        "data: {\"choices\":[{\"text\":\"hello\"}]}\n\ndata: [DONE]\n\n"));
        verify(relayOrchestrator).relayStreamChatCompletion(any(), any());
    }

    private MockMvc mockMvc(RelayOrchestrator relayOrchestrator) throws Exception {
        OptionService optionService = mock(OptionService.class);
        when(optionService.getValue(any())).thenReturn(Optional.empty());
        CompletionsRelayController controller = new CompletionsRelayController(
                com.tingyao.ai.newapi.support.web.BodyStorageTestSupport.createService(),
                new CompletionsRelayRequestValidator(new ObjectMapper(), optionService),
                relayOrchestrator);
        OncePerRequestFilter tokenContextFilter = new OncePerRequestFilter() {
            @Override
            protected void doFilterInternal(jakarta.servlet.http.HttpServletRequest request,
                                            jakarta.servlet.http.HttpServletResponse response,
                                            jakarta.servlet.FilterChain filterChain)
                    throws java.io.IOException, jakarta.servlet.ServletException {
                TokenContextHolder.set(new TokenContext(1, 1, "token", 100, 0, false,
                        false, null, "default", false, null, -1L, false));
                try {
                    filterChain.doFilter(request, response);
                } finally {
                    TokenContextHolder.clear();
                }
            }
        };
        tokenContextFilter.init(new MockFilterConfig());
        return MockMvcBuilders.standaloneSetup(controller).addFilters(tokenContextFilter).build();
    }
}
