package com.tingyao.ai.newapi.infrastructure.security.ssrf;

import java.util.concurrent.atomic.AtomicBoolean;
import org.apache.hc.client5.http.impl.classic.CloseableHttpResponse;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class RemoteContentResponseTest {

    @Test
    void closesResponseAndAdditionalProxyResourceOnce() throws Exception {
        CloseableHttpResponse response = mock(CloseableHttpResponse.class);
        AtomicBoolean additionalResourceClosed = new AtomicBoolean();
        RemoteContentResponse remoteContentResponse = new RemoteContentResponse(response,
                () -> additionalResourceClosed.set(true));

        remoteContentResponse.close();
        remoteContentResponse.close();

        verify(response).close();
        assertThat(additionalResourceClosed).isTrue();
    }
}
