package com.tingyao.ai.newapi.domain.log.audit;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.support.web.ClientIpResolver;
import com.tingyao.ai.newapi.common.context.AuthContext;
import com.tingyao.ai.newapi.infrastructure.persistence.log.entity.LogEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.log.repository.LogRepository;
import com.tingyao.ai.newapi.web.audit.AdminAuditResponseCapture;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.servlet.HandlerMapping;

import java.io.IOException;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AdminAuditServiceTest {

    private final ObjectMapper objectMapper = new ObjectMapper();
    private LogRepository logRepository;
    private AdminAuditService adminAuditService;

    @BeforeEach
    void setUp() {
        logRepository = mock(LogRepository.class);
        when(logRepository.isPersistenceAvailable()).thenReturn(true);
        adminAuditService = new AdminAuditService(
                logRepository, new AdminAuditActionResolver(), objectMapper, new ClientIpResolver());
    }

    @Test
    void recordFallbackPersistsGoCompatibleAuditData() throws IOException {
        MockHttpServletRequest request = request("DELETE", "/api/channel/7", "/api/channel/{id}");
        request.setAttribute(HandlerMapping.URI_TEMPLATE_VARIABLES_ATTRIBUTE, Map.of("id", "7"));
        request.addHeader("X-Forwarded-For", "203.0.113.4, 10.0.0.8");
        AdminAuditResponseCapture response = responseWithBody("{\"success\":false}");

        adminAuditService.recordFallback(request, response, adminContext());

        ArgumentCaptor<LogEntity> captor = ArgumentCaptor.forClass(LogEntity.class);
        verify(logRepository).insert(captor.capture());
        LogEntity logEntity = captor.getValue();
        Map<String, Object> other = objectMapper.readValue(logEntity.getOther(), new TypeReference<>() {
        });
        Map<String, Object> operation = mapValue(other, "op");
        Map<String, Object> adminInfo = mapValue(other, "admin_info");
        Map<String, Object> auditInfo = mapValue(other, "audit_info");

        assertThat(logEntity.getType()).isEqualTo(3);
        assertThat(logEntity.getUserId()).isEqualTo(9);
        assertThat(logEntity.getContent()).isEqualTo("DELETE /api/channel/{id}");
        assertThat(logEntity.getIp()).isEqualTo("203.0.113.4");
        assertThat(operation).containsEntry("action", "channel.delete");
        assertThat(adminInfo).containsEntry("admin_id", 9).containsEntry("auth_method", "access_token");
        assertThat(auditInfo).containsEntry("status", 200).containsEntry("success", false);
        assertThat(mapValue(auditInfo, "params")).containsEntry("id", "7");
    }

    @Test
    void recordFallbackUsesGenericActionWithoutCapturingRequestBody() throws IOException {
        MockHttpServletRequest request = request("PATCH", "/api/system-info/instances/node-a", "/api/system-info/instances/{node_name}");
        request.setContent("{\"password\":\"not-for-audit\"}".getBytes());
        AdminAuditResponseCapture response = responseWithBody("{\"success\":true}");

        adminAuditService.recordFallback(request, response, adminContext());

        ArgumentCaptor<LogEntity> captor = ArgumentCaptor.forClass(LogEntity.class);
        verify(logRepository).insert(captor.capture());
        Map<String, Object> other = objectMapper.readValue(captor.getValue().getOther(), new TypeReference<>() {
        });
        Map<String, Object> operation = mapValue(other, "op");

        assertThat(operation).containsEntry("action", "generic");
        assertThat(mapValue(operation, "params"))
                .containsEntry("method", "PATCH")
                .containsEntry("route", "/api/system-info/instances/{node_name}");
        assertThat(captor.getValue().getOther()).doesNotContain("not-for-audit");
    }

    @Test
    void recordFallbackSkipsManuallyRecordedRequest() throws IOException {
        MockHttpServletRequest request = request("POST", "/api/channel", "/api/channel");
        adminAuditService.markRecorded(request);

        adminAuditService.recordFallback(request, responseWithBody("{\"success\":true}"), adminContext());

        verify(logRepository, never()).insert(org.mockito.ArgumentMatchers.any());
    }

    private MockHttpServletRequest request(String method, String path, String route) {
        MockHttpServletRequest request = new MockHttpServletRequest(method, path);
        request.setAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE, route);
        return request;
    }

    private AdminAuditResponseCapture responseWithBody(String body) throws IOException {
        AdminAuditResponseCapture response = new AdminAuditResponseCapture(new MockHttpServletResponse());
        response.getWriter().write(body);
        response.flushBuffer();
        return response;
    }

    private AuthContext adminContext() {
        return new AuthContext(9, "operator", "", 10, 1, "default", true);
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> mapValue(Map<String, Object> source, String key) {
        return (Map<String, Object>) source.get(key);
    }
}
