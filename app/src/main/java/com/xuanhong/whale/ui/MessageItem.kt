package com.xuanhong.whale.ui

import android.content.Intent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.border
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xuanhong.whale.data.BubbleStyle
import com.xuanhong.whale.data.FontPref
import com.xuanhong.whale.data.Msg
import com.xuanhong.whale.data.ThemeStyle
import com.xuanhong.whale.data.VersionInfo

@Composable
fun MessageItem(
    msg: Msg,
    skin: Skin,
    version: VersionInfo?,
    isLastUser: Boolean,
    font: FontPref = FontPref.DEFAULT,
    bubble: BubbleStyle = BubbleStyle.DEFAULT,
    reasoningStyle: String = "solid",
    onSwitchVersion: (String) -> Unit,
    onRegenerate: (String) -> Unit,
    onContinue: (String) -> Unit,
    onEdit: (Msg) -> Unit,
) {
    if (msg.role == "user") {
        UserMessage(msg, skin, version, isLastUser, font, bubble, onSwitchVersion, onEdit)
    } else {
        AssistantMessage(
            msg, skin, version, font, bubble, reasoningStyle,
            onSwitchVersion, onRegenerate, onContinue,
        )
    }
}

@Composable
private fun UserMessage(
    msg: Msg,
    skin: Skin,
    version: VersionInfo?,
    isLastUser: Boolean,
    font: FontPref,
    bubble: BubbleStyle,
    onSwitchVersion: (String) -> Unit,
    onEdit: (Msg) -> Unit,
) {
    val family = rememberMessageFont(font)
    val size = messageFontSize(font)
    Column(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.End,
    ) {
        BubbleSurface(
            style = bubble,
            skin = skin,
            shape = RoundedCornerShape(
                topStart = skin.bubbleRadius,
                topEnd = skin.bubbleRadius,
                bottomEnd = if (skin.style == ThemeStyle.GEMINI) skin.bubbleRadius else 6.dp,
                bottomStart = skin.bubbleRadius,
            ),
            modifier = Modifier.widthIn(max = 300.dp),
        ) {
            Box(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                Column(horizontalAlignment = Alignment.End) {
                    UserAttachments(msg, skin)
                    if (msg.content.isNotBlank()) {
                        SelectionContainer {
                            Text(
                                msg.content,
                                color = skin.userText,
                                fontSize = size.sp,
                                lineHeight = (size * 1.5f).sp,
                                fontFamily = family,
                            )
                        }
                    }
                }
            }
        }

        val showActions = isLastUser || version?.hasMultiple == true
        if (showActions) {
            Row(
                Modifier.padding(top = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                VersionSwitch(version, skin, onSwitchVersion)
                if (version?.hasMultiple == true) Spacer(Modifier.width(4.dp))
                if (isLastUser) MiniAction("编辑", skin) { onEdit(msg) }
            }
        }
    }
}

/**
 * 已发送消息里的附件。
 * 之前这里什么都没画 —— 图片存进了消息，气泡里却只有文字，看着像没发出去。
 */
@Composable
private fun UserAttachments(msg: Msg, skin: Skin) {
    val images = msg.atts.filter { it.kind == "image" && it.dataUrl.isNotBlank() }
    val docs = msg.atts.filter { it.kind == "text" }
    if (images.isEmpty() && docs.isEmpty()) return

    var viewerIndex by remember { mutableStateOf<Int?>(null) }

    Column(horizontalAlignment = Alignment.End) {
        if (images.isNotEmpty()) {
            // 尺寸按张数收：一张能大就大，三张得挤进气泡的 300dp
            val cell = when (images.size) {
                1 -> 180.dp
                2 -> 140.dp
                else -> 92.dp
            }
            // 采样按 3 倍屏算，显示多少就给多少像素，别在小图上浪费解码
            val samplePx = (cell.value * 3f).toInt()

            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                images.take(3).forEachIndexed { idx, a ->
                    val bmp = remember(a.dataUrl, samplePx) {
                        decodeDataUrl(a.dataUrl, samplePx)
                    }
                    if (bmp != null) {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = a.name,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(cell)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { viewerIndex = idx },
                        )
                    }
                }
            }
        }

        docs.forEach { d ->
            Text(
                "📄 ${d.name}",
                color = skin.userText.copy(alpha = 0.85f),
                fontSize = 12.sp,
                maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
            )
        }

        val gap = when {
            images.isNotEmpty() && (msg.content.isNotBlank() || docs.isNotEmpty()) -> 8.dp
            docs.isNotEmpty() && msg.content.isNotBlank() -> 6.dp
            else -> 0.dp
        }
        if (gap > 0.dp) Spacer(Modifier.height(gap))
    }

    viewerIndex?.let { start ->
        ImageViewerDialog(
            urls = images.map { it.dataUrl },
            startIndex = start,
            onDismiss = { viewerIndex = null },
        )
    }
}

@Composable
private fun AssistantMessage(
    msg: Msg,
    skin: Skin,
    version: VersionInfo?,
    font: FontPref,
    bubble: BubbleStyle,
    reasoningStyle: String,
    onSwitchVersion: (String) -> Unit,
    onRegenerate: (String) -> Unit,
    onContinue: (String) -> Unit,
) {
    val ctx = LocalContext.current
    val clip = LocalClipboardManager.current
    var reasoningOpen by remember { mutableStateOf(false) }
    var copied by remember { mutableStateOf(false) }
    val family = rememberMessageFont(font)
    val size = messageFontSize(font)

    Column(
        Modifier
            .fillMaxWidth()
            .padding(top = 8.dp, bottom = 4.dp)
    ) {
        // Gemini 风格：回复前带渐变星标
        if (skin.style == ThemeStyle.GEMINI) {
            Row(Modifier.padding(bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                SparkleIcon(skin.accent, 14.dp)
                Spacer(Modifier.width(6.dp))
                Text("Gemini 风格", color = skin.faint, fontSize = 11.sp)
            }
        }

        if (msg.note.isNotBlank()) {
            Row(
                Modifier
                    .padding(bottom = 6.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(skin.accentSoft)
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("⇄", color = skin.accent, fontSize = 11.sp)
                Spacer(Modifier.width(4.dp))
                Text(msg.note, color = skin.accent, fontSize = 11.sp)
            }
        }

        // 深度思考折叠区
        if (msg.reasoning.isNotBlank()) {
            val glass = reasoningStyle == "glass"
            val translucent = reasoningStyle == "translucent"
            val base = when {
                glass -> skin.chipBg.copy(alpha = 0.42f)
                translucent -> skin.chipBg.copy(alpha = 0.55f)
                else -> skin.chipBg.copy(alpha = if (skin.style == ThemeStyle.GEMINI) 0.7f else 1f)
            }

            Column(
                Modifier
                    .padding(bottom = 8.dp)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(base)
                    .then(
                        if (glass) {
                            // Compose 没有 backdrop blur，这里用「低透明度 + 细描边 + 顶部高光」
                            // 仿出玻璃的观感，比真模糊稳，也不会挑系统版本
                            Modifier
                                .border(
                                    0.8.dp,
                                    Color.White.copy(alpha = if (skin.dark) 0.16f else 0.55f),
                                    RoundedCornerShape(12.dp),
                                )
                                .drawBehind {
                                    drawRect(
                                        Brush.verticalGradient(
                                            listOf(
                                                Color.White.copy(
                                                    alpha = if (skin.dark) 0.09f else 0.32f
                                                ),
                                                Color.Transparent,
                                            )
                                        )
                                    )
                                }
                        } else {
                            Modifier
                        }
                    )
                    .clickable { reasoningOpen = !reasoningOpen }
                    .padding(horizontal = 12.dp, vertical = 10.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ThinkIcon(skin.accent, 14.dp)
                    Spacer(Modifier.width(6.dp))
                    Text(
                        if (msg.streaming && msg.content.isBlank()) "正在深度思考…" else "深度思考过程",
                        color = skin.accent,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Medium,
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(if (reasoningOpen) "收起" else "展开", color = skin.faint, fontSize = 11.sp)
                }
                AnimatedVisibility(reasoningOpen) {
                    Text(
                        msg.reasoning,
                        color = skin.sub,
                        fontSize = 13.sp,
                        lineHeight = 21.sp,
                        modifier = Modifier.padding(top = 8.dp)
                    )
                }
            }
        }

        if (msg.content.isNotBlank()) {
            val body: @Composable () -> Unit = {
                MarkdownText(
                    text = msg.content,
                    body = if (msg.error) skin.danger else skin.text,
                    accent = if (msg.error) skin.danger else skin.accent,
                    codeBg = skin.codeBg,
                    codeFg = skin.text,
                    fontSize = size,
                    bodyFont = family,
                )
            }

            if (bubble.assistantOn) {
                BubbleSurface(
                    style = bubble.copy(
                        image = bubble.assistantImage,
                        scale = bubble.assistantScale,
                        dim = bubble.assistantDim,
                    ),
                    skin = skin,
                    shape = RoundedCornerShape(18.dp),
                    fallback = skin.chipBg,
                    modifier = Modifier.widthIn(max = 340.dp),
                ) {
                    Box(Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) { body() }
                }
            } else {
                body()
            }
        }

        if (msg.streaming && msg.content.isBlank() && msg.reasoning.isBlank()) {
            Box(Modifier.padding(vertical = 6.dp)) {
                DotsLoading(skin.accent, 20.dp)
            }
        }

        // 引用来源
        if (msg.sources.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(skin.codeBg)
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    GlobeIcon(skin.accent, 12.dp)
                    Spacer(Modifier.width(5.dp))
                    Text("${msg.sources.size} 条来源", color = skin.sub, fontSize = 11.5.sp)
                }
                msg.sources.take(6).forEachIndexed { i, s ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(6.dp))
                            .clickable {
                                runCatching {
                                    ctx.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(s.url)))
                                }
                            }
                            .padding(vertical = 3.dp)
                    ) {
                        Text(
                            "${i + 1}",
                            color = skin.accent,
                            fontSize = 11.sp,
                            modifier = Modifier.padding(end = 6.dp)
                        )
                        Text(
                            s.title.ifBlank { s.url },
                            color = skin.accent,
                            fontSize = 11.5.sp,
                            maxLines = 1,
                        )
                    }
                }
            }
        }

        // 操作行
        if (!msg.streaming && (msg.content.isNotBlank() || msg.error)) {
            Row(
                Modifier.padding(top = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (!msg.error) {
                    GhostIconButton(onClick = {
                        clip.setText(AnnotatedString(msg.content))
                        copied = true
                    }) {
                        CopyIcon(skin.faint, 15.dp)
                    }
                    if (copied) {
                        Text(
                            "已复制",
                            color = skin.faint,
                            fontSize = 11.sp,
                            modifier = Modifier.padding(start = 4.dp),
                        )
                    }
                }

                Spacer(Modifier.width(4.dp))
                VersionSwitch(version, skin, onSwitchVersion)

                if (msg.content.isNotBlank()) {
                    MiniAction(if (msg.error) "重试" else "重新生成", skin) { onRegenerate(msg.id) }
                }
                if (!msg.error && (msg.stopped || msg.finishReason == "length")) {
                    MiniAction("继续生成", skin) { onContinue(msg.id) }
                }
            }
        }
    }
}

/** ‹ 2/3 ›：同父兄弟之间切换，只有多版本时才出现 */
@Composable
private fun VersionSwitch(v: VersionInfo?, skin: Skin, onSwitch: (String) -> Unit) {
    if (v == null || !v.hasMultiple) return
    Row(
        Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(skin.chipBg)
            .padding(horizontal = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            "‹",
            color = if (v.index > 0) skin.sub else skin.faint.copy(alpha = 0.3f),
            fontSize = 13.sp,
            modifier = Modifier
                .clickable(enabled = v.index > 0) { onSwitch(v.ids[v.index - 1]) }
                .padding(horizontal = 5.dp, vertical = 2.dp),
        )
        Text("${v.index + 1}/${v.size}", color = skin.sub, fontSize = 10.5.sp)
        Text(
            "›",
            color = if (v.index < v.size - 1) skin.sub else skin.faint.copy(alpha = 0.3f),
            fontSize = 13.sp,
            modifier = Modifier
                .clickable(enabled = v.index < v.size - 1) { onSwitch(v.ids[v.index + 1]) }
                .padding(horizontal = 5.dp, vertical = 2.dp),
        )
    }
}

@Composable
private fun MiniAction(text: String, skin: Skin, onClick: () -> Unit) {
    Text(
        text,
        color = skin.faint,
        fontSize = 11.5.sp,
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 3.dp),
    )
}
