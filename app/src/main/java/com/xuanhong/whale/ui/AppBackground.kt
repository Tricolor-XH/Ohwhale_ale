package com.xuanhong.whale.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.graphics.SurfaceTexture
import android.media.MediaPlayer
import android.os.Build
import android.view.Surface
import android.view.TextureView
import android.widget.ImageView
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import com.xuanhong.whale.data.BackgroundAssets
import com.xuanhong.whale.data.BackgroundStyle
import java.io.File

/**
 * 自定义界面背景。
 *
 * 静态图按目标尺寸降采样解码，GIF 交给 AnimatedImageDrawable 自己播，
 * 视频用 TextureView 循环播放并静音。三种都只占一个实例，
 * 所以不存在「每条消息一个解码器」的问题。
 *
 * 图上永远压一层半透明遮罩，强度可调 —— 不然深色照片上黑字直接消失。
 */
@Composable
fun AppBackground(
    style: BackgroundStyle,
    skin: Skin,
    modifier: Modifier = Modifier,
    /** 预览用：视频只取首帧，不真的播 */
    still: Boolean = false,
) {
    if (!style.hasImage) return
    val ctx = LocalContext.current
    val file = remember(style.image) { BackgroundAssets.file(ctx, style.image) } ?: return

    Box(modifier.fillMaxSize()) {
        key(file.path) {
            when {
                BackgroundAssets.isVideo(file.name) ->
                    if (still) VideoStillLayer(file, style.scale) else VideoLayer(file)
                BackgroundAssets.isAnimated(file.name) && !still -> GifLayer(file, style.scale)
                else -> ImageLayer(file, style.scale)
            }
        }

        if (style.dim > 0.01f) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(skin.bgColor.copy(alpha = style.dim.coerceIn(0f, 0.85f)))
            )
        }
    }
}

/** 视频首帧，用于预览和小窗 */
@Composable
private fun VideoStillLayer(file: File, scale: String) {
    val bitmap = remember(file.path, file.lastModified()) {
        runCatching {
            val r = android.media.MediaMetadataRetriever()
            try {
                r.setDataSource(file.absolutePath)
                r.getFrameAtTime(0)
            } finally {
                runCatching { r.release() }
            }
        }.getOrNull()
    }
    if (bitmap == null) {
        Box(Modifier.fillMaxSize())
        return
    }
    Image(
        bitmap = bitmap.asImageBitmap(),
        contentDescription = null,
        contentScale = if (scale == "fit") ContentScale.Fit else ContentScale.Crop,
        modifier = Modifier.fillMaxSize(),
    )
}

/** 按最长边降采样，避免 4000px 的照片直接吃满内存 */
private fun decodeBounded(file: File, maxSide: Int = 1600): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.path, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

    var sample = 1
    while (maxOf(bounds.outWidth, bounds.outHeight) / sample > maxSide) {
        sample *= 2
    }
    val opts = BitmapFactory.Options().apply {
        inSampleSize = sample
        inPreferredConfig = Bitmap.Config.RGB_565
    }
    return runCatching { BitmapFactory.decodeFile(file.path, opts) }.getOrNull()
}

@Composable
private fun ImageLayer(file: File, scale: String) {
    val bitmap = remember(file.path, file.lastModified()) { decodeBounded(file) }
    if (bitmap == null) {
        Box(Modifier.fillMaxSize())
        return
    }
    Image(
        bitmap = bitmap.asImageBitmap(),
        contentDescription = null,
        contentScale = if (scale == "fit") ContentScale.Fit else ContentScale.Crop,
        modifier = Modifier.fillMaxSize(),
    )
}

@Composable
private fun GifLayer(file: File, scale: String) {
    // AnimatedImageDrawable 要 API 28，低版本退回首帧
    if (Build.VERSION.SDK_INT < 28) {
        ImageLayer(file, scale)
        return
    }
    AndroidView(
        modifier = Modifier.fillMaxSize(),
        factory = { c ->
            ImageView(c).apply {
                scaleType = if (scale == "fit") {
                    ImageView.ScaleType.FIT_CENTER
                } else {
                    ImageView.ScaleType.CENTER_CROP
                }
                setBackgroundColor(android.graphics.Color.TRANSPARENT)
            }
        },
        update = { iv ->
            if (iv.drawable == null) {
                runCatching {
                    val src = android.graphics.ImageDecoder.createSource(file)
                    val d = android.graphics.ImageDecoder.decodeDrawable(src)
                    iv.setImageDrawable(d)
                    (d as? android.graphics.drawable.AnimatedImageDrawable)?.apply {
                        repeatCount = android.graphics.drawable.AnimatedImageDrawable.REPEAT_INFINITE
                        start()
                    }
                }
            }
        },
        onRelease = { iv ->
            (iv.drawable as? android.graphics.drawable.AnimatedImageDrawable)?.stop()
            iv.setImageDrawable(null)
        },
    )
}

@Composable
private fun VideoLayer(file: File) {
    val player = remember(file.path) { MediaPlayer() }
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle

    // 切到后台就暂停，回来再续上，不然视频一直在解码耗电
    androidx.compose.runtime.DisposableEffect(player) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            when (event) {
                androidx.lifecycle.Lifecycle.Event.ON_STOP ->
                    runCatching { if (player.isPlaying) player.pause() }
                androidx.lifecycle.Lifecycle.Event.ON_START ->
                    runCatching { if (!player.isPlaying) player.start() }
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            runCatching { player.release() }
        }
    }

    AndroidView(
        modifier = Modifier.fillMaxSize(),
        factory = { c ->
            val view = TextureView(c)
            view.surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                override fun onSurfaceTextureAvailable(st: SurfaceTexture, w: Int, h: Int) {
                    runCatching {
                        player.setSurface(Surface(st))
                        player.isLooping = true
                        player.setVolume(0f, 0f)
                        player.setDataSource(file.absolutePath)
                        player.setOnPreparedListener { mp ->
                            mp.start()
                            cropToFill(view, mp.videoWidth, mp.videoHeight)
                        }
                        player.setOnVideoSizeChangedListener { mp, vw, vh ->
                            cropToFill(view, vw, vh)
                        }
                        player.prepareAsync()
                    }
                }

                override fun onSurfaceTextureSizeChanged(st: SurfaceTexture, w: Int, h: Int) {
                    cropToFill(view, player.videoWidth, player.videoHeight)
                }

                override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean {
                    // surface 没了就断开，player 本身交给 DisposableEffect 释放
                    runCatching { player.setSurface(null) }
                    return true
                }

                override fun onSurfaceTextureUpdated(st: SurfaceTexture) = Unit
            }
            view
        },
    )
}

/** 把视频画面按「铺满裁切」的方式塞进视图，相当于 centerCrop */
private fun cropToFill(view: TextureView, videoW: Int, videoH: Int) {
    if (videoW <= 0 || videoH <= 0) return
    val vw = view.width.toFloat()
    val vh = view.height.toFloat()
    if (vw <= 0f || vh <= 0f) return

    val scale = maxOf(vw / videoW, vh / videoH)
    val dx = (vw - videoW * scale) / 2f
    val dy = (vh - videoH * scale) / 2f
    val matrix = Matrix().apply {
        setScale(scale, scale)
        postTranslate(dx, dy)
    }
    view.setTransform(matrix)
}
