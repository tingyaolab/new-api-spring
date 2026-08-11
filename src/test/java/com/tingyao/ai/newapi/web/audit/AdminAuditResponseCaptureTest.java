package com.tingyao.ai.newapi.web.audit;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletResponse;

import java.util.Arrays;

import static org.assertj.core.api.Assertions.assertThat;

class AdminAuditResponseCaptureTest {

    @Test
    void capturesOnlyConfiguredResponsePrefix() throws Exception {
        AdminAuditResponseCapture response = new AdminAuditResponseCapture(new MockHttpServletResponse());
        byte[] payload = new byte[AdminAuditResponseCapture.MAX_CAPTURE_BYTES + 128];
        Arrays.fill(payload, (byte) 'a');

        response.getOutputStream().write(payload);

        assertThat(response.getCapturedBody()).hasSize(AdminAuditResponseCapture.MAX_CAPTURE_BYTES);
    }
}
