package com.xuanhong.whale

import com.xuanhong.whale.ui.Block
import com.xuanhong.whale.ui.splitBlocks
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 表格解析。之前客户端把 | 表格当普通段落渲染，
 * 用户看到的是满屏竖线和减号，这里盯住解析结果。
 */
class MarkdownTableTest {

    @Test
    fun `standard pipe table becomes a table block`() {
        val md = """
            | 途径 | 目标 |
            | --- | --- |
            | 糖酵解 | 分解葡萄糖 |
            | 糖异生 | 从非糖合成葡萄糖 |
        """.trimIndent()

        val t = splitBlocks(md).filterIsInstance<Block.Table>().single()
        assertEquals(listOf("途径", "目标"), t.header)
        assertEquals(2, t.rows.size)
        assertEquals(listOf("糖酵解", "分解葡萄糖"), t.rows[0])
        assertEquals(listOf("糖异生", "从非糖合成葡萄糖"), t.rows[1])
    }

    @Test
    fun `alignment colons in separator are accepted`() {
        val md = """
            | a | b | c |
            |:--|:-:|--:|
            | 1 | 2 | 3 |
        """.trimIndent()

        val t = splitBlocks(md).filterIsInstance<Block.Table>().single()
        assertEquals(3, t.header.size)
        assertEquals(listOf("1", "2", "3"), t.rows.single())
    }

    @Test
    fun `pipes without separator stay as plain text`() {
        val md = """
            | 这不是表格
            | 只是普通文本
        """.trimIndent()

        val blocks = splitBlocks(md)
        assertTrue("不该被识别成表格", blocks.none { it is Block.Table })
    }

    @Test
    fun `ragged rows do not crash`() {
        val md = """
            | a | b | c |
            |---|---|---|
            | 只有一格 |
            | 1 | 2 |
        """.trimIndent()

        val t = splitBlocks(md).filterIsInstance<Block.Table>().single()
        assertEquals(3, t.header.size)
        assertEquals(2, t.rows.size)
        // 缺的格子留空，渲染层用 getOrNull 兜住
        assertEquals(1, t.rows[0].size)
    }

    @Test
    fun `table between paragraphs is separated correctly`() {
        val md = """
            上面一段话。

            | x | y |
            |---|---|
            | 1 | 2 |

            下面一段话。
        """.trimIndent()

        val blocks = splitBlocks(md)
        val types = blocks.map { it::class.simpleName }
        assertTrue("表格前面应该是段落", types.indexOf("Para") < types.indexOf("Table"))
        assertTrue("表格后面还应该有段落", types.lastIndexOf("Para") > types.indexOf("Table"))
    }
}
