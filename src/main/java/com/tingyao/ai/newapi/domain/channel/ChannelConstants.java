package com.tingyao.ai.newapi.domain.channel;

public final class ChannelConstants {

    /** Go 渠道类型：OpenAI。 */
    public static final int TYPE_OPENAI = 1;
    /** Go 渠道类型：Azure OpenAI。 */
    public static final int TYPE_AZURE = 3;
    /** Go 渠道类型：Ollama。 */
    public static final int TYPE_OLLAMA = 4;
    /** Go 渠道类型：自定义 OpenAI 兼容渠道。 */
    public static final int TYPE_CUSTOM = 8;
    /** Go 渠道类型：Anthropic。 */
    public static final int TYPE_ANTHROPIC = 14;
    /** Go 渠道类型：Ali。 */
    public static final int TYPE_ALI = 17;
    /** Go 渠道类型：OpenRouter。 */
    public static final int TYPE_OPEN_ROUTER = 20;
    /** Go 渠道类型：Gemini。 */
    public static final int TYPE_GEMINI = 24;
    /** Go 渠道类型：AWS。 */
    public static final int TYPE_AWS = 33;
    /** Go 渠道类型：Jina。 */
    public static final int TYPE_JINA = 38;
    /** Go 渠道类型：Vertex AI。 */
    public static final int TYPE_VERTEX_AI = 41;
    /** Go 渠道类型：VolcEngine。 */
    public static final int TYPE_VOLC_ENGINE = 45;
    /** Go 渠道类型：xAI。 */
    public static final int TYPE_XAI = 48;
    /** Go 渠道类型：Sora。 */
    public static final int TYPE_SORA = 55;
    /** Go 渠道类型：Replicate。 */
    public static final int TYPE_REPLICATE = 56;
    /** Go 渠道类型：ChatGPT Subscription（Codex）。 */
    public static final int TYPE_CODEX = 57;
    /** Go 渠道类型：Advanced Custom。 */
    public static final int TYPE_ADVANCED_CUSTOM = 58;

    public static final int STATUS_ENABLED = 1;
    public static final int STATUS_MANUAL_DISABLED = 2;
    public static final int STATUS_AUTO_DISABLED = 3;
    public static final String DEFAULT_GROUP = "default";
    public static final String DEFAULT_CREATE_MODE = "single";

    private ChannelConstants() {
    }
}
