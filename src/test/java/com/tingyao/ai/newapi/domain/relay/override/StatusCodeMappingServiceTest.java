package com.tingyao.ai.newapi.domain.relay.override;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.domain.relay.common.RelayHttpResponse;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;

import static org.assertj.core.api.Assertions.assertThat;

class StatusCodeMappingServiceTest {

    private final StatusCodeMappingService service = new StatusCodeMappingService(new ObjectMapper());

    @Test
    void shouldMapConfiguredNonSuccessStatus() {
        RelayHttpResponse response = new RelayHttpResponse(HttpStatus.TOO_MANY_REQUESTS, new HttpHeaders(), "{}", "rid");

        RelayHttpResponse mapped = service.apply(response, "{\"429\":\"503\"}");

        assertThat(mapped.getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
        assertThat(mapped.getBody()).isEqualTo("{}");
    }

    @Test
    void shouldKeepSuccessAndInvalidValuesUntouched() {
        RelayHttpResponse success = new RelayHttpResponse(HttpStatus.OK, new HttpHeaders(), "{}", "rid");
        RelayHttpResponse failure = new RelayHttpResponse(HttpStatus.BAD_GATEWAY, new HttpHeaders(), "{}", "rid");

        assertThat(service.apply(success, "{\"200\":400}")).isSameAs(success);
        assertThat(service.apply(failure, "{\"502\":400.5}")).isSameAs(failure);
        assertThat(service.apply(failure, "invalid-json")).isSameAs(failure);
    }
}
