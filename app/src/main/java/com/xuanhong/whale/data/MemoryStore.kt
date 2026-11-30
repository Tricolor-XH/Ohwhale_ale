package com.xuanhong.whale.data

import android.content.Context
import java.io.File

/**
 * 长期记忆。就是一个纯文本文件，模型通过 memory 工具读写，没有向量库那套东西。
 *
 * 为什么用 txt：可读、可手改、坏了不会连带整个数据库，
 * 而且注入 prompt 时只需要原样拼一段文本。
 *
 * 并发：设置页可能正在保存，模型那头同时在 append。所有读写都串行化，
 * 写入先落临时文件再 rename，避免写到一半被打断把整份记忆清空。
 */
object MemoryStore {

    private const val FILE_NAME = "memory.txt"

    /** 上限 6000 字。超了会被截断 —— 记忆是每轮都要塞进 prompt 的，不能无限长 */
    const val MAX_CHARS = 6000

    private val lock = Any()

    private fun file(ctx: Context): File {
        val dir = File(ctx.filesDir, "memory").apply { mkdirs() }
        return File(dir, FILE_NAME)
    }

    fun read(ctx: Context): String = synchronized(lock) {
        val f = file(ctx)
        if (!f.exists()) return@synchronized ""
        runCatching { f.readText() }.getOrElse {
            // 别把「读失败」伪装成「空记忆」，否则模型会直接 write 把原内容盖掉
            "（记忆文件读取失败，可能已损坏：${it.message}）"
        }
    }

    fun write(ctx: Context, text: String): Result<Unit> = synchronized(lock) {
        runCatching {
            atomicWrite(file(ctx), text.trim().take(MAX_CHARS))
        }
    }

    fun append(ctx: Context, text: String): Result<Unit> = synchronized(lock) {
        runCatching {
            val cur = read(ctx)
            val next = if (cur.isBlank()) text.trim() else cur.trimEnd() + "\n" + text.trim()
            atomicWrite(file(ctx), next.take(MAX_CHARS))
        }
    }

    fun clear(ctx: Context) {
        synchronized(lock) {
            runCatching { file(ctx).delete() }
        }
    }

    /** 先写 .tmp 再 rename，同目录 rename 是原子的，断电也不会留下半份文件 */
    private fun atomicWrite(target: File, text: String) {
        val tmp = File(target.parentFile, "${target.name}.tmp")
        tmp.writeText(text)
        if (!tmp.renameTo(target)) {
            // 个别文件系统不允许覆盖式 rename，退化成直接写
            target.writeText(text)
            runCatching { tmp.delete() }
        }
    }
}
