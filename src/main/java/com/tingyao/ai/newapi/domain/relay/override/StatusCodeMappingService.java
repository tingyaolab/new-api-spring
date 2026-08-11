package com.tingyao.ai.newapi.domain.relay.override;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.domain.relay.common.RelayHttpResponse;
import com.tingyao.ai.newapi.domain.relay.common.RelayStreamHttpResponse;
import org.springframework.http.HttpStatusCode;
import org.springframework.stereotype.Service;

@Service
public class StatusCodeMappingService {

    private final ObjectMapper objectMapper;

    public StatusCodeMappingService(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    /**
     * 映射只改变对外响应。
     * 调用方须先完成重试判定。
     */
    public RelayHttpResponse apply(RelayHttpResponse response, String configuredMapping) {
        if (response == null) {
            return null;
        }
        HttpStatusCode mappedStatus = map(response.getStatusCode(), configuredMapping);
        if (mappedStatus == response.getStatusCode()) {
            return response;
        }
        return new RelayHttpResponse(
                mappedStatus,
                response.getHeaders(),
                response.getBody(),
                response.getBodyBytes(),
                response.getUsageBody(),
                response.getUpstreamRequestId()
        );
    }

    public RelayStreamHttpResponse apply(RelayStreamHttpResponse response, String configuredMapping) {
        if (response == null) {
            return null;
        }
        HttpStatusCode mappedStatus = map(response.getStatusCode(), configuredMapping);
        if (mappedStatus == response.getStatusCode()) {
            return response;
        }
        return new RelayStreamHttpResponse(mappedStatus, response.getHeaders(), response.getStreamingResponseBody());
    }

    /**
     * 配置非法时保持原状态。
     * 不能因管理配置放大故障。
     */
    private HttpStatusCode map(HttpStatusCode sourceStatus, String configuredMapping) {
        if (sourceStatus == null || sourceStatus.value() == 200 || configuredMapping == null || configuredMapping.isBlank()) {
            return sourceStatus;
        }
        try {
            JsonNode mapping = objectMapper.readTree(configuredMapping);
            if (mapping == null || !mapping.isObject()) {
                return sourceStatus;
            }
            JsonNode mappedValue = mapping.get(String.valueOf(sourceStatus.value()));
            Integer statusCode = readStatusCode(mappedValue);
            if (statusCode == null) {
                return sourceStatus;
            }
            return HttpStatusCode.valueOf(statusCode);
        } catch (Exception exception) {
            return sourceStatus;
        }
    }

    private Integer readStatusCode(JsonNode value) {
        if (value == null || value.isNull()) {
            return null;
        }
        if (value.isInt()) {
            return value.intValue();
        }
        if (value.isFloatingPointNumber() && value.decimalValue().stripTrailingZeros().scale() <= 0) {
            return value.intValue();
        }
        if (value.isTextual()) {
            try {
                return Integer.valueOf(value.textValue());
            } catch (NumberFormatException exception) {
                return null;
            }
        }
        return null;
    }
}
