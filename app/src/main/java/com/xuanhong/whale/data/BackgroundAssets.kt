package com.xuanhong.whale.data

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.webkit.MimeTypeMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * 背景素材的管理，界面背景和气泡贴图共用一套逻辑，只是目录不同。
 * 选中的文件会复制进应用私有目录 —— 相册给的 URI 权限重启后可能就失效了。
 */
object BackgroundAssets {

    const val MAX_BYTES = 24L * 1024 * 1024

    const val KIND_BG = "bg"
    const val KIND_BUBBLE = "bubble"
    const val KIND_ASSISTANT = "assistant"

    private fun folderName(kind: String) =
        if (kind == KIND_BUBBLE || kind == KIND_ASSISTANT) "bubbles" else "backgrounds"

    private fun prefixOf(kind: String) = when (kind) {
        KIND_BUBBLE -> "bubble_"
        KIND_ASSISTANT -> "assistant_"
        else -> "bg_"
    }

    fun dir(ctx: Context, kind: String = KIND_BG): File =
        File(ctx.filesDir, folderName(kind)).apply { mkdirs() }

    fun file(ctx: Context, name: String, kind: String = KIND_BG): File? {
        if (name.isBlank()) return null
        // 只接受自己目录里的纯文件名，挡掉 ../ 之类的路径穿越
        if (name.contains('/') || name.contains('\\')) return null
        val f = File(dir(ctx, kind), name)
        return if (f.exists() && f.length() > 0) f else null
    }

    fun isVideo(name: String): Boolean {
        val n = name.lowercase()
        return n.endsWith(".mp4") || n.endsWith(".webm") || n.endsWith(".mkv") || n.endsWith(".mov")
    }

    fun isAnimated(name: String): Boolean = name.lowercase().endsWith(".gif")

    /** 复制素材进来，返回新文件名 */
    suspend fun import(
        ctx: Context,
        uri: Uri,
        kind: String = KIND_BG,
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val mime = ctx.contentResolver.getType(uri).orEmpty()
            val ext = MimeTypeMap.getSingleton().getExtensionFromMimeType(mime)
                ?: guessExt(uri.toString())
            val prefix = prefixOf(kind)
            val name = "$prefix${System.currentTimeMillis()}.$ext"
            val target = File(dir(ctx, kind), name)

            ctx.contentResolver.openInputStream(uri)?.use { input ->
                target.outputStream().use { out -> input.copyTo(out, 64 * 1024) }
            } ?: error("读不到这个文件，换一个试试")

            if (target.length() <= 0L) {
                target.delete()
                error("这个文件是空的")
            }
            if (target.length() > MAX_BYTES) {
                target.delete()
                error("文件超过 24MB，换小一点的")
            }

            // 同一个目录下可能存着用户气泡和助手气泡两张图，
            // 只清掉同前缀的旧文件，别把另一张也删了
            dir(ctx, kind).listFiles()?.forEach {
                if (it.name != name && it.name.startsWith(prefix)) runCatching { it.delete() }
            }
            name
        }
    }

    /** 裁剪后的位图直接落盘，统一存 JPEG */
    suspend fun saveBitmap(
        ctx: Context,
        bmp: Bitmap,
        kind: String = KIND_BG,
        quality: Int = 92,
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val prefix = prefixOf(kind)
            val name = "$prefix${System.currentTimeMillis()}.jpg"
            val target = File(dir(ctx, kind), name)
            target.outputStream().use { out ->
                if (!bmp.compress(Bitmap.CompressFormat.JPEG, quality, out)) {
                    error("图片保存失败")
                }
            }
            if (target.length() <= 0L) {
                target.delete()
                error("图片保存失败")
            }
            dir(ctx, kind).listFiles()?.forEach {
                if (it.name != name && it.name.startsWith(prefix)) runCatching { it.delete() }
            }
            name
        }
    }

    private fun guessExt(s: String): String {
        val low = s.lowercase()
        return when {
            low.contains(".mp4") -> "mp4"
            low.contains(".webm") -> "webm"
            low.contains(".gif") -> "gif"
            low.contains(".png") -> "png"
            low.contains(".webp") -> "webp"
            else -> "jpg"
        }
    }

    fun delete(ctx: Context, name: String, kind: String = KIND_BG) {
        file(ctx, name, kind)?.let { runCatching { it.delete() } }
    }

    fun clear(ctx: Context, kind: String = KIND_BG) {
        dir(ctx, kind).listFiles()?.forEach { runCatching { it.delete() } }
    }
}
