package com.tingyao.ai.newapi.web.controller.relay;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.common.context.TokenContext;
import com.tingyao.ai.newapi.common.context.TokenContextHolder;
import com.tingyao.ai.newapi.domain.relay.common.RelayHttpResponse;
import com.tingyao.ai.newapi.domain.relay.common.RelayStreamHttpResponse;
import com.tingyao.ai.newapi.domain.relay.helper.RelayChatRequestValidator;
import com.tingyao.ai.newapi.domain.relay.protocol.anthropic.AnthropicMessageRequestValidator;
import com.tingyao.ai.newapi.domain.relay.protocol.anthropic.AnthropicMessagesRelayAdapter;
import com.tingyao.ai.newapi.domain.relay.protocol.anthropic.AnthropicMessagesStreamAdapter;
import com.tingyao.ai.newapi.domain.relay.protocol.anthropic.AnthropicMessagesStreamLineProcessorFactory;
import com.tingyao.ai.newapi.domain.relay.service.RelayOrchestrator;
import com.tingyao.ai.newapi.domain.relay.stream.RelayStreamLineProcessor;
import com.tingyao.ai.newapi.domain.option.OptionService;
import com.tingyao.ai.newapi.support.auth.ClaudeErrorResponseWriter;
import com.tingyao.ai.newapi.support.auth.OpenAiErrorResponseWriter;
import com.tingyao.ai.newapi.web.advice.OpenAiCompatibleExceptionHandler;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockFilterConfig;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.filter.OncePerRequestFilter;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class AnthropicMessagesControllerHttpTest {

    @AfterEach
    void clearTokenContext() {
        TokenContextHolder.clear();
    }

    @Test
    void relaysNonStreamMessagesWithAnthropicResponseBody() throws Exception {
        RelayOrchestrator relayOrchestrator = mock(RelayOrchestrator.class);
        when(relayOrchestrator.relayChatCompletion(any(), any(), any(AnthropicMessagesRelayAdapter.class)))
                .thenReturn(new RelayHttpResponse(HttpStatus.OK, new HttpHeaders(),
                        "{\"type\":\"message\",\"id\":\"msg_123\"}", "upstream-1"));

        MockMvc mockMvc = mockMvc(relayOrchestrator);
        MvcResult result = mockMvc.perform(post("/v1/messages")
                        .contentType("application/json")
                        .header("anthropic-version", "2023-06-01")
                        .content("{\"model\":\"claude-sonnet-4\",\"max_tokens\":64,"
                                + "\"messages\":[{\"role\":\"user\",\"content\":\"hello\"}]}"))
                .andExpect(request().asyncStarted())
                .andReturn();
        mockMvc.perform(asyncDispatch(result))
                .andExpect(status().isOk())
                .andExpect(content().json("{\"type\":\"message\",\"id\":\"msg_123\"}"));
    }

    @Test
    void relaysStreamMessagesWithClaudeSseEvents() throws Exception {
        RelayOrchestrator relayOrchestrator = mock(RelayOrchestrator.class);
        HttpHeaders responseHeaders = new HttpHeaders();
        responseHeaders.set("Content-Type", "text/event-stream");
        when(relayOrchestrator.relayStreamChatCompletion(any(), any(), any(AnthropicMessagesStreamAdapter.class), any()))
                .thenReturn(new RelayStreamHttpResponse(HttpStatus.OK, responseHeaders,
                        outputStream -> outputStream.write("event: message_stop\ndata: {\"type\":\"message_stop\"}\n\n"
                                .getBytes(java.nio.charset.StandardCharsets.UTF_8))));

        MockMvc mockMvc = mockMvc(relayOrchestrator);
        MvcResult result = mockMvc.perform(post("/v1/messages")
                        .contentType("application/json")
                        .content("{\"model\":\"claude-sonnet-4\",\"max_tokens\":64,\"stream\":true,"
                                + "\"messages\":[{\"role\":\"user\",\"content\":\"hello\"}]}"))
                .andExpect(request().asyncStarted())
                .andReturn();
        mockMvc.perform(asyncDispatch(result))
                .andExpect(status().isOk())
                .andExpect(content().string("event: message_stop\ndata: {\"type\":\"message_stop\"}\n\n"));
    }

    private MockMvc mockMvc(RelayOrchestrator relayOrchestrator) throws Exception {
        ObjectMapper objectMapper = new ObjectMapper();
        OptionService optionService = mock(OptionService.class);
        when(optionService.getValue(any())).thenReturn(Optional.empty());
        AnthropicMessagesStreamLineProcessorFactory streamLineProcessorFactory = mock(
                AnthropicMessagesStreamLineProcessorFactory.class);
        when(streamLineProcessorFactory.create()).thenReturn(mock(RelayStreamLineProcessor.class));
        AnthropicMessagesController controller = new AnthropicMessagesController(
                com.tingyao.ai.newapi.support.web.BodyStorageTestSupport.createService(),
                new RelayChatRequestValidator(objectMapper, optionService),
                new AnthropicMessageRequestValidator(objectMapper),
                relayOrchestrator,
                mock(AnthropicMessagesRelayAdapter.class),
                mock(AnthropicMessagesStreamAdapter.class),
                streamLineProcessorFactory
        );
        OncePerRequestFilter tokenContextFilter = new OncePerRequestFilter() {
            @Override
            protected void doFilterInternal(jakarta.servlet.http.HttpServletRequest request,
                                            jakarta.servlet.http.HttpServletResponse response,
                                            jakarta.servlet.FilterChain filterChain)
                    throws java.io.IOException, jakarta.servlet.ServletException {
                TokenContextHolder.set(new TokenContext(1, 7, "anthropic-token", 9000, 0,
                        false, false, null, "default", false, null, -1L, false));
                try {
                    filterChain.doFilter(request, response);
                } finally {
                    TokenContextHolder.clear();
                }
            }
        };
        tokenContextFilter.init(new MockFilterConfig());
        OpenAiCompatibleExceptionHandler exceptionHandler = new OpenAiCompatibleExceptionHandler(
                new OpenAiErrorResponseWriter(objectMapper), new ClaudeErrorResponseWriter(objectMapper));
        return MockMvcBuilders.standaloneSetup(controller)
                .setControllerAdvice(exceptionHandler)
                .addFilters(tokenContextFilter)
                .build();
    }
}
