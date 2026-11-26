package com.xuanhong.whale.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * 鲸鱼标记。沿用 adaptive icon 的路径，108×108 坐标系。
 */
@Composable
fun WhaleMark(
    modifier: Modifier = Modifier,
    size: Dp = 96.dp,
    color: Color = Color(0xFF4D6BFE),
    eyeColor: Color = Color.White,
) {
    Canvas(modifier.size(size)) {
        val s = this.size.minDimension / 108f
        fun x(v: Float) = v * s
        fun y(v: Float) = v * s

        // 身体
        val body = Path().apply {
            moveTo(x(20f), y(62f))
            cubicTo(x(20f), y(47f), x(33f), y(36f), x(50f), y(36f))
            cubicTo(x(63f), y(36f), x(73f), y(41f), x(79f), y(49f))
            cubicTo(x(83f), y(54f), x(83f), y(61f), x(78f), y(63f))
            cubicTo(x(74f), y(65f), x(68f), y(65f), x(62f), y(65f))
            lineTo(x(29f), y(65f))
            cubicTo(x(24f), y(65f), x(20f), y(64f), x(20f), y(62f))
            close()
        }
        drawPath(body, color)

        // 尾鳍
        val tail = Path().apply {
            moveTo(x(76f), y(50f))
            cubicTo(x(83f), y(43f), x(93f), y(40f), x(99f), y(43f))
            cubicTo(x(101f), y(44f), x(101f), y(47f), x(99f), y(49f))
            cubicTo(x(94f), y(55f), x(87f), y(58f), x(81f), y(57f))
            close()
        }
        drawPath(tail, color)

        // 眼
        drawCircle(eyeColor, radius = 3.4f * s, center = Offset(x(33f), y(51f)))
    }
}

/** 通用 24×24 画笔 */
@Composable
private fun MiniCanvas(size: Dp, draw: androidx.compose.ui.graphics.drawscope.DrawScope.(Float) -> Unit) {
    Canvas(Modifier.size(size)) {
        val u = this.size.minDimension / 24f
        draw(u)
    }
}

/**
 * 界面内使用的鲸鱼插画（与启动图标同一张低多边形原画，透明底）。
 * 原图 640×365，按宽度给定尺寸。
 */
@Composable
fun WhaleArt(width: Dp, modifier: Modifier = Modifier) {
    androidx.compose.foundation.Image(
        painter = androidx.compose.ui.res.painterResource(id = com.xuanhong.whale.R.drawable.whale_art),
        contentDescription = null,
        modifier = modifier.size(width = width, height = width * 365f / 640f),
    )
}

/** Gemini 四角星 */
@Composable
fun SparkleIcon(tint: Color, size: Dp = 18.dp, filled: Boolean = true) {
    MiniCanvas(size) { u ->
        val p = Path().apply {
            moveTo(12f * u, 1.6f * u)
            cubicTo(12.8f * u, 7.4f * u, 16.6f * u, 11.2f * u, 22.4f * u, 12f * u)
            cubicTo(16.6f * u, 12.8f * u, 12.8f * u, 16.6f * u, 12f * u, 22.4f * u)
            cubicTo(11.2f * u, 16.6f * u, 7.4f * u, 12.8f * u, 1.6f * u, 12f * u)
            cubicTo(7.4f * u, 11.2f * u, 11.2f * u, 7.4f * u, 12f * u, 1.6f * u)
            close()
        }
        drawPath(p, tint)
    }
}

/** 深度思考：原子/轨道 */
@Composable
fun ThinkIcon(tint: Color, size: Dp = 16.dp) {
    MiniCanvas(size) { u ->
        val sw = 1.7f * u
        drawCircle(tint, radius = 2.4f * u, center = Offset(12f * u, 12f * u))
        drawOval(
            color = tint,
            topLeft = Offset(3.2f * u, 7.6f * u),
            size = Size(17.6f * u, 8.8f * u),
            style = Stroke(width = sw, cap = StrokeCap.Round)
        )
        drawOval(
            color = tint,
            topLeft = Offset(7.6f * u, 3.2f * u),
            size = Size(8.8f * u, 17.6f * u),
            style = Stroke(width = sw, cap = StrokeCap.Round)
        )
    }
}

/** 智能搜索：地球 */
@Composable
fun GlobeIcon(tint: Color, size: Dp = 16.dp) {
    MiniCanvas(size) { u ->
        val sw = 1.6f * u
        drawCircle(tint, radius = 8.4f * u, center = Offset(12f * u, 12f * u), style = Stroke(sw))
        drawOval(
            color = tint,
            topLeft = Offset(8.2f * u, 3.6f * u),
            size = Size(7.6f * u, 16.8f * u),
            style = Stroke(sw)
        )
        drawLine(tint, Offset(3.6f * u, 12f * u), Offset(20.4f * u, 12f * u), strokeWidth = sw)
        drawLine(tint, Offset(4.6f * u, 7.4f * u), Offset(19.4f * u, 7.4f * u), strokeWidth = sw)
        drawLine(tint, Offset(4.6f * u, 16.6f * u), Offset(19.4f * u, 16.6f * u), strokeWidth = sw)
    }
}

/** 停止生成 */
@Composable
fun StopIcon(tint: Color, size: Dp = 18.dp) {
    MiniCanvas(size) { u ->
        drawRoundRect(
            color = tint,
            topLeft = Offset(6f * u, 6f * u),
            size = Size(12f * u, 12f * u),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(2.4f * u)
        )
    }
}

/** 复制 */
@Composable
fun CopyIcon(tint: Color, size: Dp = 16.dp) {
    MiniCanvas(size) { u ->
        val sw = 1.6f * u
        drawRoundRect(
            color = tint,
            topLeft = Offset(3.4f * u, 7.4f * u),
            size = Size(10.4f * u, 12.6f * u),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(2.6f * u),
            style = Stroke(sw)
        )
        drawRoundRect(
            color = tint,
            topLeft = Offset(9.4f * u, 3.2f * u),
            size = Size(10.8f * u, 12.6f * u),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(2.6f * u),
            style = Stroke(sw)
        )
    }
}

/** 静音（顶部喇叭划斜线） */
@Composable
fun MuteIcon(tint: Color, size: Dp = 22.dp) {
    MiniCanvas(size) { u ->
        val sw = 1.7f * u
        val p = Path().apply {
            moveTo(4f * u, 9.4f * u)
            lineTo(7.2f * u, 9.4f * u)
            lineTo(11.4f * u, 5.4f * u)
            lineTo(11.4f * u, 18.6f * u)
            lineTo(7.2f * u, 14.6f * u)
            lineTo(4f * u, 14.6f * u)
            close()
        }
        drawPath(p, tint)
        drawLine(tint, Offset(15f * u, 9.2f * u), Offset(20.2f * u, 14.4f * u), strokeWidth = sw, cap = StrokeCap.Round)
        drawLine(tint, Offset(20.2f * u, 9.2f * u), Offset(15f * u, 14.4f * u), strokeWidth = sw, cap = StrokeCap.Round)
    }
}

/** 语音 */
@Composable
fun MicIcon(tint: Color, size: Dp = 22.dp) {
    MiniCanvas(size) { u ->
        val sw = 1.7f * u
        drawRoundRect(
            color = tint,
            topLeft = Offset(9f * u, 3f * u),
            size = Size(6f * u, 10.4f * u),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(3f * u),
            style = Stroke(sw)
        )
        val arc = Path().apply {
            moveTo(5.4f * u, 11.2f * u)
            cubicTo(5.4f * u, 16f * u, 18.6f * u, 16f * u, 18.6f * u, 11.2f * u)
        }
        drawPath(arc, tint, style = Stroke(sw, cap = StrokeCap.Round))
        drawLine(tint, Offset(12f * u, 16.4f * u), Offset(12f * u, 20.2f * u), strokeWidth = sw, cap = StrokeCap.Round)
    }
}

/** 简单的三点加载动画 */
@Composable
fun DotsLoading(tint: Color, size: Dp = 16.dp) {
    val t = rememberInfiniteTransition(label = "dots")
    val p by t.animateFloat(
        initialValue = 0f,
        targetValue = 3f,
        animationSpec = infiniteRepeatable(
            animation = tween(1100, easing = LinearEasing),
        ),
        label = "p"
    )
    MiniCanvas(size) { u ->
        repeat(3) { i ->
            val phase = ((p - i * 0.33f) % 1f + 1f) % 1f
            val scale = 0.55f + 0.45f * kotlin.math.abs(kotlin.math.sin(phase * Math.PI).toFloat())
            drawCircle(
                color = tint.copy(alpha = 0.35f + 0.65f * scale),
                radius = 1.7f * u * scale,
                center = Offset((6f + i * 6f) * u, 12f * u)
            )
        }
    }
}
