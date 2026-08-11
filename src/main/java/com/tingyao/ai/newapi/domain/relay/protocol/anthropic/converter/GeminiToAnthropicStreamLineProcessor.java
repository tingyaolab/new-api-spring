package com.tingyao.ai.newapi.domain.relay.protocol.anthropic.converter;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.domain.billing.accounting.BillingSession;
import com.tingyao.ai.newapi.domain.relay.common.RelayContext;
import com.tingyao.ai.newapi.domain.relay.common.RelayUsageSnapshot;
import com.tingyao.ai.newapi.domain.relay.helper.token.RelayOutputTokenEstimator;
import com.tingyao.ai.newapi.domain.relay.protocol.gemini.usage.GeminiUsageMapper;
import com.tingyao.ai.newapi.domain.relay.stream.RelayStreamContextAwareProcessor;
import com.tingyao.ai.newapi.domain.relay.stream.model.RelayStreamProcessedLine;

/** 以 Gemini -> OpenAI Chat -> Claude 的既有转换链处理单次上游流。 */
public class GeminiToAnthropicStreamLineProcessor implements RelayStreamContextAwareProcessor {

    private final OpenAiChatToAnthropicStreamLineProcessor openAiProcessor;
    private final GeminiToOpenAiChatStreamLineConverter geminiConverter;

    public GeminiToAnthropicStreamLineProcessor(ObjectMapper objectMapper,
                                                 OpenAiChatToAnthropicUsageConverter usageConverter,
                                                 RelayOutputTokenEstimator outputTokenEstimator,
                                                 GeminiUsageMapper geminiUsageMapper) {
        this.openAiProcessor = new OpenAiChatToAnthropicStreamLineProcessor(objectMapper, usageConverter);
        this.geminiConverter = new GeminiToOpenAiChatStreamLineConverter(
                objectMapper, outputTokenEstimator, geminiUsageMapper);
    }

    @Override
    public void initialize(RelayContext relayContext) {
        openAiProcessor.setEstimatedPromptTokens(resolveEstimatedPromptTokens(relayContext));
        geminiConverter.initialize(relayContext);
    }

    @Override
    public RelayStreamProcessedLine process(String upstreamLine) {
        String openAiLine = geminiConverter.convert(upstreamLine);
        if (openAiLine == null) {
            return RelayStreamProcessedLine.suppress();
        }
        // 事件语义复用 B2，避免在 Gemini 分支重复维护 Claude 内容块状态。
        RelayStreamProcessedLine processedLine = openAiProcessor.process(openAiLine);
        return replaceWithGeminiUsage(processedLine, geminiConverter.getLatestGeminiUsage());
    }

    @Override
    public RelayStreamProcessedLine finish() {
        RelayUsageSnapshot finalGeminiUsage = geminiConverter.resolveFinalUsage();
        String finalOpenAiLine = geminiConverter.buildFinalOpenAiLine(finalGeminiUsage);
        // 先送终态 usage 以冲刷 B2 缓冲的最后一个内容 chunk，再执行最终关闭。
        RelayStreamProcessedLine beforeFinish = finalOpenAiLine == null
                ? RelayStreamProcessedLine.suppress()
                : openAiProcessor.process(finalOpenAiLine);
        RelayStreamProcessedLine finishedLine = openAiProcessor.finish();
        String responseContent = mergeResponseContent(beforeFinish, finishedLine);
        RelayUsageSnapshot usageSnapshot = finalGeminiUsage == null
                ? selectUsage(beforeFinish, finishedLine)
                : finalGeminiUsage;
        return RelayStreamProcessedLine.forward(responseContent, usageSnapshot);
    }

    private RelayStreamProcessedLine replaceWithGeminiUsage(RelayStreamProcessedLine processedLine,
                                                              RelayUsageSnapshot geminiUsage) {
        if (geminiUsage == null) {
            return processedLine;
        }
        // 客户端事件由 OpenAI 转换器生成，结算必须保留 Gemini 原始语义。
        return RelayStreamProcessedLine.forward(processedLine.getResponseContent(), geminiUsage);
    }

    private String mergeResponseContent(RelayStreamProcessedLine beforeFinish,
                                        RelayStreamProcessedLine finishedLine) {
        String firstContent = beforeFinish.getResponseContent();
        String secondContent = finishedLine.getResponseContent();
        if (firstContent == null) {
            return secondContent;
        }
        if (secondContent == null) {
            return firstContent;
        }
        return firstContent + secondContent;
    }

    private RelayUsageSnapshot selectUsage(RelayStreamProcessedLine beforeFinish,
                                            RelayStreamProcessedLine finishedLine) {
        return finishedLine.getUsageSnapshot() == null
                ? beforeFinish.getUsageSnapshot()
                : finishedLine.getUsageSnapshot();
    }

    private int resolveEstimatedPromptTokens(RelayContext relayContext) {
        if (relayContext == null) {
            return 0;
        }
        BillingSession billingSession = relayContext.getBillingSession();
        if (billingSession == null || billingSession.getSnapshot() == null) {
            return 0;
        }
        return Math.max(billingSession.getSnapshot().getPromptTokens(), 0);
    }
}
