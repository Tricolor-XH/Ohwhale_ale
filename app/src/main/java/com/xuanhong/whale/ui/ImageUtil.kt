package com.xuanhong.whale.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64

/**
 * 解 base64 data URL。
 *
 * 必须带采样：附件动辄几百 KB 到几 MB，全尺寸解码后在列表里滚动几条就 OOM。
 * maxSide 默认 320，够气泡里显示。
 */
fun decodeDataUrl(url: String, maxSide: Int = 320): Bitmap? = runCatching {
    val b64 = url.substringAfter("base64,", "")
    if (b64.isBlank()) return null
    val bytes = Base64.decode(b64, Base64.DEFAULT)

    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

    var sample = 1
    while (maxOf(bounds.outWidth, bounds.outHeight) / sample > maxSide) {
        sample *= 2
    }
    BitmapFactory.decodeByteArray(
        bytes,
        0,
        bytes.size,
        BitmapFactory.Options().apply { inSampleSize = sample },
    )
}.getOrNull()
