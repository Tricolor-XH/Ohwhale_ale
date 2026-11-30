package com.xuanhong.whale.ui

import androidx.compose.ui.graphics.Color

/** 解析 #RRGGBB 或 #AARRGGBB，不合法的值退回 fallback */
fun parseHexColor(hex: String, fallback: Color): Color {
    if (hex.isBlank()) return fallback
    return runCatching {
        val h = hex.removePrefix("#")
        when (h.length) {
            6 -> Color(0xFF000000L or h.toLong(16))
            8 -> Color(h.toLong(16))
            else -> fallback
        }
    }.getOrDefault(fallback)
}
