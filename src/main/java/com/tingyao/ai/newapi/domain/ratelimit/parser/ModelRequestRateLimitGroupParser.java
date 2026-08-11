package com.tingyao.ai.newapi.domain.ratelimit.parser;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.domain.ratelimit.ModelRequestRateLimitThreshold;
import com.tingyao.ai.newapi.domain.ratelimit.enums.ModelRequestRateLimitGroupErrorType;
import com.tingyao.ai.newapi.domain.ratelimit.exception.ModelRequestRateLimitGroupParseException;
import org.springframework.stereotype.Component;

import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;

/** 按 Go map[string][2]int 语义解析模型请求分组限流配置。 */
@Component
public class ModelRequestRateLimitGroupParser {

    private static final long MAX_RATE_LIMIT = Integer.MAX_VALUE;

    private final ObjectMapper objectMapper;

    public ModelRequestRateLimitGroupParser(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public Map<String, ModelRequestRateLimitThreshold> parse(String value)
            throws ModelRequestRateLimitGroupParseException {
        JsonNode root = parseRoot(value);
        if (root.isNull()) {
            return Map.of();
        }
        if (!root.isObject()) {
            throw new ModelRequestRateLimitGroupParseException(ModelRequestRateLimitGroupErrorType.INVALID_FORMAT);
        }

        Map<String, ModelRequestRateLimitThreshold> thresholds = new LinkedHashMap<>();
        Iterator<Map.Entry<String, JsonNode>> groups = root.fields();
        while (groups.hasNext()) {
            Map.Entry<String, JsonNode> group = groups.next();
            long[] limits = parseLimits(group.getValue());
            validateLimits(group.getKey(), limits);
            thresholds.put(group.getKey(), new ModelRequestRateLimitThreshold(
                    (int) limits[0], (int) limits[1]
            ));
        }
        return thresholds;
    }

    private JsonNode parseRoot(String value) throws ModelRequestRateLimitGroupParseException {
        if (value == null || value.isBlank()) {
            throw new ModelRequestRateLimitGroupParseException(ModelRequestRateLimitGroupErrorType.INVALID_FORMAT);
        }
        try {
            JsonNode root = objectMapper.readTree(value);
            if (root == null) {
                throw new ModelRequestRateLimitGroupParseException(ModelRequestRateLimitGroupErrorType.INVALID_FORMAT);
            }
            return root;
        } catch (ModelRequestRateLimitGroupParseException exception) {
            throw exception;
        } catch (Exception exception) {
            throw new ModelRequestRateLimitGroupParseException(ModelRequestRateLimitGroupErrorType.INVALID_FORMAT);
        }
    }

    private long[] parseLimits(JsonNode limitsNode) throws ModelRequestRateLimitGroupParseException {
        if (limitsNode.isNull()) {
            return new long[]{0, 0};
        }
        if (!limitsNode.isArray()) {
            throw new ModelRequestRateLimitGroupParseException(ModelRequestRateLimitGroupErrorType.INVALID_FORMAT);
        }
        long totalCount = readLimit(limitsNode, 0);
        long successCount = readLimit(limitsNode, 1);
        return new long[]{totalCount, successCount};
    }

    private long readLimit(JsonNode limitsNode, int index) throws ModelRequestRateLimitGroupParseException {
        if (index >= limitsNode.size() || limitsNode.get(index).isNull()) {
            return 0;
        }
        JsonNode limit = limitsNode.get(index);
        if (!limit.isIntegralNumber() || !limit.canConvertToLong()) {
            throw new ModelRequestRateLimitGroupParseException(ModelRequestRateLimitGroupErrorType.INVALID_FORMAT);
        }
        return limit.longValue();
    }

    private void validateLimits(String group, long[] limits) throws ModelRequestRateLimitGroupParseException {
        if (limits[0] < 0 || limits[1] < 1) {
            throw new ModelRequestRateLimitGroupParseException(
                    ModelRequestRateLimitGroupErrorType.INVALID_LIMIT, group, limits[0], limits[1]
            );
        }
        if (limits[0] > MAX_RATE_LIMIT || limits[1] > MAX_RATE_LIMIT) {
            throw new ModelRequestRateLimitGroupParseException(
                    ModelRequestRateLimitGroupErrorType.LIMIT_EXCEEDS_MAX, group, limits[0], limits[1]
            );
        }
    }
}
