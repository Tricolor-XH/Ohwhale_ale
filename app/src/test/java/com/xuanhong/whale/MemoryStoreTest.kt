package com.xuanhong.whale

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.xuanhong.whale.data.MemoryStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** 记忆文件本身的读写行为 */
@RunWith(RobolectricTestRunner::class)
class MemoryStoreTest {

    private lateinit var ctx: Context

    @Before
    fun setUp() {
        ctx = ApplicationProvider.getApplicationContext()
        MemoryStore.clear(ctx)
    }

    @Test
    fun `empty by default`() {
        assertEquals("", MemoryStore.read(ctx))
    }

    @Test
    fun `write then read back`() {
        MemoryStore.write(ctx, "用户叫轩鸿")
        assertEquals("用户叫轩鸿", MemoryStore.read(ctx))
    }

    @Test
    fun `append keeps existing lines`() {
        MemoryStore.write(ctx, "第一行")
        MemoryStore.append(ctx, "第二行")
        val text = MemoryStore.read(ctx)
        assertTrue(text.contains("第一行"))
        assertTrue(text.contains("第二行"))
        // 追加不能把旧内容顶掉
        assertTrue(text.indexOf("第一行") < text.indexOf("第二行"))
    }

    @Test
    fun `write replaces everything`() {
        MemoryStore.write(ctx, "旧内容")
        MemoryStore.write(ctx, "新内容")
        assertEquals("新内容", MemoryStore.read(ctx))
    }

    @Test
    fun `clear empties it`() {
        MemoryStore.write(ctx, "x")
        MemoryStore.clear(ctx)
        assertEquals("", MemoryStore.read(ctx))
    }

    @Test
    fun `content is capped at max chars`() {
        MemoryStore.write(ctx, "a".repeat(MemoryStore.MAX_CHARS + 500))
        assertEquals(MemoryStore.MAX_CHARS, MemoryStore.read(ctx).length)
    }

    @Test
    fun `append is also capped`() {
        MemoryStore.write(ctx, "a".repeat(MemoryStore.MAX_CHARS - 10))
        MemoryStore.append(ctx, "b".repeat(100))
        assertEquals(MemoryStore.MAX_CHARS, MemoryStore.read(ctx).length)
    }
}
