package com.xuanhong.whale.data

import kotlinx.serialization.Serializable

val BACKGROUND_SCALES: List<Pair<String, String>> = listOf(
    "cover" to "铺满裁切",
    "fit" to "完整显示",
)

val BACKGROUND_SCOPES: List<Pair<String, String>> = listOf(
    "all" to "整个应用",
    "chat" to "仅聊天页",
)

val BACKGROUND_MODES: List<Triple<String, String, String>> = listOf(
    Triple("aurora", "极光", "皮肤底色加缓慢流动的光"),
    Triple("solid", "纯色", "只有皮肤底色，最安静"),
    Triple("image", "自己的图", "图片、动图或视频"),
)

val FONT_FAMILIES: List<Pair<String, String>> = listOf(
    "sans" to "默认",
    "serif" to "衬线",
    "mono" to "等宽",
    "cursive" to "手写",
)

/**
 * 界面背景。三种模式互斥：极光、纯色、自定义素材。
 * 选了素材就不再叠极光，画面才干净。
 */
@Serializable
data class BackgroundStyle(
    /** aurora / solid / image */
    val mode: String = "aurora",
    /** 素材文件名（位于 filesDir/backgrounds 下），mode=image 时使用 */
    val image: String = "",
    /** 纯色模式下的底色 #RRGGBB，空表示跟随皮肤 */
    val solidColor: String = "",
    /** cover / fit */
    val scale: String = "cover",
    /** 压暗遮罩强度 0 ~ 0.85，保证正文看得清 */
    val dim: Float = 0.30f,
    /** all 全应用 / chat 仅聊天页 */
    val scope: String = "all",
) {
    val hasImage: Boolean get() = mode == "image" && image.isNotBlank()

    companion object {
        val DEFAULT = BackgroundStyle()
    }
}

/** 气泡贴图的铺法 */
val BUBBLE_SCALES: List<Triple<String, String, String>> = listOf(
    Triple("cover", "铺满", "照片类用这个"),
    Triple("tile", "平铺", "小纹理重复"),
    Triple("nine", "九宫格", "边框类不变形"),
)

/**
 * 用户消息气泡的贴图。
 * 气泡宽高随文字变，所以提供三种铺法，不然一张图铺到不同气泡上会各露一块。
 */
@Serializable
data class BubbleStyle(
    /** 素材文件名（位于 filesDir/bubbles 下），空表示用皮肤纯色 */
    val image: String = "",
    /** cover / tile / nine */
    val scale: String = "cover",
    /** 压暗强度 0 ~ 0.7，图太花时调高让字看得清 */
    val dim: Float = 0.18f,
    /** 助手回复也套气泡 */
    val assistantOn: Boolean = false,
    /** 助手气泡的贴图，空则用皮肤色卡片 */
    val assistantImage: String = "",
    val assistantScale: String = "cover",
    val assistantDim: Float = 0.30f,
) {
    val hasImage: Boolean get() = image.isNotBlank()

    val hasAssistantImage: Boolean get() = assistantImage.isNotBlank()

    companion object {
        val DEFAULT = BubbleStyle()
    }
}

/** 纯色模式的色板。跟着明暗走，避免深底配深字 */
val SOLID_SWATCHES_LIGHT: List<String> = listOf(
    "#FFFFFF", "#FDFCFF", "#F7F5F0", "#F2F4F8",
    "#EAF2EE", "#F5EEF8", "#FDEEF0", "#FFF8E6",
)

val SOLID_SWATCHES_DARK: List<String> = listOf(
    "#121317", "#17181C", "#1E2025", "#14181F",
    "#16211C", "#1D1620", "#241A1C", "#1A1A16",
)

/** 深度思考栏的质感 */
val REASONING_STYLES: List<Pair<String, String>> = listOf(
    "solid" to "实心",
    "translucent" to "半透明",
    "glass" to "玻璃",
)

/** 消息正文的字体偏好 */
@Serializable
data class FontPref(
    /** sans / serif / mono / cursive / custom */
    val family: String = "sans",
    /** 导入字体文件时，family 记为 custom，这里存文件名 */
    val customFile: String = "",
    /** 字号缩放 0.85 ~ 1.3 */
    val scale: Float = 1f,
) {
    companion object {
        val DEFAULT = FontPref()
    }
}
