package com.xuanhong.whale

import com.xuanhong.whale.ui.renderSvgToBitmap
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** SVG 代码块能不能真的画出来 */
@RunWith(RobolectricTestRunner::class)
class SvgRenderTest {

    @Test
    fun `valid svg renders at its declared size`() {
        val svg = """
            <svg xmlns="http://www.w3.org/2000/svg" width="200" height="120">
              <rect width="200" height="120" fill="#ff8800"/>
              <circle cx="100" cy="60" r="40" fill="#ffffff"/>
            </svg>
        """.trimIndent()

        val bmp = renderSvgToBitmap(svg)
        assertNotNull("合法 SVG 应该能画出来", bmp)
        assertEquals(200, bmp!!.width)
        assertEquals(120, bmp.height)
    }

    @Test
    fun `missing width falls back to viewBox`() {
        val svg = """
            <svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 300 150">
              <rect width="300" height="150" fill="#3366ff"/>
            </svg>
        """.trimIndent()

        val bmp = renderSvgToBitmap(svg)
        assertNotNull(bmp)
        assertEquals(300, bmp!!.width)
        assertEquals(150, bmp.height)
    }

    @Test
    fun `oversize svg is capped to max width`() {
        val svg = """
            <svg xmlns="http://www.w3.org/2000/svg" width="4000" height="2000">
              <rect width="4000" height="2000" fill="#00aa66"/>
            </svg>
        """.trimIndent()

        val bmp = renderSvgToBitmap(svg, maxWidth = 1400)
        assertNotNull(bmp)
        assertTrue("超宽图必须被压到上限内", bmp!!.width <= 1400)
        // 比例要保持
        assertEquals(700, bmp.height)
    }

    @Test
    fun `broken markup returns null instead of throwing`() {
        assertNull(renderSvgToBitmap("<svg><rect"))
    }

    @Test
    fun `plain text is not a svg`() {
        assertNull(renderSvgToBitmap("这不是 SVG"))
    }
}
