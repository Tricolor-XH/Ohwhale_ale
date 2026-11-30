package com.xuanhong.whale.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

enum class ThemeStyle { DEEPSEEK, GEMINI }

data class Settings(
    val theme: ThemeStyle = ThemeStyle.DEEPSEEK,
    /** 外观：auto 跟随系统 / light 始终浅色 / dark 始终深色 */
    val darkMode: String = "auto",
    /** 背景极光动效 */
    val backgroundFx: Boolean = true,
    /** 界面背景：极光 / 纯色 / 自定义素材 */
    val background: BackgroundStyle = BackgroundStyle(),
    /** 消息正文字体 */
    val font: FontPref = FontPref(),
    /** 用户气泡的贴图 */
    val bubble: BubbleStyle = BubbleStyle(),
    /** 深度思考栏的质感：solid / translucent / glass */
    val reasoningStyle: String = "solid",
    val providerId: String = "deepseek",
    val baseUrl: String = "https://api.deepseek.com",
    val apiKey: String = "",
    val model: String = "deepseek-flash",
    val thinking: Boolean = false,
    /** 思考强度：none / low / high / max（DeepSeek 官方取值域） */
    val reasonEffort: String = "high",
    /** 思考参数格式：auto / deepseek / openai / openrouter / qwen / off */
    val reasonFormat: String = "auto",
    val searchOn: Boolean = false,
    val searchEngine: String = "deepseek",
    val searchKey: String = "",
    val searchBaseUrl: String = "",
    /**
     * 是否允许模型调用工具（联网搜索走 function calling 时才会用到）。
     * 关掉后请求里不带 tools，模型只做纯文本生成。
     * gpt-oss 这类严格遵循 Harmony 格式的本地模型，走工具分支容易输出畸形结构。
     */
    val toolCalls: Boolean = true,
    /** 长期记忆：模型可读写本地一个文本文件，内容每轮注入 system prompt */
    val memoryOn: Boolean = false,
    /** 是否把记忆内容带进每轮对话。关掉只是不注入，文件还在，模型仍可用工具去读 */
    val memoryInject: Boolean = true,
    val systemPrompt: String = "",
    val temperature: Float = 1.0f,
    /** 图片发送质量：eco / standard / original */
    val imageQuality: String = "standard",
    val streamOutput: Boolean = true,
    // 备用通道：主通道 429/402 时自动接管
    val autoFallback: Boolean = true,
    val fbProviderId: String = "siliconflow",
    val fbBaseUrl: String = "https://api.siliconflow.cn/v1",
    val fbApiKey: String = "",
    val fbModel: String = "deepseek-ai/DeepSeek-V3",
    /** 每个服务商各自保存的 Key，跨服务商切换时不丢 */
    val providerKeys: Map<String, String> = emptyMap(),
    /** 各服务商的独立配置档案 */
    val profiles: List<ProviderProfile> = emptyList(),
) {
    val preset: ProviderPreset get() = Presets.byIdOrGeneric(providerId)
    val currentProfile: ProviderProfile? get() = profiles.firstOrNull { it.id == providerId }
    val ready: Boolean get() = apiKey.isNotBlank() && baseUrl.isNotBlank() && model.isNotBlank()
    val fbReady: Boolean get() =
        autoFallback && fbApiKey.isNotBlank() && fbBaseUrl.isNotBlank() && fbModel.isNotBlank()
}

class SettingsStore(ctx: Context) {

    private val sp = ctx.getSharedPreferences("whale_settings", Context.MODE_PRIVATE)

    private val _state = MutableStateFlow(load())
    val state: StateFlow<Settings> = _state

    private fun load(): Settings {
        val def = Settings()
        val themeName = sp.getString("theme", def.theme.name) ?: def.theme.name

        val storedKeys = runCatching {
            Json.decodeFromString<Map<String, String>>(sp.getString("providerKeys", "{}") ?: "{}")
        }.getOrDefault(emptyMap())

        val storedProfiles = runCatching {
            Json.decodeFromString<List<ProviderProfile>>(sp.getString("profiles", "[]") ?: "[]")
        }.getOrDefault(emptyList())
        val byId = storedProfiles.associateBy { it.id }

        // 以 Presets 为骨架补齐，缺少的用默认值，多余的（自定义）保留
        val skeleton = Presets.providers.map { p ->
            byId[p.id] ?: ProviderProfile(
                id = p.id,
                name = p.name,
                baseUrl = p.baseUrl,
                apiKey = "",
                models = p.models.filter { it.isNotBlank() },
                lastModel = p.models.firstOrNull().orEmpty(),
            )
        }
        val extras = storedProfiles.filter { sp2 -> Presets.providers.none { it.id == sp2.id } }
        // 老版本只存了 providerKeys，迁移进档案
        val profiles = (skeleton + extras).map { prof ->
            val migrated = prof.apiKey.ifBlank { storedKeys[prof.id].orEmpty() }
            if (migrated != prof.apiKey) prof.copy(apiKey = migrated) else prof
        }

        val base = Settings(
            theme = runCatching { ThemeStyle.valueOf(themeName) }.getOrDefault(def.theme),
            darkMode = sp.getString("darkMode", def.darkMode) ?: def.darkMode,
            backgroundFx = sp.getBoolean("backgroundFx", def.backgroundFx),
            background = runCatching {
                Json.decodeFromString<BackgroundStyle>(sp.getString("background", "{}") ?: "{}")
            }.getOrDefault(def.background),
            font = runCatching {
                Json.decodeFromString<FontPref>(sp.getString("font", "{}") ?: "{}")
            }.getOrDefault(def.font),
            bubble = runCatching {
                Json.decodeFromString<BubbleStyle>(sp.getString("bubble", "{}") ?: "{}")
            }.getOrDefault(def.bubble),
            reasoningStyle = sp.getString("reasoningStyle", def.reasoningStyle) ?: def.reasoningStyle,
            providerId = sp.getString("providerId", def.providerId) ?: def.providerId,
            baseUrl = sp.getString("baseUrl", def.baseUrl) ?: def.baseUrl,
            apiKey = sp.getString("apiKey", def.apiKey) ?: def.apiKey,
            model = sp.getString("model", def.model) ?: def.model,
            thinking = sp.getBoolean("thinking", def.thinking),
            reasonEffort = sp.getString("reasonEffort", def.reasonEffort) ?: def.reasonEffort,
            reasonFormat = sp.getString("reasonFormat", def.reasonFormat) ?: def.reasonFormat,
            searchOn = sp.getBoolean("searchOn", def.searchOn),
            searchEngine = sp.getString("searchEngine", def.searchEngine) ?: def.searchEngine,
            searchKey = sp.getString("searchKey", def.searchKey) ?: def.searchKey,
            searchBaseUrl = sp.getString("searchBaseUrl", def.searchBaseUrl) ?: def.searchBaseUrl,
            toolCalls = sp.getBoolean("toolCalls", def.toolCalls),
            memoryOn = sp.getBoolean("memoryOn", def.memoryOn),
            memoryInject = sp.getBoolean("memoryInject", def.memoryInject),
            systemPrompt = sp.getString("systemPrompt", def.systemPrompt) ?: def.systemPrompt,
            temperature = sp.getFloat("temperature", def.temperature),
            imageQuality = sp.getString("imageQuality", def.imageQuality) ?: def.imageQuality,
            streamOutput = sp.getBoolean("streamOutput", def.streamOutput),
            autoFallback = sp.getBoolean("autoFallback", def.autoFallback),
            fbProviderId = sp.getString("fbProviderId", def.fbProviderId) ?: def.fbProviderId,
            fbBaseUrl = sp.getString("fbBaseUrl", def.fbBaseUrl) ?: def.fbBaseUrl,
            fbApiKey = sp.getString("fbApiKey", def.fbApiKey) ?: def.fbApiKey,
            fbModel = sp.getString("fbModel", def.fbModel) ?: def.fbModel,
            providerKeys = storedKeys,
            profiles = profiles,
        )
        return base.withActiveProfile()
    }

    fun update(block: (Settings) -> Settings) {
        // 每次变更都把激活字段同步回它所属服务商的档案
        val next = block(_state.value).withActiveProfile()
        sp.edit()
            .putString("theme", next.theme.name)
            .putString("darkMode", next.darkMode)
            .putBoolean("backgroundFx", next.backgroundFx)
            .putString("background", Json.encodeToString(next.background))
            .putString("font", Json.encodeToString(next.font))
            .putString("bubble", Json.encodeToString(next.bubble))
            .putString("reasoningStyle", next.reasoningStyle)
            .putString("providerId", next.providerId)
            .putString("baseUrl", next.baseUrl)
            .putString("apiKey", next.apiKey)
            .putString("model", next.model)
            .putBoolean("thinking", next.thinking)
            .putString("reasonEffort", next.reasonEffort)
            .putString("reasonFormat", next.reasonFormat)
            .putBoolean("searchOn", next.searchOn)
            .putString("searchEngine", next.searchEngine)
            .putString("searchKey", next.searchKey)
            .putString("searchBaseUrl", next.searchBaseUrl)
            .putBoolean("toolCalls", next.toolCalls)
            .putBoolean("memoryOn", next.memoryOn)
            .putBoolean("memoryInject", next.memoryInject)
            .putString("systemPrompt", next.systemPrompt)
            .putFloat("temperature", next.temperature)
            .putString("imageQuality", next.imageQuality)
            .putBoolean("streamOutput", next.streamOutput)
            .putBoolean("autoFallback", next.autoFallback)
            .putString("fbProviderId", next.fbProviderId)
            .putString("fbBaseUrl", next.fbBaseUrl)
            .putString("fbApiKey", next.fbApiKey)
            .putString("fbModel", next.fbModel)
            .putString("providerKeys", Json.encodeToString(next.providerKeys))
            .putString("profiles", Json.encodeToString(next.profiles))
            .apply()
        _state.value = next
    }
}
