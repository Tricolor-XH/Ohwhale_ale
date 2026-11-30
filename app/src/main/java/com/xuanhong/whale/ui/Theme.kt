package com.xuanhong.whale.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import com.xuanhong.whale.data.BackgroundStyle
import com.xuanhong.whale.data.ThemeStyle

/**
 * 四套皮肤：两品牌 × 明暗。
 *  - DEEPSEEK：纯色底、官方蓝 #4D6BFE、细描边胶囊、方块感克制的极简风
 *  - GEMINI  ：柔和底、蓝紫粉渐变标题、大圆角、灰底输入栏、卡片带柔光
 *
 * [aurora] 是背景动效用的基色表，放在皮肤里免得动效组件里再判断品牌。
 */
data class Skin(
    val style: ThemeStyle,
    val dark: Boolean,
    val bgColor: Color,
    val bgBrush: Brush,
    val text: Color,
    val sub: Color,
    val faint: Color,
    val accent: Color,
    val accentSoft: Color,
    val titleBrush: Brush?,
    val userBubble: Color,
    val userText: Color,
    val inputBg: Color,
    val inputBorder: Color,
    val inputHint: Color,
    val chipBg: Color,
    val chipBorder: Color,
    val chipText: Color,
    val divider: Color,
    val codeBg: Color,
    val sheetBg: Color,
    /** 错误提示色，暗色下要提亮才看得清 */
    val danger: Color,
    /** 危险操作按钮的浅底 */
    val dangerSoft: Color,
    val bubbleRadius: Dp,
    val inputRadius: Dp,
    val chipRadius: Dp,
    val cardRadius: Dp,
    val hpad: Dp,
    val aurora: List<Color>,
)

private val DeepSeekLight = Skin(
    style = ThemeStyle.DEEPSEEK,
    dark = false,
    bgColor = Color(0xFFFFFFFF),
    bgBrush = Brush.verticalGradient(listOf(Color(0xFFFFFFFF), Color(0xFFFFFFFF))),
    text = Color(0xFF1B1B1F),
    sub = Color(0xFF8B8B92),
    faint = Color(0xFFB9B9C0),
    accent = Color(0xFF4D6BFE),
    accentSoft = Color(0xFFEDF1FF),
    titleBrush = null,
    userBubble = Color(0xFF4D6BFE),
    userText = Color(0xFFFFFFFF),
    inputBg = Color(0xFFF2F3F6),
    inputBorder = Color(0xFFE2E4E9),
    inputHint = Color(0xFF9C9CA6),
    chipBg = Color(0xFFF7F8FA),
    chipBorder = Color(0xFFE7E8EC),
    chipText = Color(0xFF4B5162),
    divider = Color(0xFFF0F1F4),
    codeBg = Color(0xFFF6F7F9),
    sheetBg = Color(0xFFFFFFFF),
    danger = Color(0xFFD93025),
    dangerSoft = Color(0xFFFFF1F1),
    bubbleRadius = 18.dp,
    inputRadius = 26.dp,
    chipRadius = 22.dp,
    cardRadius = 16.dp,
    hpad = 18.dp,
    aurora = listOf(Color(0xFF5B7BFF), Color(0xFF5EC8F5), Color(0xFFA78BFA)),
)

private val DeepSeekDark = DeepSeekLight.copy(
    dark = true,
    bgColor = Color(0xFF121317),
    bgBrush = Brush.verticalGradient(listOf(Color(0xFF0F1014), Color(0xFF17191F))),
    text = Color(0xFFE9EAEE),
    sub = Color(0xFF9B9DA6),
    faint = Color(0xFF6A6C74),
    // 暗底上把品牌蓝提亮一档，否则小字看不住
    accent = Color(0xFF7B90FF),
    accentSoft = Color(0xFF1F2540),
    userBubble = Color(0xFF3D55D6),
    userText = Color(0xFFFFFFFF),
    inputBg = Color(0xFF1D1F25),
    inputBorder = Color(0xFF2B2E36),
    inputHint = Color(0xFF71737C),
    chipBg = Color(0xFF1E2026),
    chipBorder = Color(0xFF2B2E36),
    chipText = Color(0xFFC6C8D0),
    divider = Color(0xFF23252B),
    codeBg = Color(0xFF1A1C21),
    sheetBg = Color(0xFF17191E),
    danger = Color(0xFFFF7A75),
    dangerSoft = Color(0xFF3A1E1E),
    aurora = listOf(Color(0xFF4D6BFE), Color(0xFF22D3EE), Color(0xFF8B5CF6)),
)

private val GeminiLight = Skin(
    style = ThemeStyle.GEMINI,
    dark = false,
    bgColor = Color(0xFFFDFCFF),
    bgBrush = Brush.verticalGradient(
        colorStops = arrayOf(
            0.00f to Color(0xFFFFFFFF),
            0.42f to Color(0xFFFAF7FF),
            0.72f to Color(0xFFF4F7FF),
            1.00f to Color(0xFFEEF2FE),
        )
    ),
    text = Color(0xFF1F1F1F),
    sub = Color(0xFF5F6368),
    faint = Color(0xFF9AA0A6),
    accent = Color(0xFF4285F4),
    accentSoft = Color(0xFFE8F0FE),
    titleBrush = Brush.linearGradient(
        colors = listOf(Color(0xFF4285F4), Color(0xFF9B72CB), Color(0xFFD96570)),
        start = Offset(0f, 0f),
        end = Offset(700f, 300f),
    ),
    userBubble = Color(0xFFE9EEF8),
    userText = Color(0xFF1B1B1B),
    inputBg = Color(0xFFE6EBF4),
    inputBorder = Color(0x00000000),
    inputHint = Color(0xFF7F858E),
    chipBg = Color(0xFFFFFFFF),
    chipBorder = Color(0x00000000),
    chipText = Color(0xFF3C4043),
    divider = Color(0xFFEDEFF3),
    codeBg = Color(0xFFF4F6FA),
    sheetBg = Color(0xFFFDFCFF),
    danger = Color(0xFFD93025),
    dangerSoft = Color(0xFFFFF1F1),
    bubbleRadius = 22.dp,
    inputRadius = 30.dp,
    chipRadius = 18.dp,
    cardRadius = 24.dp,
    hpad = 16.dp,
    aurora = listOf(Color(0xFF4285F4), Color(0xFF34A853), Color(0xFF9B72CB), Color(0xFFF2A0B5)),
)

private val GeminiDark = GeminiLight.copy(
    dark = true,
    bgColor = Color(0xFF131416),
    bgBrush = Brush.verticalGradient(listOf(Color(0xFF101113), Color(0xFF17181C))),
    text = Color(0xFFE4E5E8),
    sub = Color(0xFFA0A4AA),
    faint = Color(0xFF6E7278),
    accent = Color(0xFF8FB4FF),
    accentSoft = Color(0xFF1E2734),
    titleBrush = Brush.linearGradient(
        colors = listOf(Color(0xFF8FB4FF), Color(0xFFC5A9F5), Color(0xFFF0A0AC)),
        start = Offset(0f, 0f),
        end = Offset(700f, 300f),
    ),
    userBubble = Color(0xFF2B3038),
    userText = Color(0xFFE9EBEF),
    inputBg = Color(0xFF1E2025),
    inputHint = Color(0xFF86898F),
    chipBg = Color(0xFF24262B),
    chipText = Color(0xFFCBD0D6),
    divider = Color(0xFF24262B),
    codeBg = Color(0xFF1B1D22),
    sheetBg = Color(0xFF17191D),
    danger = Color(0xFFFF7A75),
    dangerSoft = Color(0xFF3A1E1E),
    aurora = listOf(Color(0xFF6BA4FF), Color(0xFF4ADE80), Color(0xFFB79BF0), Color(0xFFF0A0B0)),
)

val LocalSkin = staticCompositionLocalOf { DeepSeekLight }

fun skinOf(style: ThemeStyle, dark: Boolean = false): Skin = when {
    style == ThemeStyle.GEMINI && dark -> GeminiDark
    style == ThemeStyle.GEMINI -> GeminiLight
    dark -> DeepSeekDark
    else -> DeepSeekLight
}

/** 标题文字样式：Gemini 用渐变刷，DeepSeek 用纯色 */
@Composable
fun titleStyle(size: Int = 30, weight: FontWeight = FontWeight.Bold): TextStyle {
    val skin = LocalSkin.current
    return if (skin.titleBrush != null) {
        TextStyle(brush = skin.titleBrush, fontSize = size.sp, fontWeight = weight, lineHeight = (size * 1.3).sp)
    } else {
        TextStyle(color = skin.text, fontSize = size.sp, fontWeight = weight, lineHeight = (size * 1.3).sp)
    }
}

/** 深色主题下状态栏/导航栏图标要转成浅色，否则黑字落在深色底上看不见 */
@Composable
private fun SystemBars(dark: Boolean) {
    val view = LocalView.current
    if (view.isInEditMode) return
    SideEffect {
        val window = view.context.findActivity()?.window ?: return@SideEffect
        WindowCompat.getInsetsController(window, view).apply {
            isAppearanceLightStatusBars = !dark
            isAppearanceLightNavigationBars = !dark
        }
    }
}

private fun Context.findActivity(): Activity? {
    var c: Context = this
    while (c is ContextWrapper) {
        if (c is Activity) return c
        c = c.baseContext
    }
    return null
}

@Composable
fun WhaleTheme(
    style: ThemeStyle,
    dark: Boolean = false,
    background: BackgroundStyle = BackgroundStyle.DEFAULT,
    content: @Composable () -> Unit,
) {
    val skin = skinOf(style, dark)
    val scheme = if (dark) {
        darkColorScheme(
            primary = skin.accent,
            onPrimary = Color(0xFF101114),
            background = skin.bgColor,
            onBackground = skin.text,
            surface = skin.bgColor,
            onSurface = skin.text,
            surfaceVariant = skin.chipBg,
            onSurfaceVariant = skin.sub,
            outline = skin.inputBorder,
        )
    } else {
        lightColorScheme(
            primary = skin.accent,
            onPrimary = Color.White,
            background = skin.bgColor,
            onBackground = skin.text,
            surface = skin.bgColor,
            onSurface = skin.text,
            surfaceVariant = skin.chipBg,
            onSurfaceVariant = skin.sub,
            outline = skin.inputBorder,
        )
    }

    SystemBars(dark)

    // 长按选中的高亮和两个手柄也跟随皮肤，否则深色模式下默认紫色很跳
    val selectionColors = TextSelectionColors(
        handleColor = skin.accent,
        backgroundColor = skin.accent.copy(alpha = 0.26f),
    )

    CompositionLocalProvider(
        LocalSkin provides skin,
        LocalTextSelectionColors provides selectionColors,
    ) {
        MaterialTheme(
            colorScheme = scheme,
            typography = Typography(),
        ) {
            // 纯色模式直接换掉皮肤渐变，选了色就按色来，没选就还是皮肤底色
            val solid = if (background.mode == "solid") {
                parseHexColor(background.solidColor, skin.bgColor)
            } else {
                null
            }

            Box(
                Modifier
                    .fillMaxSize()
                    .then(
                        if (solid != null) {
                            Modifier.background(solid)
                        } else {
                            Modifier.background(skin.bgBrush)
                        }
                    )
            ) {
                // 全应用范围的背景铺在这里，压在内容下面。
                // 只在聊天页生效的那种交给 ChatScreen 自己画。
                if (background.hasImage && background.scope == "all") {
                    AppBackground(background, skin)
                }
                content()
            }
        }
    }
}
