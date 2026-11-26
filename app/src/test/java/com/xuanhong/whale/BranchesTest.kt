package com.xuanhong.whale

import com.xuanhong.whale.data.Branches
import com.xuanhong.whale.data.Conversation
import com.xuanhong.whale.data.Msg
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 分支算法是纯 Kotlin，直接用 JUnit 跑，不需要 Robolectric */
class BranchesTest {

    private fun linear(): Conversation {
        val u1 = Msg(id = "u1", role = "user", content = "q1")
        val a1 = Msg(id = "a1", role = "assistant", content = "a1")
        val u2 = Msg(id = "u2", role = "user", content = "q2")
        val a2 = Msg(id = "a2", role = "assistant", content = "a2")
        return Conversation(id = "c", messages = listOf(u1, a1, u2, a2))
    }

    @Test
    fun `old linear data migrates to single branch`() {
        val c = Branches.normalize(linear())
        assertEquals("u1", c.rootId)
        assertEquals(listOf("u1", "a1", "u2", "a2"), Branches.path(c).map { it.id })
        assertEquals(null, c.messages.first().parentId)
        assertEquals("a1", c.messages.first().selectedChildId)
        // 已经补过的再跑一次不应改变任何东西
        assertEquals(c, Branches.normalize(c))
    }

    @Test
    fun `append keeps old branch and points to the new one`() {
        val c = Branches.normalize(linear())
        // 在 u2 下面重新生成一个回答
        val a2b = Msg(id = "a2b", role = "assistant", content = "a2b")
        val out = Branches.append(c, "u2", listOf(a2b))

        assertEquals(listOf("u1", "a1", "u2", "a2b"), Branches.path(out).map { it.id })
        // 旧回答还在树里
        assertTrue(out.messages.any { it.id == "a2" })
        assertEquals("a2b", out.messages.first { it.id == "u2" }.selectedChildId)
    }

    @Test
    fun `select switches back to the old branch`() {
        val c = Branches.normalize(linear())
        val branched = Branches.append(c, "u2", listOf(Msg(id = "a2b", role = "assistant", content = "new")))

        val back = Branches.select(branched, "a2")
        assertEquals(listOf("u1", "a1", "u2", "a2"), Branches.path(back).map { it.id })

        val again = Branches.select(back, "a2b")
        assertEquals(listOf("u1", "a1", "u2", "a2b"), Branches.path(again).map { it.id })
    }

    @Test
    fun `select refuses nodes whose parent is not on the path`() {
        val c = Branches.normalize(linear())
        val orphan = Msg(id = "zz", role = "assistant", content = "x", parentId = "ghost")
        val withOrphan = c.copy(messages = c.messages + orphan)
        // 父节点不在树上，切过去没有意义
        assertEquals(withOrphan, Branches.select(withOrphan, "zz"))
    }

    @Test
    fun `versions reports siblings and current index`() {
        val c = Branches.normalize(linear())
        val branched = Branches.append(c, "u2", listOf(Msg(id = "a2b", role = "assistant", content = "new")))
        val v = Branches.versions(branched)

        assertEquals(listOf("a2", "a2b"), v.getValue("a2").ids)
        assertEquals(0, v.getValue("a2").index)
        assertEquals(1, v.getValue("a2b").index)
        assertEquals(2, v.getValue("a2b").size)
        // 只有一条消息的组不算多版本
        assertEquals(false, v.getValue("u1").hasMultiple)
    }

    @Test
    fun `editing the first question replaces the root`() {
        val c = Branches.normalize(linear())
        val u1b = Msg(id = "u1b", role = "user", content = "q1 edited")
        val a1b = Msg(id = "a1b", role = "assistant", content = "a1b")
        val out = Branches.append(c, null, listOf(u1b, a1b))

        assertEquals("u1b", out.rootId)
        assertEquals(listOf("u1b", "a1b"), Branches.path(out).map { it.id })
        // 旧根仍在存储里，只是当前不可达
        assertTrue(out.messages.any { it.id == "u1" })
        // 切回旧根应该可行
        val back = Branches.select(out, "u1")
        assertEquals(listOf("u1", "a1", "u2", "a2"), Branches.path(back).map { it.id })
    }

    @Test
    fun `pathTo returns ancestor chain regardless of selection`() {
        val c = Branches.normalize(linear())
        val branched = Branches.append(c, "u2", listOf(Msg(id = "a2b", role = "assistant", content = "new")))
        // 旧分支的祖先链不该被当前选择影响
        assertEquals(
            listOf("u1", "a1", "u2", "a2"),
            Branches.pathTo(branched, "a2").map { it.id },
        )
    }
}
