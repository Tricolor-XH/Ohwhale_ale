package com.xuanhong.whale.data

/**
 * 统一的思考强度档位。各家 API 的取值域并不一致，发送前必须按格式映射，
 * 否则像 Qwen3.8 这种只认 low/medium/xhigh 的会直接 400。
 */
object Effort {

    /** 统一档位（id 到中文标签） */
    val LEVELS: List<Pair<String, String>> = listOf(
        "minimal" to "极简",
        "low" to "低",
        "medium" to "中",
        "high" to "高",
        "xhigh" to "极高",
        "max" to "最大",
    )

    /** 思考参数格式 */
    val FORMATS: List<Pair<String, String>> = listOf(
        "auto" to "自动",
        "deepseek" to "DeepSeek",
        "qwen38" to "Qwen3.8",
        "openrouter" to "OpenRouter",
        "openai" to "OpenAI",
        "bailian" to "百炼中转",
        "qwen" to "Qwen 旧版",
        "off" to "不发送",
    )

    fun labelOf(level: String): String =
        LEVELS.firstOrNull { it.first == level }?.second ?: level

    /**
     * 把统一档位映射为该格式实际接受的取值。
     * 依据 2026-11 各家文档：
     *  - deepseek   : none / low / high / max        （medium、xhigh → high）
     *  - qwen38     : low / medium / xhigh           （high → xhigh；其它值会报错）
     *  - openrouter : none / minimal / low / medium / high / xhigh / max（全支持）
     *  - openai     : minimal / low / medium / high  （xhigh、max → high）
     */
    fun map(level: String, format: String): String? = when (format) {
        "openrouter" -> level
        "deepseek", "bailian" -> when (level) {
            "max" -> "max"
            "xhigh", "high", "medium" -> "high"
            else -> "low"
        }
        "qwen38" -> when (level) {
            "max", "xhigh", "high" -> "xhigh"
            "medium" -> "medium"
            else -> "low"
        }
        "openai" -> when (level) {
            "minimal" -> "minimal"
            "low" -> "low"
            "medium" -> "medium"
            else -> "high"
        }
        else -> null
    }

    /** 该格式支持哪些档位（用于 UI 灰显或提示） */
    fun supported(level: String, format: String): Boolean = when (format) {
        "off" -> false
        "qwen" -> true          // 只有布尔开关，档位无意义
        else -> map(level, format) != null
    }

    /** 按端点 + 模型名推断参数格式；explicit 不是 auto 时直接用它 */
    fun resolveFormat(baseUrl: String, model: String, explicit: String): String {
        if (explicit != "auto") return explicit
        val b = baseUrl.lowercase()
        val m = model.lowercase()

        // 模型名优先：Qwen3.8 取值域最窄（只认 low/medium/xhigh），传错直接报错
        if (m.contains("qwen3.8") || m.contains("qwen3-8")) return "qwen38"

        return when {
            b.contains("openrouter.ai") -> "openrouter"
            b.contains("api.deepseek.com") -> "deepseek"
            b.contains("volces.com") -> "deepseek"
            b.contains("dashscope") || b.contains("aliyuncs") -> when {
                m.contains("deepseek") || m.contains("glm") || m.contains("kimi") -> "bailian"
                m.contains("qwen") -> "qwen"
                else -> "openai"
            }
            m.contains("qwen3") || m.contains("qwq") -> "qwen"
            else -> "openai"
        }
    }
}
