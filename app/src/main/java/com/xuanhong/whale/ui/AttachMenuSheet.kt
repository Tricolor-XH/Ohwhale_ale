package com.xuanhong.whale.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * 点加号后的三个入口。
 * 三个大块比一列小字更容易点中，也和常见的 IM 保持一致。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AttachMenuSheet(
    onDismiss: () -> Unit,
    onCamera: () -> Unit,
    onImage: () -> Unit,
    onFile: () -> Unit,
) {
    val skin = LocalSkin.current

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = skin.sheetBg,
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = skin.hpad)
                .padding(top = 2.dp, bottom = 30.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            AttachTile("拍照", skin, Modifier.weight(1f), onCamera) { c -> CameraGlyph(c, 26.dp) }
            AttachTile("图片", skin, Modifier.weight(1f), onImage) { c -> PhotoGlyph(c, 26.dp) }
            AttachTile("文件", skin, Modifier.weight(1f), onFile) { c -> FileGlyph(c, 26.dp) }
        }
    }
}

@Composable
private fun AttachTile(
    label: String,
    skin: Skin,
    modifier: Modifier,
    onClick: () -> Unit,
    icon: @Composable (Color) -> Unit,
) {
    Column(
        modifier
            .clip(RoundedCornerShape(16.dp))
            .background(skin.chipBg)
            .clickable(onClick = onClick)
            .padding(vertical = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        icon(skin.accent)
        Spacer(Modifier.height(8.dp))
        Text(label, color = skin.text, fontSize = 12.5.sp)
    }
}

@Composable
private fun CameraGlyph(color: Color, size: Dp) {
    Canvas(Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val stroke = Stroke(width = w * 0.075f, cap = StrokeCap.Round, join = StrokeJoin.Round)

        drawRoundRect(
            color = color,
            topLeft = Offset(w * 0.06f, h * 0.30f),
            size = Size(w * 0.88f, h * 0.60f),
            cornerRadius = CornerRadius(w * 0.13f, w * 0.13f),
            style = stroke,
        )
        drawRoundRect(
            color = color,
            topLeft = Offset(w * 0.33f, h * 0.14f),
            size = Size(w * 0.34f, h * 0.16f),
            cornerRadius = CornerRadius(w * 0.05f, w * 0.05f),
            style = stroke,
        )
        drawCircle(
            color = color,
            radius = w * 0.15f,
            center = Offset(w * 0.5f, h * 0.60f),
            style = stroke,
        )
    }
}

@Composable
private fun PhotoGlyph(color: Color, size: Dp) {
    Canvas(Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val stroke = Stroke(width = w * 0.075f, cap = StrokeCap.Round, join = StrokeJoin.Round)

        drawRoundRect(
            color = color,
            topLeft = Offset(w * 0.06f, h * 0.14f),
            size = Size(w * 0.88f, h * 0.72f),
            cornerRadius = CornerRadius(w * 0.13f, w * 0.13f),
            style = stroke,
        )
        drawCircle(
            color = color,
            radius = w * 0.075f,
            center = Offset(w * 0.32f, h * 0.38f),
            style = stroke,
        )
        // 山形
        val path = Path().apply {
            moveTo(w * 0.14f, h * 0.80f)
            lineTo(w * 0.40f, h * 0.52f)
            lineTo(w * 0.58f, h * 0.68f)
            lineTo(w * 0.70f, h * 0.58f)
            lineTo(w * 0.88f, h * 0.80f)
        }
        drawPath(path, color, style = stroke)
    }
}

@Composable
private fun FileGlyph(color: Color, size: Dp) {
    Canvas(Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val stroke = Stroke(width = w * 0.075f, cap = StrokeCap.Round, join = StrokeJoin.Round)

        // 纸页：右边缺一个角
        val path = Path().apply {
            moveTo(w * 0.22f, h * 0.10f)
            lineTo(w * 0.60f, h * 0.10f)
            lineTo(w * 0.80f, h * 0.32f)
            lineTo(w * 0.80f, h * 0.90f)
            lineTo(w * 0.22f, h * 0.90f)
            close()
        }
        drawPath(path, color, style = stroke)
        drawLine(
            color,
            start = Offset(w * 0.60f, h * 0.10f),
            end = Offset(w * 0.60f, h * 0.32f),
            strokeWidth = w * 0.075f,
            cap = StrokeCap.Round,
        )
        drawLine(
            color,
            start = Offset(w * 0.60f, h * 0.32f),
            end = Offset(w * 0.80f, h * 0.32f),
            strokeWidth = w * 0.075f,
            cap = StrokeCap.Round,
        )
    }
}
