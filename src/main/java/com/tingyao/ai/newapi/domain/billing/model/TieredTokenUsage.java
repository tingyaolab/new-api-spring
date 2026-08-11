package com.tingyao.ai.newapi.domain.billing.model;

/**
 * 阶梯表达式使用的 token 明细。
 */
public class TieredTokenUsage {

    /** 输入 token。 */
    private final int promptTokens;
    /** 输出 token。 */
    private final int completionTokens;
    /** 缓存读取 token。 */
    private final int cachedTokens;
    /** 通用缓存写入 token。 */
    private final int cacheCreationTokens;
    /** Anthropic 5 分钟缓存写入 token。 */
    private final int cacheCreation5mTokens;
    /** Anthropic 1 小时缓存写入 token。 */
    private final int cacheCreation1hTokens;
    /** 输入图片 token。 */
    private final int inputImageTokens;
    /** 输出图片 token。 */
    private final int outputImageTokens;
    /** 输入音频 token。 */
    private final int inputAudioTokens;
    /** 输出音频 token。 */
    private final int outputAudioTokens;
    /** 是否使用 Anthropic 用量语义。 */
    private final boolean anthropicSemantic;

    public TieredTokenUsage(int promptTokens,
                            int completionTokens,
                            int cachedTokens,
                            int cacheCreationTokens,
                            int cacheCreation5mTokens,
                            int cacheCreation1hTokens,
                            int inputImageTokens,
                            int outputImageTokens,
                            int inputAudioTokens,
                            int outputAudioTokens,
                            boolean anthropicSemantic) {
        this.promptTokens = promptTokens;
        this.completionTokens = completionTokens;
        this.cachedTokens = cachedTokens;
        this.cacheCreationTokens = cacheCreationTokens;
        this.cacheCreation5mTokens = cacheCreation5mTokens;
        this.cacheCreation1hTokens = cacheCreation1hTokens;
        this.inputImageTokens = inputImageTokens;
        this.outputImageTokens = outputImageTokens;
        this.inputAudioTokens = inputAudioTokens;
        this.outputAudioTokens = outputAudioTokens;
        this.anthropicSemantic = anthropicSemantic;
    }

    public int getPromptTokens() {
        return promptTokens;
    }

    public int getCompletionTokens() {
        return completionTokens;
    }

    public int getCachedTokens() {
        return cachedTokens;
    }

    public int getCacheCreationTokens() {
        return cacheCreationTokens;
    }

    public int getCacheCreation5mTokens() {
        return cacheCreation5mTokens;
    }

    public int getCacheCreation1hTokens() {
        return cacheCreation1hTokens;
    }

    public int getInputImageTokens() {
        return inputImageTokens;
    }

    public int getOutputImageTokens() {
        return outputImageTokens;
    }

    public int getInputAudioTokens() {
        return inputAudioTokens;
    }

    public int getOutputAudioTokens() {
        return outputAudioTokens;
    }

    public boolean isAnthropicSemantic() {
        return anthropicSemantic;
    }
}
