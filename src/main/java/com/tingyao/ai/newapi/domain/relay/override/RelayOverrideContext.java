package com.tingyao.ai.newapi.domain.relay.override;

import com.tingyao.ai.newapi.infrastructure.persistence.channel.entity.ChannelEntity;
import java.util.List;
import java.util.Map;

/** 参数覆盖所需的最小中继上下文，供不同协议复用。 */
public interface RelayOverrideContext {

    ChannelEntity getSelectedChannel();

    String getUpstreamModel();

    String getRequestModel();

    String getRequestPath();

    int getRetryIndex();

    Map<String, String> getRequestHeaders();

    Object getParamOverrideTemplate();

    /** 保存本次实际执行的覆盖操作，供消费日志展示。 */
    default void setParamOverrideAudit(List<String> auditLines) {
    }
}
