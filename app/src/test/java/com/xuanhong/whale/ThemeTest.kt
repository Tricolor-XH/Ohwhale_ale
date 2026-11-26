package com.xuanhong.whale

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.xuanhong.whale.data.ThemeStyle
import com.xuanhong.whale.ui.skinOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 四套皮肤的可读性底线：不能出现白底白字、深底深字 */
class ThemeTest {

    private val styles = listOf(ThemeStyle.DEEPSEEK, ThemeStyle.GEMINI)

    private fun contrast(a: Color, b: Color): Float {
        val la = a.luminance()
        val lb = b.luminance()
        val hi = maxOf(la, lb)
        val lo = minOf(la, lb)
        return (hi + 0.05f) / (lo + 0.05f)
    }

    /**
     * 阈值是「防灾难」而不是严格的 WCAG AA：
     * 官方 DeepSeek 蓝 #4D6BFE 配白字算下来 4.4:1，次级灰字 3.4:1，
     * 都属于品牌配色上的有意取舍，这里只保证不会出现看不清的程度。
     */
    @Test
    fun `light skins are dark on light`() {
        styles.forEach { style ->
            val s = skinOf(style, dark = false)
            assertEquals("$style 应该标记为浅色", false, s.dark)
            assertTrue("$style 正文对比度不足：${contrast(s.text, s.bgColor)}", contrast(s.text, s.bgColor) > 7f)
            assertTrue("$style 次级文字对比度不足", contrast(s.sub, s.bgColor) > 3f)
        }
    }

    @Test
    fun `dark skins are light on dark`() {
        styles.forEach { style ->
            val s = skinOf(style, dark = true)
            assertEquals("$style 应该标记为深色", true, s.dark)
            assertTrue("$style 深色背景不够暗", s.bgColor.luminance() < 0.05f)
            assertTrue("$style 正文对比度不足：${contrast(s.text, s.bgColor)}", contrast(s.text, s.bgColor) > 7f)
            assertTrue("$style 次级文字对比度不足", contrast(s.sub, s.bgColor) > 3.5f)
            // 输入框提示字最容易翻车，单独卡一道
            assertTrue("$style 输入提示对比度不足", contrast(s.inputHint, s.inputBg) > 2.5f)
        }
    }

    @Test
    fun `bubble text stays readable`() {
        styles.forEach { style ->
            listOf(false, true).forEach { dark ->
                val s = skinOf(style, dark)
                assertTrue(
                    "$style dark=$dark 气泡文字对比度不足",
                    contrast(s.userText, s.userBubble) > 4f,
                )
            }
        }
    }

    @Test
    fun `danger color differs between modes`() {
        styles.forEach { style ->
            val light = skinOf(style, dark = false)
            val dark = skinOf(style, dark = true)
            // 同一个红在深色底上会显得脏，必须提亮
            assertTrue("$style 危险色没有为深色模式提亮", dark.danger.luminance() > light.danger.luminance())
        }
    }

    @Test
    fun `aurora palette is usable`() {
        styles.forEach { style ->
            listOf(false, true).forEach { dark ->
                val s = skinOf(style, dark)
                assertTrue("$style dark=$dark 缺少极光色板", s.aurora.size >= 2)
            }
        }
    }
}
