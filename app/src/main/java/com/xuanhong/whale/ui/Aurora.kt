package com.xuanhong.whale.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private const val TWO_PI = (2.0 * PI).toFloat()

/** 在皮肤色板里循环取色；按色相插值，避免 RGB 直混在绿→紫之间发灰 */
private fun ramp(palette: List<Color>, t: Float): Color {
    if (palette.size == 1) return palette[0]
    val wrapped = ((t % 1f) + 1f) % 1f
    val pos = wrapped * palette.size
    val i = pos.toInt() % palette.size
    val f = pos - pos.toInt()
    return hueLerp(palette[i], palette[(i + 1) % palette.size], f)
}

private fun rgbToHsv(c: Color): Triple<Float, Float, Float> {
    val r = c.red
    val g = c.green
    val b = c.blue
    val max = maxOf(r, g, b)
    val min = minOf(r, g, b)
    val d = max - min
    var h = when {
        d == 0f -> 0f
        max == r -> 60f * (((g - b) / d) % 6f)
        max == g -> 60f * (((b - r) / d) + 2f)
        else -> 60f * (((r - g) / d) + 4f)
    }
    if (h < 0f) h += 360f
    val s = if (max == 0f) 0f else d / max
    return Triple(h, s, max)
}

/** 走色相环上的最短弧，饱和度与明度同步过渡 */
private fun hueLerp(a: Color, b: Color, f: Float): Color {
    val (h1, s1, v1) = rgbToHsv(a)
    val (h2, s2, v2) = rgbToHsv(b)
    var dh = h2 - h1
    if (dh > 180f) dh -= 360f
    if (dh < -180f) dh += 360f
    val h = ((h1 + dh * f) % 360f + 360f) % 360f
    return Color.hsv(h, s1 + (s2 - s1) * f, v1 + (v2 - v1) * f)
}

/**
 * 背景极光。两种用法：
 *  - active = false：新对话首页，一团柔和光晕在中下方缓慢呼吸
 *  - active = true ：进入对话后，几团彩色光边漂边变色，形成虚化的 RGB 流动
 *
 * 动画只在 Canvas 的绘制阶段取值，不进入组合阶段，
 * 所以每帧只重绘这一层，不会让上面的消息列表跟着重组。
 */
@Composable
fun AuroraBackground(
    skin: Skin,
    active: Boolean,
    modifier: Modifier = Modifier,
) {
    val palette = skin.aurora.ifEmpty { listOf(skin.accent) }

    val transition = rememberInfiniteTransition(label = "aurora")
    val phase = transition.animateFloat(
        initialValue = 0f,
        targetValue = TWO_PI,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = if (active) 16_000 else 28_000,
                easing = LinearEasing,
            ),
            repeatMode = RepeatMode.Restart,
        ),
        label = "phase",
    )

    val baseAlpha = if (skin.dark) 0.26f else 0.34f

    Canvas(modifier) {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas
        val p = phase.value
        val turn = p / TWO_PI

        if (!active) {
            // 首页：一大团光晕，从蓝紫缓慢过渡到青色再回来
            val c = ramp(palette, turn * 0.4f)
            val r = w * 0.98f
            val cx = w * (0.50f + 0.055f * sin(p))
            val cy = h * (0.60f + 0.035f * cos(p * 0.8f))
            val a = baseAlpha * (0.82f + 0.18f * sin(p * 1.6f))
            drawCircle(
                brush = Brush.radialGradient(
                    colorStops = arrayOf(
                        0f to c.copy(alpha = a),
                        0.45f to c.copy(alpha = a * 0.45f),
                        1f to Color.Transparent,
                    ),
                    center = Offset(cx, cy),
                    radius = r,
                ),
                radius = r,
                center = Offset(cx, cy),
            )
            // 顶部再铺一层很淡的冷色，避免上半屏发空
            val cool = ramp(palette, turn * 0.4f + 0.55f)
            val r2 = w * 0.85f
            val c2 = Offset(w * (0.22f + 0.08f * cos(p * 1.1f)), h * 0.08f)
            drawCircle(
                brush = Brush.radialGradient(
                    colorStops = arrayOf(
                        0f to cool.copy(alpha = a * 0.55f),
                        1f to Color.Transparent,
                    ),
                    center = c2,
                    radius = r2,
                ),
                radius = r2,
                center = c2,
            )
            return@Canvas
        }

        // 对话中：先在顶部铺一层整体染色（颜色自己会变），再叠四团光
        // 光团从上往下依次减弱，形成「顶部浓、往下渐白」的层次
        val top = ramp(palette, turn * 0.5f)
        drawRect(
            brush = Brush.verticalGradient(
                colorStops = arrayOf(
                    0f to top.copy(alpha = (baseAlpha * 1.15f).coerceAtMost(0.46f)),
                    0.42f to top.copy(alpha = (baseAlpha * 0.35f).coerceAtMost(0.16f)),
                    0.75f to Color.Transparent,
                ),
            )
        )

        val weights = floatArrayOf(0.85f, 0.55f, 0.32f, 0.18f)
        repeat(4) { i ->
            val t = turn + i * 0.26f
            val c = ramp(palette, t * (0.55f + 0.09f * i))
            val cx = w * (0.50f + 0.40f * sin(t * 1.13f + i * 1.9f))
            val cy = h * (-0.02f + i * 0.21f + 0.08f * cos(t * 0.87f + i * 1.4f))
            val r = w * (0.95f - i * 0.12f + 0.14f * sin(t * 0.9f + i * 2.1f))
            val a = (baseAlpha * weights[i] * (0.85f + 0.25f * sin(t * 1.5f + i)))
                .coerceIn(0.02f, 0.48f)
            drawCircle(
                brush = Brush.radialGradient(
                    colorStops = arrayOf(
                        0f to c.copy(alpha = a),
                        0.5f to c.copy(alpha = a * 0.40f),
                        1f to Color.Transparent,
                    ),
                    center = Offset(cx, cy),
                    radius = r,
                ),
                radius = r,
                center = Offset(cx, cy),
            )
        }
    }
}
