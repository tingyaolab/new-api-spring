package com.tingyao.ai.newapi.domain.relay.stream;

import com.tingyao.ai.newapi.domain.relay.common.RelayContext;

/** 需要在连接建立后读取选路与预扣上下文的协议流处理器。 */
public interface RelayStreamContextAwareProcessor extends RelayStreamLineProcessor {

    void initialize(RelayContext relayContext);
}
