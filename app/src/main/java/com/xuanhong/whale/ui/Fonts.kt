package com.xuanhong.whale.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import com.xuanhong.whale.data.FontAssets
import com.xuanhong.whale.data.FontPref

/**
 * 把偏好解析成 FontFamily。
 * 导入的字体文件解析失败时退回系统默认，不让整个界面变成方块。
 */
@Composable
fun rememberMessageFont(pref: FontPref): FontFamily {
    val ctx = LocalContext.current
    return remember(pref.family, pref.customFile) {
        if (pref.family == "custom") {
            val f = FontAssets.file(ctx, pref.customFile)
            if (f == null) {
                FontFamily.SansSerif
            } else {
                runCatching {
                    FontFamily(
                        androidx.compose.ui.text.font.Font(
                            file = f,
                            weight = FontWeight.Normal,
                            style = FontStyle.Normal,
                        )
                    )
                }.getOrDefault(FontFamily.SansSerif)
            }
        } else {
            when (pref.family) {
                "serif" -> FontFamily.Serif
                "mono" -> FontFamily.Monospace
                "cursive" -> FontFamily.Cursive
                else -> FontFamily.SansSerif
            }
        }
    }
}

/** 正文基础字号 15sp，按缩放系数换算 */
fun messageFontSize(pref: FontPref, base: Int = 15): Int =
    (base * pref.scale).toInt().coerceIn(11, 26)
