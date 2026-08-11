package com.tingyao.ai.newapi.domain.relay.stream;

import com.tingyao.ai.newapi.domain.relay.stream.model.RelayStreamProcessedLine;

/** 协议流将上游文本行转换为下游输出与结算用量。 */
@FunctionalInterface
public interface RelayStreamLineProcessor {

    RelayStreamProcessedLine process(String upstreamLine);

    /** 上游流结束时处理被协议缓冲的最后一个数据块。 */
    default RelayStreamProcessedLine finish() {
        return RelayStreamProcessedLine.suppress();
    }
}
