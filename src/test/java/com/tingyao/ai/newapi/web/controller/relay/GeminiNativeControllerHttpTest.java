package com.tingyao.ai.newapi.web.controller.relay;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.common.context.TokenContext;
import com.tingyao.ai.newapi.common.context.TokenContextHolder;
import com.tingyao.ai.newapi.domain.option.OptionService;
import com.tingyao.ai.newapi.domain.relay.common.RelayHttpResponse;
import com.tingyao.ai.newapi.domain.relay.common.RelayStreamHttpResponse;
import com.tingyao.ai.newapi.domain.relay.helper.RelayChatRequestValidator;
import com.tingyao.ai.newapi.domain.relay.protocol.gemini.GeminiNativeOrchestrator;
import com.tingyao.ai.newapi.domain.relay.protocol.gemini.GeminiNativeRequestParser;
import java.nio.charset.StandardCharsets;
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
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class GeminiNativeControllerHttpTest {

    @AfterEach
    void clearTokenContext() {
        TokenContextHolder.clear();
    }

    @Test
    void relaysV1ModelsGenerateContentAlias() throws Exception {
        GeminiNativeOrchestrator orchestrator = mock(GeminiNativeOrchestrator.class);
        when(orchestrator.relayGenerateContent(any(), any())).thenReturn(
                new RelayHttpResponse(HttpStatus.OK, new HttpHeaders(), "{\"candidates\":[]}", "upstream-1")
        );
        MockMvc mockMvc = mockMvc(orchestrator);

        MvcResult result = mockMvc.perform(post("/v1/models/gemini-2.0-flash:generateContent")
                        .contentType("application/json")
                        .content("{\"contents\":[{\"parts\":[{\"text\":\"hello\"}]}]}"))
                .andExpect(request().asyncStarted())
                .andReturn();

        mockMvc.perform(asyncDispatch(result))
                .andExpect(status().isOk())
                .andExpect(content().json("{\"candidates\":[]}"));
        verify(orchestrator).relayGenerateContent(any(), any());
    }

    @Test
    void relaysV1ModelsStreamGenerateContentAlias() throws Exception {
        GeminiNativeOrchestrator orchestrator = mock(GeminiNativeOrchestrator.class);
        when(orchestrator.relayStreamGenerateContent(any(), any())).thenReturn(
                new RelayStreamHttpResponse(HttpStatus.OK, new HttpHeaders(),
                        outputStream -> outputStream.write("data: done\\n\\n".getBytes(StandardCharsets.UTF_8)))
        );
        MockMvc mockMvc = mockMvc(orchestrator);

        MvcResult result = mockMvc.perform(post("/v1/models/gemini-2.0-flash:streamGenerateContent")
                        .contentType("application/json")
                        .content("{\"contents\":[{\"parts\":[{\"text\":\"hello\"}]}]}"))
                .andExpect(request().asyncStarted())
                .andReturn();

        mockMvc.perform(asyncDispatch(result))
                .andExpect(status().isOk())
                .andExpect(content().string("data: done\\n\\n"));
        verify(orchestrator).relayStreamGenerateContent(any(), any());
    }

    private MockMvc mockMvc(GeminiNativeOrchestrator orchestrator) throws Exception {
        OptionService optionService = mock(OptionService.class);
        when(optionService.getValue(any())).thenReturn(Optional.empty());
        GeminiNativeController controller = new GeminiNativeController(
                com.tingyao.ai.newapi.support.web.BodyStorageTestSupport.createService(),
                new RelayChatRequestValidator(new ObjectMapper(), optionService),
                new GeminiNativeRequestParser(new ObjectMapper()),
                orchestrator
        );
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
