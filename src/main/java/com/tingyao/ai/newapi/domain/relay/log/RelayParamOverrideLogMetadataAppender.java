package com.tingyao.ai.newapi.domain.relay.log;

import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;

/** 将参数覆盖审计统一写入 Go 兼容的日志元数据字段。 */
@Component
public class RelayParamOverrideLogMetadataAppender {

    public void append(Map<String, Object> other, List<String> auditLines) {
        if (other == null || auditLines == null || auditLines.isEmpty()) {
            return;
        }
        other.put("po", List.copyOf(auditLines));
    }
}
