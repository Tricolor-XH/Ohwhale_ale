package com.xuanhong.whale.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * 选图之后的裁剪步骤。
 *
 * 为什么要这一步：直接铺上去等于让程序替你决定露哪一块，照片里的人经常被裁掉。
 * 这里给一个固定比例的框，可以拖动、双指缩放，确认后只保存框里的部分。
 *
 * 比例由调用方给：界面背景按屏幕比例，气泡按 2:1 横条。
 */
@Composable
fun ImageCropper(
    uri: Uri,
    ratio: Float,
    title: String,
    onCancel: () -> Unit,
    onDone: (Bitmap) -> Unit,
) {
    val ctx = LocalContext.current
    val source by produceState<Bitmap?>(null, uri) {
        value = withContext(Dispatchers.IO) { loadForCrop(ctx, uri) }
    }

    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    var canvas by remember { mutableStateOf(Size.Zero) }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color(0xFF0E0F12))
    ) {
        val bmp = source
        if (bmp == null) {
            Text(
                "正在读取图片…",
                color = Color(0xFF9AA0AC),
                fontSize = 13.sp,
                modifier = Modifier.align(Alignment.Center),
            )
        } else {
            val img = remember(bmp) { bmp.asImageBitmap() }

            Canvas(
                Modifier
                    .fillMaxSize()
                    .onSizeChanged { canvas = Size(it.width.toFloat(), it.height.toFloat()) }
                    // key 只绑图片，别把 scale 放进来 —— 一缩放就重启手势，拖到一半会断
                    .pointerInput(bmp) {
                        detectTransformGestures { _, pan, zoom, _ ->
                            val nextScale = (scale * zoom).coerceIn(1f, 6f)
                            val g = cropGeometry(canvas, bmp, ratio, nextScale, offset)
                            val maxX = ((g.drawW - g.cw) / 2f).coerceAtLeast(0f)
                            val maxY = ((g.drawH - g.ch) / 2f).coerceAtLeast(0f)
                            scale = nextScale
                            offset = Offset(
                                (offset.x + pan.x).coerceIn(-maxX, maxX),
                                (offset.y + pan.y).coerceIn(-maxY, maxY),
                            )
                        }
                    }
            ) {
                if (canvas.width <= 0f) return@Canvas
                val g = cropGeometry(size, bmp, ratio, scale, offset)

                clipRect(g.rectL, g.rectT, g.rectL + g.cw, g.rectT + g.ch) {
                    drawImage(
                        image = img,
                        dstOffset = IntOffset(g.drawL.roundToInt(), g.drawT.roundToInt()),
                        dstSize = IntSize(
                            g.drawW.roundToInt().coerceAtLeast(1),
                            g.drawH.roundToInt().coerceAtLeast(1),
                        ),
                    )
                }

                // 框外压暗，四块拼出来
                val mask = Color.Black.copy(alpha = 0.58f)
                drawRect(mask, topLeft = Offset.Zero, size = Size(size.width, g.rectT))
                drawRect(
                    mask,
                    topLeft = Offset(0f, g.rectT + g.ch),
                    size = Size(size.width, (size.height - g.rectT - g.ch).coerceAtLeast(0f)),
                )
                drawRect(mask, topLeft = Offset(0f, g.rectT), size = Size(g.rectL, g.ch))
                drawRect(
                    mask,
                    topLeft = Offset(g.rectL + g.cw, g.rectT),
                    size = Size((size.width - g.rectL - g.cw).coerceAtLeast(0f), g.ch),
                )

                drawRect(
                    color = Color.White.copy(alpha = 0.9f),
                    topLeft = Offset(g.rectL, g.rectT),
                    size = Size(g.cw, g.ch),
                    style = Stroke(width = 1.5.dp.toPx()),
                )
            }
        }

        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "取消",
                    color = Color(0xFF9AA0AC),
                    fontSize = 14.sp,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onCancel)
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                )
                Spacer(Modifier.weight(1f))
                Text(title, color = Color(0xFFE6E8EC), fontSize = 14.sp)
                Spacer(Modifier.weight(1f))
                Text(
                    "完成",
                    color = Color(0xFF7AA2FF),
                    fontSize = 14.sp,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable {
                            val b = source ?: return@clickable
                            if (canvas.width <= 0f) return@clickable
                            onDone(cutBitmap(b, cropGeometry(canvas, b, ratio, scale, offset)))
                        }
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                )
            }

            Spacer(Modifier.weight(1f))

            Text(
                "拖动调整位置，双指缩放",
                color = Color(0xFF8A909C),
                fontSize = 11.5.sp,
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .padding(bottom = 24.dp),
            )
        }
    }
}

/** 裁剪框和图片的几何关系。绘制和导出走同一套计算，保证所见即所得 */
private data class CropGeom(
    val rectL: Float,
    val rectT: Float,
    val cw: Float,
    val ch: Float,
    val drawL: Float,
    val drawT: Float,
    val drawW: Float,
    val drawH: Float,
)

private fun cropGeometry(
    canvas: Size,
    bmp: Bitmap,
    ratio: Float,
    scale: Float,
    offset: Offset,
): CropGeom {
    val iw = bmp.width.toFloat()
    val ih = bmp.height.toFloat()
    if (canvas.width <= 0f || iw <= 0f || ih <= 0f) {
        return CropGeom(0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f)
    }

    // 裁剪框：宽度占九成，高度按比例，但不超过画布的六成
    val cw = canvas.width * 0.9f
    val ch = (cw / ratio).coerceAtMost(canvas.height * 0.62f)
    val rectL = (canvas.width - cw) / 2f
    val rectT = (canvas.height - ch) / 2f

    // 图片先按 cover 铺满裁剪框，再叠加用户缩放
    val base = max(cw / iw, ch / ih)
    val s = base * scale
    val drawW = iw * s
    val drawH = ih * s
    val drawL = canvas.width / 2f - drawW / 2f + offset.x
    val drawT = canvas.height / 2f - drawH / 2f + offset.y

    return CropGeom(rectL, rectT, cw, ch, drawL, drawT, drawW, drawH)
}

private fun cutBitmap(src: Bitmap, g: CropGeom): Bitmap {
    if (g.cw <= 0f || g.drawW <= 0f) return src
    val iw = src.width
    val ih = src.height
    val pxPerSrcX = g.drawW / iw
    val pxPerSrcY = g.drawH / ih

    var x = ((g.rectL - g.drawL) / pxPerSrcX).roundToInt()
    var y = ((g.rectT - g.drawT) / pxPerSrcY).roundToInt()
    var w = (g.cw / pxPerSrcX).roundToInt()
    var h = (g.ch / pxPerSrcY).roundToInt()

    x = x.coerceIn(0, (iw - 1).coerceAtLeast(0))
    y = y.coerceIn(0, (ih - 1).coerceAtLeast(0))
    w = w.coerceIn(1, iw - x)
    h = h.coerceIn(1, ih - y)

    return runCatching { Bitmap.createBitmap(src, x, y, w, h) }.getOrDefault(src)
}

/** 最大边限制在 2400，够清楚又不至于吃爆内存 */
private fun loadForCrop(ctx: Context, uri: Uri, maxSide: Int = 2400): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
    if (bounds.outWidth <= 0) return null

    var sample = 1
    while (maxOf(bounds.outWidth, bounds.outHeight) / sample > maxSide) sample *= 2

    val opts = BitmapFactory.Options().apply { inSampleSize = sample }
    return runCatching {
        ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
    }.getOrNull()
}
