package com.tingyao.ai.newapi.web.controller.relay;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.common.context.TokenContext;
import com.tingyao.ai.newapi.common.context.TokenContextHolder;
import com.tingyao.ai.newapi.domain.option.OptionService;
import com.tingyao.ai.newapi.domain.relay.audio.AudioRelayOrchestrator;
import com.tingyao.ai.newapi.domain.relay.audio.AudioRelayRequestValidator;
import com.tingyao.ai.newapi.domain.relay.common.RelayHttpResponse;
import com.tingyao.ai.newapi.domain.relay.embedding.EmbeddingRelayOrchestrator;
import com.tingyao.ai.newapi.domain.relay.embedding.EmbeddingRelayRequestValidator;
import com.tingyao.ai.newapi.domain.relay.helper.RelayChatRequestValidator;
import com.tingyao.ai.newapi.domain.relay.image.ImageRelayOrchestrator;
import com.tingyao.ai.newapi.domain.relay.image.ImageRelayRequestValidator;
import com.tingyao.ai.newapi.domain.relay.service.RelayOrchestrator;
import com.tingyao.ai.newapi.domain.relay.responses.ResponsesRelayOrchestrator;
import com.tingyao.ai.newapi.domain.relay.responses.ResponsesRelayRequestValidator;
import com.tingyao.ai.newapi.domain.relay.responses.ResponsesCompactionRelayOrchestrator;
import com.tingyao.ai.newapi.domain.relay.responses.ResponsesCompactionRequestValidator;
import com.tingyao.ai.newapi.domain.relay.rerank.RerankRelayOrchestrator;
import com.tingyao.ai.newapi.domain.relay.rerank.RerankRelayRequestValidator;
import com.tingyao.ai.newapi.domain.relay.moderation.ModerationRelayOrchestrator;
import com.tingyao.ai.newapi.domain.relay.moderation.ModerationRelayRequestValidator;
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

class RelayControllerEmbeddingHttpTest {

    @AfterEach
    void clearTokenContext() {
        TokenContextHolder.clear();
    }

    @Test
    void relaysEmbeddingsRequestWithOriginalProtocolBody() throws Exception {
        EmbeddingRelayOrchestrator embeddingRelayOrchestrator = mock(EmbeddingRelayOrchestrator.class);
        when(embeddingRelayOrchestrator.relayEmbedding(any(), any())).thenReturn(
                new RelayHttpResponse(HttpStatus.OK, new HttpHeaders(), "{\"object\":\"list\"}", "upstream-1")
        );

        MockMvc mockMvc = mockMvc(embeddingRelayOrchestrator, mock(ResponsesRelayOrchestrator.class),
                mock(ResponsesCompactionRelayOrchestrator.class), mock(RerankRelayOrchestrator.class),
                mock(ModerationRelayOrchestrator.class));
        MvcResult result = mockMvc.perform(post("/v1/embeddings")
                        .contentType("application/json")
                        .content("{\"model\":\"text-embedding-3-small\",\"input\":\"hello\"}"))
                .andExpect(request().asyncStarted())
                .andReturn();

        mockMvc.perform(asyncDispatch(result))
                .andExpect(status().isOk())
                .andExpect(content().json("{\"object\":\"list\"}"));
        verify(embeddingRelayOrchestrator).relayEmbedding(any(), any());
    }

    @Test
    void relaysResponsesRequestThroughDedicatedOrchestrator() throws Exception {
        ResponsesRelayOrchestrator responsesRelayOrchestrator = mock(ResponsesRelayOrchestrator.class);
        when(responsesRelayOrchestrator.relay(any(), any())).thenReturn(
                new RelayHttpResponse(HttpStatus.OK, new HttpHeaders(), "{\"object\":\"response\"}", "upstream-2")
        );

        MockMvc mockMvc = mockMvc(mock(EmbeddingRelayOrchestrator.class), responsesRelayOrchestrator,
                mock(ResponsesCompactionRelayOrchestrator.class), mock(RerankRelayOrchestrator.class),
                mock(ModerationRelayOrchestrator.class));
        MvcResult result = mockMvc.perform(post("/v1/responses")
                        .contentType("application/json")
                        .content("{\"model\":\"gpt-4o\",\"input\":\"hello\"}"))
                .andExpect(request().asyncStarted())
                .andReturn();

        mockMvc.perform(asyncDispatch(result))
                .andExpect(status().isOk())
                .andExpect(content().json("{\"object\":\"response\"}"));
        verify(responsesRelayOrchestrator).relay(any(), any());
    }

    @Test
    void relaysResponsesCompactRequestWithoutInput() throws Exception {
        ResponsesCompactionRelayOrchestrator compactionRelayOrchestrator = mock(ResponsesCompactionRelayOrchestrator.class);
        when(compactionRelayOrchestrator.relay(any(), any())).thenReturn(
                new RelayHttpResponse(HttpStatus.OK, new HttpHeaders(), "{\"object\":\"response.compaction\"}", "upstream-3")
        );

        MockMvc mockMvc = mockMvc(mock(EmbeddingRelayOrchestrator.class), mock(ResponsesRelayOrchestrator.class),
                compactionRelayOrchestrator, mock(RerankRelayOrchestrator.class), mock(ModerationRelayOrchestrator.class));
        MvcResult result = mockMvc.perform(post("/v1/responses/compact")
                        .contentType("application/json")
                        .content("{\"model\":\"gpt-5-openai-compact\"}"))
                .andExpect(request().asyncStarted())
                .andReturn();

        mockMvc.perform(asyncDispatch(result))
                .andExpect(status().isOk())
                .andExpect(content().json("{\"object\":\"response.compaction\"}"));
        verify(compactionRelayOrchestrator).relay(any(), any());
    }

    @Test
    void relaysRerankRequestThroughDedicatedOrchestrator() throws Exception {
        RerankRelayOrchestrator rerankRelayOrchestrator = mock(RerankRelayOrchestrator.class);
        when(rerankRelayOrchestrator.relay(any(), any())).thenReturn(
                new RelayHttpResponse(HttpStatus.OK, new HttpHeaders(), "{\"results\":[]}", "upstream-4")
        );

        MockMvc mockMvc = mockMvc(mock(EmbeddingRelayOrchestrator.class), mock(ResponsesRelayOrchestrator.class),
                mock(ResponsesCompactionRelayOrchestrator.class), rerankRelayOrchestrator,
                mock(ModerationRelayOrchestrator.class));
        MvcResult result = mockMvc.perform(post("/v1/rerank")
                        .contentType("application/json")
                        .content("{\"model\":\"rerank-v1\",\"query\":\"hello\",\"documents\":[\"first\"]}"))
                .andExpect(request().asyncStarted())
                .andReturn();

        mockMvc.perform(asyncDispatch(result))
                .andExpect(status().isOk())
                .andExpect(content().json("{\"results\":[]}"));
        verify(rerankRelayOrchestrator).relay(any(), any());
    }

    @Test
    void relaysModerationRequestWithDefaultModel() throws Exception {
        ModerationRelayOrchestrator moderationRelayOrchestrator = mock(ModerationRelayOrchestrator.class);
        when(moderationRelayOrchestrator.relay(any(), any())).thenReturn(
                new RelayHttpResponse(HttpStatus.OK, new HttpHeaders(), "{\"results\":[]}", "upstream-5")
        );

        MockMvc mockMvc = mockMvc(mock(EmbeddingRelayOrchestrator.class), mock(ResponsesRelayOrchestrator.class),
                mock(ResponsesCompactionRelayOrchestrator.class), mock(RerankRelayOrchestrator.class), moderationRelayOrchestrator);
        MvcResult result = mockMvc.perform(post("/v1/moderations")
                        .contentType("application/json")
                        .content("{\"input\":\"hello\"}"))
                .andExpect(request().asyncStarted())
                .andReturn();

        mockMvc.perform(asyncDispatch(result))
                .andExpect(status().isOk())
                .andExpect(content().json("{\"results\":[]}"));
        verify(moderationRelayOrchestrator).relay(any(), any());
    }

    private MockMvc mockMvc(EmbeddingRelayOrchestrator embeddingRelayOrchestrator,
                            ResponsesRelayOrchestrator responsesRelayOrchestrator,
                            ResponsesCompactionRelayOrchestrator compactionRelayOrchestrator,
                            RerankRelayOrchestrator rerankRelayOrchestrator,
                            ModerationRelayOrchestrator moderationRelayOrchestrator) throws Exception {
        ObjectMapper objectMapper = new ObjectMapper();
        OptionService optionService = mock(OptionService.class);
        when(optionService.getValue(any())).thenReturn(Optional.empty());
        RelayController controller = new RelayController(
                com.tingyao.ai.newapi.support.web.BodyStorageTestSupport.createService(),
                new RelayChatRequestValidator(objectMapper, optionService),
                mock(AudioRelayRequestValidator.class),
                mock(AudioRelayOrchestrator.class),
                mock(ImageRelayRequestValidator.class),
                mock(ImageRelayOrchestrator.class),
                mock(RelayOrchestrator.class),
                new EmbeddingRelayRequestValidator(objectMapper, optionService),
                embeddingRelayOrchestrator,
                new ResponsesRelayRequestValidator(objectMapper, optionService),
                responsesRelayOrchestrator,
                new ResponsesCompactionRequestValidator(objectMapper, optionService),
                compactionRelayOrchestrator,
                new RerankRelayRequestValidator(objectMapper, optionService),
                rerankRelayOrchestrator,
                new ModerationRelayRequestValidator(objectMapper, optionService),
                moderationRelayOrchestrator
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
