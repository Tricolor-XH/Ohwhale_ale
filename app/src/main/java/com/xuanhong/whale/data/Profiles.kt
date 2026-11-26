package com.xuanhong.whale.data

import kotlinx.serialization.Serializable

/**
 * 每个服务商各自独立的一份配置：端点、Key、我加过的模型、上次选中的模型。
 * 切换服务商时整份恢复，互不覆盖。
 */
@Serializable
data class ProviderProfile(
    val id: String,
    val name: String,
    val baseUrl: String = "",
    val apiKey: String = "",
    val models: List<String> = emptyList(),
    val lastModel: String = "",
    /** 用户自建的服务商（可增删改名） */
    val custom: Boolean = false,
) {
    fun displayModels(): List<String> =
        models.filter { it.isNotBlank() }.ifEmpty {
            Presets.byIdOrGeneric(id).models.filter { it.isNotBlank() }
        }
}

/** 新建一个空白自定义服务商 */
fun newCustomProfile(index: Int): ProviderProfile = ProviderProfile(
    id = "custom_" + System.currentTimeMillis().toString(36) + index,
    name = "自定义 $index",
    baseUrl = "",
    apiKey = "",
    models = emptyList(),
    lastModel = "",
    custom = true,
)

/** 首次启动时用内置预设生成一份档案 */
fun defaultProfiles(): List<ProviderProfile> = Presets.providers.map { p ->
    ProviderProfile(
        id = p.id,
        name = p.name,
        baseUrl = p.baseUrl,
        apiKey = "",
        models = p.models.filter { it.isNotBlank() },
        lastModel = p.models.firstOrNull().orEmpty(),
    )
}

/**
 * 把当前激活字段（baseUrl / apiKey / model）写回它所属服务商的档案。
 * 用于「切走之前先存好」以及编辑后的即时同步。
 */
fun Settings.withActiveProfile(): Settings {
    val current = profiles.firstOrNull { it.id == providerId }
    val merged = ProviderProfile(
        id = providerId,
        name = current?.name ?: Presets.byIdOrGeneric(providerId).name,
        baseUrl = baseUrl,
        apiKey = apiKey,
        models = current?.models ?: Presets.byIdOrGeneric(providerId).models.filter { it.isNotBlank() },
        lastModel = model,
    )
    return copy(
        profiles = if (profiles.any { it.id == providerId }) {
            profiles.map { if (it.id == providerId) merged else it }
        } else {
            profiles + merged
        }
    )
}

/** 从档案恢复到激活字段 */
fun Settings.activateProfile(targetId: String): Settings {
    val saved = withActiveProfile()
    val target = saved.profiles.firstOrNull { it.id == targetId }
    val preset = Presets.byIdOrGeneric(targetId)
    return saved.copy(
        providerId = targetId,
        baseUrl = target?.baseUrl?.ifBlank { preset.baseUrl } ?: preset.baseUrl,
        apiKey = target?.apiKey.orEmpty(),
        model = target?.lastModel?.ifBlank { target.displayModels().firstOrNull() }
            ?: preset.models.firstOrNull().orEmpty(),
    )
}
