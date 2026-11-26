package com.xuanhong.whale.data

/**
 * 内置服务商预设。baseUrl 统一按 OpenAI 兼容格式拼接 /chat/completions。
 */
data class ProviderPreset(
    val id: String,
    val name: String,
    val short: String,
    val baseUrl: String,
    val models: List<String>,
    val keyUrl: String = "",
    val note: String = "",
    val officialThinking: Boolean = false,   // 支持 thinking:{type:enabled} + reasoning_effort
    val officialSearch: Boolean = false,     // 支持 /v1/tools/search 原生搜索
)

object Presets {

    val providers: List<ProviderPreset> = listOf(
        ProviderPreset(
            id = "deepseek",
            name = "DeepSeek 官方",
            short = "DeepSeek",
            baseUrl = "https://api.deepseek.com",
            models = listOf("deepseek-flash", "deepseek-v4-pro"),
            keyUrl = "https://platform.deepseek.com/api_keys",
            note = "按 token 计费；自带联网搜索与思考模式",
            officialThinking = true,
            officialSearch = true,
        ),
        ProviderPreset(
            id = "siliconflow",
            name = "硅基流动 SiliconFlow",
            short = "硅基",
            baseUrl = "https://api.siliconflow.cn/v1",
            models = listOf(
                "deepseek-ai/DeepSeek-V3",
                "deepseek-ai/DeepSeek-R1",
                "Qwen/Qwen3-235B-A22B",
                "moonshotai/Kimi-K2-Instruct",
            ),
            keyUrl = "https://cloud.siliconflow.cn/account/ak",
            note = "新用户赠送额度，模型多",
        ),
        ProviderPreset(
            id = "ark",
            name = "火山方舟",
            short = "火山",
            baseUrl = "https://ark.cn-beijing.volces.com/api/v3",
            models = listOf("deepseek-v3-250324", "doubao-seed-1-6-250615"),
            keyUrl = "https://console.volcengine.com/ark",
            note = "模型名建议填「推理接入点 ID」(ep-xxxx)",
        ),
        ProviderPreset(
            id = "openrouter",
            name = "OpenRouter",
            short = "OR",
            baseUrl = "https://openrouter.ai/api/v1",
            models = listOf(
                "deepseek/deepseek-chat",
                "deepseek/deepseek-r1",
                "google/gemini-2.5-pro",
                "anthropic/claude-sonnet-4",
            ),
            keyUrl = "https://openrouter.ai/keys",
            note = "聚合多家模型，统一计费",
        ),
        ProviderPreset(
            id = "ollama",
            name = "本地 Ollama",
            short = "本地",
            baseUrl = "http://127.0.0.1:11434/v1",
            models = listOf("deepseek-r1:7b", "qwen3:8b"),
            note = "需手机能访问到 Ollama 服务",
        ),
        ProviderPreset(
            id = "custom",
            name = "自定义 OpenAI 兼容",
            short = "自定义",
            baseUrl = "",
            models = listOf(""),
            note = "任何兼容 /chat/completions 的端点",
        ),
    )

    fun byId(id: String): ProviderPreset = providers.firstOrNull { it.id == id } ?: providers.first()

    /** 未知 id（用户自建的服务商）返回一个通用占位，避免误用某个预设的文案 */
    fun byIdOrGeneric(id: String): ProviderPreset = providers.firstOrNull { it.id == id }
        ?: ProviderPreset(
            id = id,
            name = "自定义",
            short = "自定义",
            baseUrl = "",
            models = emptyList(),
            note = "自定义 OpenAI 兼容端点",
        )

    /** 搜索引擎预设 */
    val searchEngines: List<Pair<String, String>> = listOf(
        "deepseek" to "DeepSeek 官方搜索",
        "anysearch" to "AnySearch",
        "tavily" to "Tavily",
        "off" to "不联网",
    )

    const val ANYSEARCH_BASE = "https://api.anysearch.com/v1/search"
    const val TAVILY_BASE = "https://api.tavily.com/search"
}
