package com.tingyao.ai.newapi.domain.channel;

import org.springframework.stereotype.Component;

import java.util.Map;

/** 按 Go ChannelBaseURLs 解析渠道的默认基础地址。 */
@Component
public class ChannelDefaultBaseUrlResolver {

    /** 仅登记 Go 表中有明确默认地址的渠道类型。 */
    private static final Map<Integer, String> DEFAULT_BASE_URLS = Map.ofEntries(
            Map.entry(ChannelConstants.TYPE_OPENAI, "https://api.openai.com"),
            Map.entry(2, "https://oa.api2d.net"),
            Map.entry(ChannelConstants.TYPE_OLLAMA, "http://localhost:11434"),
            Map.entry(5, "https://api.openai-sb.com"),
            Map.entry(6, "https://api.openaimax.com"),
            Map.entry(7, "https://api.ohmygpt.com"),
            Map.entry(9, "https://api.caipacity.com"),
            Map.entry(10, "https://api.aiproxy.io"),
            Map.entry(12, "https://api.api2gpt.com"),
            Map.entry(13, "https://api.aigc2d.com"),
            Map.entry(ChannelConstants.TYPE_ANTHROPIC, "https://api.anthropic.com"),
            Map.entry(15, "https://aip.baidubce.com"),
            Map.entry(16, "https://open.bigmodel.cn"),
            Map.entry(ChannelConstants.TYPE_ALI, "https://dashscope.aliyuncs.com"),
            Map.entry(19, "https://api.360.cn"),
            Map.entry(ChannelConstants.TYPE_OPEN_ROUTER, "https://openrouter.ai/api"),
            Map.entry(21, "https://api.aiproxy.io"),
            Map.entry(22, "https://fastgpt.run/api/openapi"),
            Map.entry(23, "https://hunyuan.tencentcloudapi.com"),
            Map.entry(ChannelConstants.TYPE_GEMINI, "https://generativelanguage.googleapis.com"),
            Map.entry(25, "https://api.moonshot.cn"),
            Map.entry(26, "https://open.bigmodel.cn"),
            Map.entry(27, "https://api.perplexity.ai"),
            Map.entry(31, "https://api.lingyiwanwu.com"),
            Map.entry(34, "https://api.cohere.ai"),
            Map.entry(35, "https://api.minimax.chat"),
            Map.entry(37, "https://api.dify.ai"),
            Map.entry(ChannelConstants.TYPE_JINA, "https://api.jina.ai"),
            Map.entry(39, "https://api.cloudflare.com"),
            Map.entry(40, "https://api.siliconflow.cn"),
            Map.entry(42, "https://api.mistral.ai"),
            Map.entry(43, "https://api.deepseek.com"),
            Map.entry(44, "https://api.moka.ai"),
            Map.entry(ChannelConstants.TYPE_VOLC_ENGINE, "https://ark.cn-beijing.volces.com"),
            Map.entry(46, "https://qianfan.baidubce.com"),
            Map.entry(ChannelConstants.TYPE_XAI, "https://api.x.ai"),
            Map.entry(49, "https://api.coze.cn"),
            Map.entry(50, "https://api.klingai.com"),
            Map.entry(51, "https://visual.volcengineapi.com"),
            Map.entry(52, "https://api.vidu.cn"),
            Map.entry(53, "https://llm.submodel.ai"),
            Map.entry(54, "https://ark.cn-beijing.volces.com"),
            Map.entry(ChannelConstants.TYPE_SORA, "https://api.openai.com"),
            Map.entry(ChannelConstants.TYPE_REPLICATE, "https://api.replicate.com"),
            Map.entry(ChannelConstants.TYPE_CODEX, "https://chatgpt.com")
    );

    /** 显式配置优先；Go 表中默认值为空的类型返回空字符串。 */
    public String resolve(String configuredBaseUrl, Integer channelType) {
        if (configuredBaseUrl != null && !configuredBaseUrl.isBlank()) {
            return configuredBaseUrl.trim();
        }
        return resolveDefault(channelType);
    }

    public String resolveDefault(Integer channelType) {
        // 未登记或类型缺失均表示 Go 表没有可用的默认地址。
        if (channelType == null) {
            return "";
        }
        return DEFAULT_BASE_URLS.getOrDefault(channelType, "");
    }
}
