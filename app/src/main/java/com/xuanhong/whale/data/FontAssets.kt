package com.xuanhong.whale.data

import android.content.Context
import android.net.Uri
import android.webkit.MimeTypeMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * 导入的字体文件。ttf / otf 复制进私有目录，渲染时交给 Typeface 加载。
 */
object FontAssets {

    const val MAX_BYTES = 32L * 1024 * 1024

    fun dir(ctx: Context): File = File(ctx.filesDir, "fonts").apply { mkdirs() }

    fun file(ctx: Context, name: String): File? {
        if (name.isBlank()) return null
        if (name.contains('/') || name.contains('\\')) return null
        val f = File(dir(ctx), name)
        return if (f.exists() && f.length() > 32) f else null
    }

    suspend fun import(ctx: Context, uri: Uri): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val mime = ctx.contentResolver.getType(uri).orEmpty()
            val ext = when {
                mime.contains("otf") -> "otf"
                mime.contains("ttf") -> "ttf"
                mime.contains("ttc") -> "ttc"
                else -> guessExt(uri.toString())
            }
            if (ext !in listOf("ttf", "otf", "ttc")) {
                error("只支持 ttf / otf 字体文件")
            }
            val name = "font_${System.currentTimeMillis()}.$ext"
            val target = File(dir(ctx), name)
            ctx.contentResolver.openInputStream(uri)?.use { input ->
                target.outputStream().use { out -> input.copyTo(out, 64 * 1024) }
            } ?: error("读不到这个文件")

            if (target.length() > MAX_BYTES) {
                target.delete()
                error("字体文件超过 32MB")
            }

            // 留一份就够，换字体时清掉旧的
            dir(ctx).listFiles()?.forEach { if (it.name != name) runCatching { it.delete() } }
            name
        }
    }

    private fun guessExt(s: String): String {
        val low = s.lowercase()
        return when {
            low.contains(".otf") -> "otf"
            low.contains(".ttc") -> "ttc"
            else -> "ttf"
        }
    }

    fun delete(ctx: Context, name: String) {
        file(ctx, name)?.let { runCatching { it.delete() } }
    }

    fun clear(ctx: Context) {
        dir(ctx).listFiles()?.forEach { runCatching { it.delete() } }
    }
}
