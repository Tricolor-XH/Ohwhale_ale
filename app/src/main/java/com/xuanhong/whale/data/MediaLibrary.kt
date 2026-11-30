package com.xuanhong.whale.data

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** 相册里的一条记录 */
data class MediaEntry(
    val uri: Uri,
    val dateAdded: Long,
    val isVideo: Boolean,
)

/**
 * 直接在系统媒体库里列图片和视频，不申请就退出 —— 没权限时上层回退到系统选择器。
 * 缩略图带一层内存缓存，滚回去不会重复解码。
 */
object MediaLibrary {

    // 按字节算缓存，而不是按张数 —— 缩略图尺寸不一样，按张数容易爆内存
    private val cache = object : LruCache<String, ImageBitmap>(40 * 1024 * 1024) {
        override fun sizeOf(key: String, value: ImageBitmap): Int =
            value.width * value.height * 4
    }

    fun requiredPermissions(): Array<String> =
        if (Build.VERSION.SDK_INT >= 33) {
            arrayOf(Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VIDEO)
        } else {
            arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
        }

    fun hasPermission(ctx: Context): Boolean =
        requiredPermissions().all {
            ContextCompat.checkSelfPermission(ctx, it) == PackageManager.PERMISSION_GRANTED
        }

    fun cached(uri: Uri): ImageBitmap? = cache.get(uri.toString())

    /** 最近的图片和视频，按加入时间倒序。1000 条足够翻很久，再往上查询本身也会变慢 */
    suspend fun recent(ctx: Context, limit: Int = 1000): List<MediaEntry> =
        withContext(Dispatchers.IO) {
            val all = ArrayList<MediaEntry>(limit)
            all += query(
                ctx,
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                MediaStore.Images.Media._ID,
                MediaStore.Images.Media.DATE_ADDED,
                limit,
                isVideo = false,
            )
            all += query(
                ctx,
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                MediaStore.Video.Media._ID,
                MediaStore.Video.Media.DATE_ADDED,
                limit,
                isVideo = true,
            )
            all.sortedByDescending { it.dateAdded }.take(limit)
        }

    private fun query(
        ctx: Context,
        collection: Uri,
        idColumn: String,
        dateColumn: String,
        limit: Int,
        isVideo: Boolean,
    ): List<MediaEntry> {
        val out = ArrayList<MediaEntry>()
        runCatching {
            ctx.contentResolver.query(
                collection,
                arrayOf(idColumn, dateColumn),
                null,
                null,
                "$dateColumn DESC",
            )?.use { c ->
                while (c.moveToNext() && out.size < limit) {
                    val id = c.getLong(0)
                    out.add(
                        MediaEntry(
                            uri = ContentUris.withAppendedId(collection, id),
                            dateAdded = c.getLong(1),
                            isVideo = isVideo,
                        )
                    )
                }
            }
        }
        return out
    }

    suspend fun thumb(ctx: Context, uri: Uri, sizePx: Int = 320): ImageBitmap? =
        withContext(Dispatchers.IO) {
            cached(uri)?.let { return@withContext it }

            val bmp = if (Build.VERSION.SDK_INT >= 29) {
                runCatching {
                    ctx.contentResolver.loadThumbnail(uri, android.util.Size(sizePx, sizePx), null)
                }.getOrNull()
            } else {
                // 26~28 没有 loadThumbnail，直接粗采样解码
                runCatching {
                    ctx.contentResolver.openInputStream(uri)?.use { input ->
                        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                        BitmapFactory.decodeStream(input, null, bounds)
                        var sample = 1
                        while (maxOf(bounds.outWidth, bounds.outHeight) / sample > sizePx) sample *= 2
                        ctx.contentResolver.openInputStream(uri)?.use { again ->
                            BitmapFactory.decodeStream(
                                again,
                                null,
                                BitmapFactory.Options().apply { inSampleSize = sample },
                            )
                        }
                    }
                }.getOrNull()
            }

            val result = bmp?.let {
                val ib = it.asImageBitmap()
                cache.put(uri.toString(), ib)
                ib
            }
            result
        }
}
