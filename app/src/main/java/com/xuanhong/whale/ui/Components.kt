package com.xuanhong.whale.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun CircleIconButton(
    onClick: () -> Unit,
    size: Dp = 40.dp,
    content: @Composable () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    Box(
        Modifier
            .size(size)
            .clip(CircleShape)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { content() }
}

/** 「深度思考」「智能搜索」这类胶囊开关 */
@Composable
fun PillChip(
    label: String,
    active: Boolean,
    onClick: () -> Unit,
    icon: @Composable (Color) -> Unit,
    skin: Skin,
    enabled: Boolean = true,
) {
    val fg = when {
        !enabled -> skin.faint
        active -> skin.accent
        else -> skin.chipText
    }
    val bg = if (active) skin.accentSoft else skin.chipBg
    val borderColor = if (active) skin.accent.copy(alpha = 0.35f) else skin.chipBorder
    val interaction = remember { MutableInteractionSource() }

    Row(
        Modifier
            .then(
                if (skin.style == com.xuanhong.whale.data.ThemeStyle.GEMINI && !active)
                    Modifier.shadow(2.dp, RoundedCornerShape(skin.chipRadius), clip = false)
                else Modifier
            )
            .clip(RoundedCornerShape(skin.chipRadius))
            .background(bg)
            .then(if (borderColor.alpha > 0f) Modifier.border(0.8.dp, borderColor, RoundedCornerShape(skin.chipRadius)) else Modifier)
            .clickable(
                enabled = enabled,
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        icon(fg)
        Text(label, color = fg, fontSize = 13.sp)
    }
}

/** 只有图标的迷你开关，用于输入框底部工具栏 */
@Composable
fun MiniToggle(
    active: Boolean,
    skin: Skin,
    onClick: () -> Unit,
    icon: @Composable (Color) -> Unit,
) {
    Box(
        Modifier
            .size(30.dp)
            .clip(RoundedCornerShape(9.dp))
            .background(if (active) skin.accentSoft else Color.Transparent)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        icon(if (active) skin.accent else skin.faint)
    }
}

/** 平铺的方形图标按钮（消息下方操作） */
@Composable
fun GhostIconButton(onClick: () -> Unit, content: @Composable () -> Unit) {
    Box(
        Modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(6.dp),
    ) { content() }
}

@Composable
fun HairLine(color: Color) {
    Box(
        Modifier
            .background(color)
            .size(width = 0.dp, height = 1.dp)
    )
}
