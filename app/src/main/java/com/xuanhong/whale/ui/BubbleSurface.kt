package com.xuanhong.whale.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.xuanhong.whale.data.BackgroundAssets
import com.xuanhong.whale.data.BubbleStyle
import java.io.File
import kotlin.math.max
import kotlin.math.min

/**
 * 用户气泡的外壳。有贴图就画图，没有就退回皮肤纯色。
 *
 * 为什么用 drawBehind 而不是塞一个背景 Image：
 * 气泡尺寸由文字撑开（wrap content），放在里面的 Image 拿不到父容器的最终尺寸，
 * fillMaxSize 会退化成 0。drawBehind 能直接读到这一层的实际大小，画得准。
 *
 * 三种铺法对应不同素材：
 *  - cover 铺满裁切，照片类
 *  - tile  小图重复，纹理类
 *  - nine  九宫格，边角不变形，边框类
 */
@Composable
fun BubbleSurface(
    style: BubbleStyle,
    skin: Skin,
    shape: Shape,
    modifier: Modifier = Modifier,
    /** 没有贴图时用什么底色。用户气泡是主色，助手气泡用卡片色 */
    fallback: Color = skin.userBubble,
    content: @Composable BoxScope.() -> Unit,
) {
    val ctx = LocalContext.current
    val file = remember(style.image) {
        if (style.image.isBlank()) {
            null
        } else {
            BackgroundAssets.file(ctx, style.image, BackgroundAssets.KIND_BUBBLE)
        }
    }
    val bitmap = remember(file?.path, file?.lastModified()) {
        file?.let { decodeSmall(it) }?.asImageBitmap()
    }

    val dim = style.dim.coerceIn(0f, 0.7f)

    Box(
        modifier
            .clip(shape)
            .then(if (bitmap == null) Modifier.background(fallback) else Modifier)
            .then(
                if (bitmap != null) {
                    Modifier.drawBehind {
                        when (style.scale) {
                            "tile" -> drawTiled(bitmap)
                            "nine" -> drawNine(bitmap)
                            else -> drawCover(bitmap)
                        }
                        if (dim > 0.01f) {
                            drawRect(Color.Black.copy(alpha = dim))
                        }
                    }
                } else {
                    Modifier
                }
            )
    ) {
        content()
    }
}

/** 气泡小，720 够用，再大只是白占内存 */
private fun decodeSmall(file: File, maxSide: Int = 720): Bitmap? {
    if (BackgroundAssets.isVideo(file.name)) {
        return runCatching {
            val r = android.media.MediaMetadataRetriever()
            try {
                r.setDataSource(file.absolutePath)
                r.getFrameAtTime(0)
            } finally {
                runCatching { r.release() }
            }
        }.getOrNull()
    }

    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.path, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

    var sample = 1
    while (maxOf(bounds.outWidth, bounds.outHeight) / sample > maxSide) {
        sample *= 2
    }
    return runCatching {
        BitmapFactory.decodeFile(
            file.path,
            BitmapFactory.Options().apply { inSampleSize = sample }
        )
    }.getOrNull()
}

/** 按「填满且保持比例」缩放，多出来的部分被外层 clip 裁掉 */
private fun DrawScope.drawCover(img: ImageBitmap) {
    val iw = img.width.toFloat()
    val ih = img.height.toFloat()
    if (iw <= 0f || ih <= 0f) return
    val scale = max(size.width / iw, size.height / ih)
    val dw = iw * scale
    val dh = ih * scale
    drawImage(
        image = img,
        dstOffset = IntOffset(((size.width - dw) / 2f).toInt(), ((size.height - dh) / 2f).toInt()),
        dstSize = IntSize(dw.toInt().coerceAtLeast(1), dh.toInt().coerceAtLeast(1)),
    )
}

private fun DrawScope.drawTiled(img: ImageBitmap) {
    val w = img.width.toFloat()
    val h = img.height.toFloat()
    if (w <= 0f || h <= 0f) return
    var y = 0f
    while (y < size.height) {
        var x = 0f
        while (x < size.width) {
            drawImage(img, topLeft = Offset(x, y))
            x += w
        }
        y += h
    }
}

/**
 * 自己切九宫格。Android 的 .9.png 要在编译期标注，
 * 这里对普通图片做同样的切分：四角原尺寸，四边单向拉伸，中心双向拉伸。
 */
private fun DrawScope.drawNine(img: ImageBitmap) {
    val sw = img.width.toFloat()
    val sh = img.height.toFloat()
    val dw = size.width
    val dh = size.height
    if (sw <= 0f || sh <= 0f || dw <= 0f || dh <= 0f) return

    // 切边最多取三分之一，气泡很小时也不能切出负尺寸
    val p = min(min(28.dp.toPx(), min(sw, sh) / 3f), min(dw, dh) / 3f)
    if (p < 1f) {
        drawCover(img)
        return
    }

    val sx = floatArrayOf(0f, p, sw - p, sw)
    val sy = floatArrayOf(0f, p, sh - p, sh)
    val dx = floatArrayOf(0f, p, dw - p, dw)
    val dy = floatArrayOf(0f, p, dh - p, dh)

    for (j in 0..2) {
        for (i in 0..2) {
            val srcW = (sx[i + 1] - sx[i]).toInt()
            val srcH = (sy[j + 1] - sy[j]).toInt()
            val dstW = (dx[i + 1] - dx[i]).toInt()
            val dstH = (dy[j + 1] - dy[j]).toInt()
            if (srcW <= 0 || srcH <= 0 || dstW <= 0 || dstH <= 0) continue
            drawImage(
                image = img,
                srcOffset = IntOffset(sx[i].toInt(), sy[j].toInt()),
                srcSize = IntSize(srcW, srcH),
                dstOffset = IntOffset(dx[i].toInt(), dy[j].toInt()),
                dstSize = IntSize(dstW, dstH),
            )
        }
    }
}
