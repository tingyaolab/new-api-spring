package com.tingyao.ai.newapi.web.controller.relay;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.support.auth.OpenAiErrorResponseWriter;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class RelayNotImplementedControllerHttpTest {

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(
                new RelayNotImplementedController(new OpenAiErrorResponseWriter(new ObjectMapper()))
        ).build();
    }

    @Test
    void shouldReturnGoCompatibleNotImplementedResponseForEveryPlaceholderRoute() throws Exception {
        for (MockHttpServletRequestBuilder request : placeholderRequests()) {
            mockMvc.perform(request)
                    .andExpect(status().isNotImplemented())
                    .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                    .andExpect(jsonPath("$.error.message").value("API not implemented"))
                    .andExpect(jsonPath("$.error.type").value("new_api_error"))
                    .andExpect(jsonPath("$.error.param").value(""))
                    .andExpect(jsonPath("$.error.code").value("api_not_implemented"));
        }
    }

    private List<MockHttpServletRequestBuilder> placeholderRequests() {
        return List.of(
                post("/v1/images/variations"),
                get("/v1/files"),
                post("/v1/files"),
                delete("/v1/files/file_123"),
                get("/v1/files/file_123"),
                get("/v1/files/file_123/content"),
                post("/v1/fine-tunes"),
                get("/v1/fine-tunes"),
                get("/v1/fine-tunes/job_123"),
                post("/v1/fine-tunes/job_123/cancel"),
                get("/v1/fine-tunes/job_123/events"),
                delete("/v1/models/gpt-4o")
        );
    }
}
