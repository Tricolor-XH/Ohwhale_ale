package com.xuanhong.whale.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Base64
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.util.zip.ZipInputStream

/**
 * 把用户选中的文件转成可以塞进请求的东西：
 *  - 图片 → 压缩后 base64 data URL
 *  - 文档 → 本地抽取纯文本
 */
object AttachLoader {

    private const val MAX_TEXT_CHARS = 60_000
    private const val MAX_IMAGE_EDGE = 1280
    private const val MAX_RAW_BYTES = 8 * 1024 * 1024
    private const val MAX_ORIGINAL_BYTES = 12 * 1024 * 1024

    /** 服务端明确支持的图片格式 */
    private val PASSTHROUGH_MIME = setOf("image/jpeg", "image/png", "image/gif", "image/webp")

    suspend fun load(
        ctx: Context,
        uri: Uri,
        quality: String = "standard",
    ): Result<Att> = withContext(Dispatchers.IO) {
        runCatching {
            val name = fileName(ctx, uri)
            val mime = ctx.contentResolver.getType(uri).orEmpty()
            val lower = name.lowercase()

            when {
                mime.startsWith("image/") || Regex(".*\\.(jpg|jpeg|png|webp|gif|bmp|heic|heif)$").matches(lower) ->
                    loadImage(ctx, uri, name, quality)

                lower.endsWith(".pdf") ->
                    textAtt(name, mime, pdfText(ctx, uri))

                lower.endsWith(".docx") ->
                    textAtt(name, mime, docxText(ctx, uri))

                lower.endsWith(".doc") || lower.endsWith(".xls") || lower.endsWith(".xlsx") ||
                    lower.endsWith(".ppt") || lower.endsWith(".pptx") ->
                    textAtt(name, mime, "（暂不支持解析 .${lower.substringAfterLast('.')} 格式，请另存为 PDF 或 DOCX）")

                else -> textAtt(name, mime, readText(ctx, uri))
            }
        }
    }

    private fun textAtt(name: String, mime: String, text: String): Att {
        val clean = text.trim().take(MAX_TEXT_CHARS)
        if (clean.isEmpty()) error("没有提取到文字内容")
        return Att(name = name, kind = "text", mime = mime, text = clean, bytes = clean.length)
    }

    private fun fileName(ctx: Context, uri: Uri): String {
        runCatching {
            ctx.contentResolver.query(uri, null, null, null, null)?.use { c ->
                val i = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (i >= 0 && c.moveToFirst()) {
                    val n = c.getString(i)
                    if (!n.isNullOrBlank()) return n
                }
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/') ?: "attachment"
    }

    // ---------------- 图片 ----------------

    private fun loadImage(ctx: Context, uri: Uri, name: String, quality: String): Att {
        // 原图模式：不改分辨率、不重编码，直接透传（限服务端支持的格式）
        if (quality == "original") {
            val raw = runCatching {
                ctx.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            }.getOrNull()
            if (raw != null && raw.size in 1..MAX_ORIGINAL_BYTES) {
                val mime = sniffImageMime(raw) ?: ctx.contentResolver.getType(uri).orEmpty()
                if (mime in PASSTHROUGH_MIME) {
                    val b64 = Base64.encodeToString(raw, Base64.NO_WRAP)
                    return Att(
                        name = name,
                        kind = "image",
                        mime = mime,
                        dataUrl = "data:$mime;base64,$b64",
                        bytes = raw.size,
                    )
                }
            }
            // 格式不支持（如 HEIC）或超出体积上限 → 落到压缩路径
        }

        // eco: 1024/80 · standard: 1600/88 · high: 2048/92
        val targetEdge = when (quality) {
            "eco" -> 1024
            "high" -> 2048
            else -> 1600
        }
        val jpegQuality = when (quality) {
            "eco" -> 80
            "high" -> 92
            else -> 88
        }

        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        ctx.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, opts)
        }
        if (opts.outWidth <= 0 || opts.outHeight <= 0) error("无法读取这张图片")

        var sample = 1
        while (maxOf(opts.outWidth, opts.outHeight) / sample > targetEdge * 2) sample *= 2

        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val bmp = ctx.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, decodeOpts)
        } ?: error("图片解码失败")

        val longest = maxOf(bmp.width, bmp.height)
        val scaled = if (longest > targetEdge) {
            val r = targetEdge.toFloat() / longest
            Bitmap.createScaledBitmap(
                bmp,
                (bmp.width * r).toInt().coerceAtLeast(1),
                (bmp.height * r).toInt().coerceAtLeast(1),
                true,
            )
        } else bmp

        val bos = ByteArrayOutputStream()
        scaled.compress(Bitmap.CompressFormat.JPEG, jpegQuality, bos)
        if (scaled !== bmp) scaled.recycle()
        bmp.recycle()

        val raw = bos.toByteArray()
        if (raw.size > MAX_RAW_BYTES) error("图片压缩后仍然过大")
        val b64 = Base64.encodeToString(raw, Base64.NO_WRAP)

        return Att(
            name = name,
            kind = "image",
            mime = "image/jpeg",
            dataUrl = "data:image/jpeg;base64,$b64",
            bytes = raw.size,
        )
    }

    /** 按文件头判断真实格式，比 mime 字段可靠 */
    private fun sniffImageMime(b: ByteArray): String? {
        if (b.size < 12) return null
        fun u(i: Int) = b[i].toInt() and 0xFF
        return when {
            u(0) == 0xFF && u(1) == 0xD8 && u(2) == 0xFF -> "image/jpeg"
            u(0) == 0x89 && u(1) == 0x50 && u(2) == 0x4E && u(3) == 0x47 -> "image/png"
            u(0) == 0x47 && u(1) == 0x49 && u(2) == 0x46 -> "image/gif"
            u(0) == 0x52 && u(1) == 0x49 && u(2) == 0x46 && u(3) == 0x46 &&
                u(8) == 0x57 && u(9) == 0x45 && u(10) == 0x42 && u(11) == 0x50 -> "image/webp"
            else -> null
        }
    }

    // ---------------- 文档 ----------------

    private fun pdfText(ctx: Context, uri: Uri): String {
        val input = ctx.contentResolver.openInputStream(uri) ?: error("无法打开 PDF")
        input.use {
            PDDocument.load(it).use { doc ->
                if (doc.numberOfPages > 200) error("PDF 页数过多（上限 200 页）")
                return PDFTextStripper().getText(doc)
            }
        }
    }

    private fun docxText(ctx: Context, uri: Uri): String {
        val input = ctx.contentResolver.openInputStream(uri) ?: error("无法打开 DOCX")
        input.use { ins ->
            ZipInputStream(ins).use { zip ->
                var entry = zip.nextEntry
                while (entry != null) {
                    if (entry.name == "word/document.xml") {
                        val xml = zip.readBytes().toString(Charsets.UTF_8)
                        return xml
                            .replace("</w:p>", "\n")
                            .replace(Regex("<w:tab[^>]*/>"), "\t")
                            .replace(Regex("<w:br[^>]*/>"), "\n")
                            .replace(Regex("<[^>]+>"), "")
                            .replace("&amp;", "&")
                            .replace("&lt;", "<")
                            .replace("&gt;", ">")
                            .replace("&quot;", "\"")
                            .replace("&apos;", "'")
                            .replace(Regex("\n{3,}"), "\n\n")
                            .trim()
                    }
                    entry = zip.nextEntry
                }
            }
        }
        error("DOCX 里没有找到正文")
    }

    private fun readText(ctx: Context, uri: Uri): String {
        val input = ctx.contentResolver.openInputStream(uri) ?: error("无法打开文件")
        input.use { ins ->
            val buf = ByteArray(MAX_TEXT_CHARS * 4)
            val n = ins.read(buf)
            if (n <= 0) return ""
            var s = String(buf, 0, n, Charsets.UTF_8)
            if (s.count { it == '\uFFFD' } > s.length / 10) {
                s = String(buf, 0, n, Charsets.ISO_8859_1)
            }
            return s.take(MAX_TEXT_CHARS)
        }
    }
}
