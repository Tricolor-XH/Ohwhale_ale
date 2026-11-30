package com.xuanhong.whale.ui

import android.content.Context
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xuanhong.whale.data.BUBBLE_SCALES
import com.xuanhong.whale.data.SOLID_SWATCHES_DARK
import com.xuanhong.whale.data.SOLID_SWATCHES_LIGHT
import com.xuanhong.whale.data.BACKGROUND_MODES
import com.xuanhong.whale.data.BACKGROUND_SCALES
import com.xuanhong.whale.data.BACKGROUND_SCOPES
import com.xuanhong.whale.data.BackgroundAssets
import com.xuanhong.whale.data.FONT_FAMILIES
import com.xuanhong.whale.data.FontAssets
import com.xuanhong.whale.data.MediaLibrary
import com.xuanhong.whale.data.Settings
import com.xuanhong.whale.data.SettingsStore
import kotlinx.coroutines.launch

/**
 * 个性化：背景和消息字体。
 * 背景三选一（极光 / 纯色 / 自己的图），选图之后就不再叠极光。
 */
@Composable
fun PersonalizeScreen(
    settings: Settings,
    store: SettingsStore,
    skin: Skin,
    onBack: () -> Unit,
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var crop by remember { mutableStateOf<PendingCrop?>(null) }

    val cfg = androidx.compose.ui.platform.LocalConfiguration.current
    val screenRatio = (cfg.screenWidthDp.toFloat() / cfg.screenHeightDp.toFloat())
        .coerceIn(0.4f, 2.5f)

    // 动图（GIF / 视频）不能裁：裁完只剩一帧，动效就没了，所以原样导入。
    // 静态图才进裁剪页。
    fun handlePick(uri: android.net.Uri, kind: String, ratio: Float, title: String) {
        val mime = ctx.contentResolver.getType(uri).orEmpty()
        val animated = mime.contains("gif") || mime.startsWith("video/")
        if (animated) {
            busy = true
            scope.launch {
                BackgroundAssets.import(ctx, uri, kind)
                    .onSuccess { name -> applyAsset(store, kind, name) }
                    .onFailure { toast(ctx, it.message ?: "导入失败") }
                busy = false
            }
            toast(ctx, "动图不支持裁剪，已按原样使用")
        } else {
            crop = PendingCrop(uri, kind, ratio, title)
        }
    }

    var pickTarget by remember { mutableStateOf<PickTarget?>(null) }
    var showPicker by remember { mutableStateOf(false) }

    // 没有相册权限时退回到系统文件选择器，功能不至于断掉
    val fallbackPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            pickTarget?.let { handlePick(uri, it.kind, it.ratio, it.title) }
        }
    }

    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        if (grants.isNotEmpty() && grants.values.all { it }) {
            showPicker = true
        } else {
            toast(ctx, "没有相册权限，改用系统选择器")
            fallbackPicker.launch(arrayOf("image/*", "video/*"))
        }
    }

    fun openPicker(target: PickTarget) {
        pickTarget = target
        if (MediaLibrary.hasPermission(ctx)) {
            showPicker = true
        } else {
            permLauncher.launch(MediaLibrary.requiredPermissions())
        }
    }

    val fontPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            busy = true
            scope.launch {
                FontAssets.import(ctx, uri)
                    .onSuccess { name ->
                        store.update {
                            it.copy(font = it.font.copy(family = "custom", customFile = name))
                        }
                    }
                    .onFailure { toast(ctx, it.message ?: "字体导入失败") }
                busy = false
            }
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onBack),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Filled.ArrowBack, "返回", tint = skin.text, modifier = Modifier.size(20.dp))
            }
            Text("个性化", color = skin.text, fontSize = 17.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.weight(1f))
            if (busy) {
                Text("处理中…", color = skin.faint, fontSize = 11.5.sp)
            }
        }

        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = skin.hpad)
                .navigationBarsPadding()
                .padding(bottom = 40.dp)
        ) {
            PreviewCard(settings, skin)

            Label("背景", skin)
            Text(
                "三选一。选了自己的图之后，极光就不再叠上去。",
                color = skin.faint, fontSize = 11.sp, lineHeight = 16.sp,
                modifier = Modifier.padding(bottom = 8.dp),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BACKGROUND_MODES.forEach { (id, name, _) ->
                    Chip(
                        text = name,
                        active = settings.background.mode == id,
                        skin = skin,
                        onClick = {
                            store.update { it.copy(background = it.background.copy(mode = id)) }
                        },
                    )
                }
            }

            if (settings.background.mode == "image") {
                Spacer(Modifier.height(12.dp))
                val bgName = settings.background.image
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(skin.chipBg)
                        .clickable {
                            openPicker(
                                PickTarget(
                                    BackgroundAssets.KIND_BG,
                                    screenRatio,
                                    "裁剪背景",
                                )
                            )
                        }
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            if (bgName.isBlank()) "选一张图、动图或视频" else "换一张",
                            color = skin.accent, fontSize = 13.sp,
                        )
                        if (bgName.isNotBlank()) {
                            Text(
                                if (BackgroundAssets.isVideo(bgName)) "视频 · 会静音循环播放"
                                else if (BackgroundAssets.isAnimated(bgName)) "动图"
                                else "静态图片",
                                color = skin.faint, fontSize = 10.5.sp,
                            )
                        }
                    }
                    if (bgName.isNotBlank()) {
                        Text(
                            "移除",
                            color = skin.danger,
                            fontSize = 12.sp,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable {
                                    store.update {
                                        it.copy(background = it.background.copy(mode = "aurora", image = ""))
                                    }
                                }
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                        )
                    }
                }

                if (settings.background.hasImage) {
                    Label("铺法", skin)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        BACKGROUND_SCALES.forEach { (id, name) ->
                            Chip(
                                text = name,
                                active = settings.background.scale == id,
                                skin = skin,
                                onClick = {
                                    store.update { it.copy(background = it.background.copy(scale = id)) }
                                },
                            )
                        }
                    }

                    SliderRow(
                        title = "压暗",
                        hint = "图太亮的时候调高，字才看得清",
                        value = settings.background.dim,
                        range = 0f..0.85f,
                        skin = skin,
                    ) { v ->
                        store.update { it.copy(background = it.background.copy(dim = v)) }
                    }

                    Label("作用范围", skin)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        BACKGROUND_SCOPES.forEach { (id, name) ->
                            Chip(
                                text = name,
                                active = settings.background.scope == id,
                                skin = skin,
                                onClick = {
                                    store.update { it.copy(background = it.background.copy(scope = id)) }
                                },
                            )
                        }
                    }
                    if (settings.background.scope == "all") {
                        Text(
                            "设置页也会铺上这张图，小字可能变难读。介意的话选「仅聊天页」。",
                            color = skin.faint, fontSize = 11.sp, lineHeight = 16.sp,
                            modifier = Modifier.padding(top = 6.dp),
                        )
                    }
                }
            } else if (settings.background.mode == "aurora") {
                Spacer(Modifier.height(10.dp))
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("流动动效", color = skin.text, fontSize = 14.sp)
                        Text("关掉后只留静态底色，更省电", color = skin.faint, fontSize = 11.sp)
                    }
                    androidx.compose.material3.Switch(
                        checked = settings.backgroundFx,
                        onCheckedChange = { v -> store.update { it.copy(backgroundFx = v) } },
                        colors = androidx.compose.material3.SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = skin.accent,
                            uncheckedThumbColor = Color.White,
                            uncheckedTrackColor = if (skin.dark) Color(0xFF3A3D45) else Color(0xFFD8DADF),
                            uncheckedBorderColor = Color.Transparent,
                        ),
                    )
                }
            } else if (settings.background.mode == "solid") {
                Spacer(Modifier.height(12.dp))
                val swatches = if (skin.dark) SOLID_SWATCHES_DARK else SOLID_SWATCHES_LIGHT
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    swatches.chunked(4).forEach { line ->
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            line.forEach { hex ->
                                SwatchDot(hex, settings.background.solidColor, skin) {
                                    store.update {
                                        it.copy(background = it.background.copy(solidColor = hex))
                                    }
                                }
                            }
                        }
                    }
                }
                Row(
                    Modifier
                        .padding(top = 10.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable {
                            store.update { it.copy(background = it.background.copy(solidColor = "")) }
                        }
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text("跟随皮肤", color = skin.accent, fontSize = 12.sp)
                }
                if (settings.background.solidColor.isNotBlank()) {
                    Text(
                        "色板是按当前明暗分组的，深底配浅字才看得清。",
                        color = skin.faint, fontSize = 10.5.sp, lineHeight = 15.sp,
                    )
                }
            }

            Label("气泡", skin)
            Text(
                "给发出去的消息换一张底图。动图和视频只取第一帧 —— 每条消息一个播放器撑不住。",
                color = skin.faint, fontSize = 11.sp, lineHeight = 16.sp,
                modifier = Modifier.padding(bottom = 8.dp),
            )
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(skin.chipBg)
                    .clickable {
                        openPicker(
                            PickTarget(BackgroundAssets.KIND_BUBBLE, 2f, "裁剪气泡")
                        )
                    }
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        if (settings.bubble.hasImage) "换一张" else "选一张图做气泡底",
                        color = skin.accent, fontSize = 13.sp,
                    )
                    Text(
                        if (settings.bubble.hasImage) "已经用上了" else "照片用铺满，纹理用平铺，边框用九宫格",
                        color = skin.faint, fontSize = 10.5.sp,
                    )
                }
                if (settings.bubble.hasImage) {
                    Text(
                        "移除",
                        color = skin.danger,
                        fontSize = 12.sp,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable {
                                store.update { it.copy(bubble = it.bubble.copy(image = "")) }
                            }
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
            }

            if (settings.bubble.hasImage) {
                Text(
                    "铺法",
                    color = skin.sub, fontSize = 12.sp,
                    modifier = Modifier.padding(top = 12.dp, bottom = 6.dp),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    BUBBLE_SCALES.forEach { (id, name, _) ->
                        Chip(
                            text = name,
                            active = settings.bubble.scale == id,
                            skin = skin,
                            onClick = {
                                store.update { it.copy(bubble = it.bubble.copy(scale = id)) }
                            },
                        )
                    }
                }
                Text(
                    BUBBLE_SCALES.firstOrNull { it.first == settings.bubble.scale }?.third.orEmpty(),
                    color = skin.faint, fontSize = 10.5.sp,
                    modifier = Modifier.padding(top = 6.dp),
                )

                SliderRow(
                    title = "压暗",
                    hint = "图太花就调高，字才压得住",
                    value = settings.bubble.dim,
                    range = 0f..0.7f,
                    skin = skin,
                ) { v ->
                    store.update { it.copy(bubble = it.bubble.copy(dim = v)) }
                }
            }

            Spacer(Modifier.height(16.dp))
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text("助手回复也套气泡", color = skin.text, fontSize = 14.sp)
                    Text(
                        "开启后模型的回复包一层卡片，不选图就用皮肤底色",
                        color = skin.faint, fontSize = 11.sp, lineHeight = 16.sp,
                    )
                }
                androidx.compose.material3.Switch(
                    checked = settings.bubble.assistantOn,
                    onCheckedChange = { v ->
                        store.update { it.copy(bubble = it.bubble.copy(assistantOn = v)) }
                    },
                    colors = androidx.compose.material3.SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = skin.accent,
                        uncheckedThumbColor = Color.White,
                        uncheckedTrackColor = if (skin.dark) Color(0xFF3A3D45) else Color(0xFFD8DADF),
                        uncheckedBorderColor = Color.Transparent,
                    ),
                )
            }

            if (settings.bubble.assistantOn) {
                Spacer(Modifier.height(10.dp))
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(skin.chipBg)
                        .clickable {
                            openPicker(
                                PickTarget(BackgroundAssets.KIND_ASSISTANT, 2f, "裁剪助手气泡")
                            )
                        }
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            if (settings.bubble.hasAssistantImage) "换一张" else "给助手气泡选图（可跳过）",
                            color = skin.accent, fontSize = 13.sp,
                        )
                        Text(
                            if (settings.bubble.hasAssistantImage) "已经用上了" else "不选就是皮肤色的卡片",
                            color = skin.faint, fontSize = 10.5.sp,
                        )
                    }
                    if (settings.bubble.hasAssistantImage) {
                        Text(
                            "移除",
                            color = skin.danger,
                            fontSize = 12.sp,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable {
                                    store.update {
                                        it.copy(bubble = it.bubble.copy(assistantImage = ""))
                                    }
                                }
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                        )
                    }
                }

                if (settings.bubble.hasAssistantImage) {
                    Text(
                        "铺法",
                        color = skin.sub, fontSize = 12.sp,
                        modifier = Modifier.padding(top = 12.dp, bottom = 6.dp),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        BUBBLE_SCALES.forEach { (id, name, _) ->
                            Chip(
                                text = name,
                                active = settings.bubble.assistantScale == id,
                                skin = skin,
                                onClick = {
                                    store.update {
                                        it.copy(bubble = it.bubble.copy(assistantScale = id))
                                    }
                                },
                            )
                        }
                    }
                    SliderRow(
                        title = "压暗",
                        hint = "助手气泡一般要压得更重一点",
                        value = settings.bubble.assistantDim,
                        range = 0f..0.7f,
                        skin = skin,
                    ) { v ->
                        store.update { it.copy(bubble = it.bubble.copy(assistantDim = v)) }
                    }
                }
            }

            Label("思考栏", skin)
            Text(
                "深度思考过程那一块的质感。有背景图的时候，半透明和玻璃更能透出底色。",
                color = skin.faint, fontSize = 11.sp, lineHeight = 16.sp,
                modifier = Modifier.padding(bottom = 8.dp),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                com.xuanhong.whale.data.REASONING_STYLES.forEach { (id, name) ->
                    Chip(
                        text = name,
                        active = settings.reasoningStyle == id,
                        skin = skin,
                        onClick = {
                            store.update { it.copy(reasoningStyle = id) }
                        },
                    )
                }
            }

            Label("字体", skin)
            Text(
                "只改聊天里消息的正文，界面其他地方不动。",
                color = skin.faint, fontSize = 11.sp, lineHeight = 16.sp,
                modifier = Modifier.padding(bottom = 8.dp),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FONT_FAMILIES.forEach { (id, name) ->
                    Chip(
                        text = name,
                        active = settings.font.family == id,
                        skin = skin,
                        onClick = {
                            store.update { it.copy(font = it.font.copy(family = id)) }
                        },
                    )
                }
            }

            Spacer(Modifier.height(10.dp))
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(skin.chipBg)
                    .clickable { fontPicker.launch(arrayOf("font/*", "application/octet-stream", "*/*")) }
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        if (settings.font.family == "custom") "换一个字体文件" else "导入字体文件",
                        color = skin.accent, fontSize = 13.sp,
                    )
                    Text(
                        if (settings.font.family == "custom" && settings.font.customFile.isNotBlank()) {
                            "正在用导入的字体"
                        } else {
                            "支持 ttf / otf"
                        },
                        color = skin.faint, fontSize = 10.5.sp,
                    )
                }
                if (settings.font.family == "custom") {
                    Text(
                        "移除",
                        color = skin.danger,
                        fontSize = 12.sp,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable {
                                val f = settings.font.customFile
                                FontAssets.delete(ctx, f)
                                store.update {
                                    it.copy(font = it.font.copy(family = "sans", customFile = ""))
                                }
                            }
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
            }

            SliderRow(
                title = "字号",
                hint = "对话正文的大小",
                value = settings.font.scale,
                range = 0.85f..1.3f,
                skin = skin,
            ) { v ->
                store.update { it.copy(font = it.font.copy(scale = v)) }
            }

            Spacer(Modifier.height(18.dp))
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .border(0.8.dp, skin.chipBorder, RoundedCornerShape(12.dp))
                    .clickable {
                        BackgroundAssets.clear(ctx)
                        BackgroundAssets.clear(ctx, BackgroundAssets.KIND_BUBBLE)
                        FontAssets.clear(ctx)
                        store.update {
                            it.copy(
                                background = com.xuanhong.whale.data.BackgroundStyle.DEFAULT,
                                font = com.xuanhong.whale.data.FontPref.DEFAULT,
                                bubble = com.xuanhong.whale.data.BubbleStyle.DEFAULT,
                            )
                        }
                    }
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("恢复默认", color = skin.chipText, fontSize = 13.sp)
            }
        }
    }

    if (showPicker) {
        MediaPickerSheet(
            onDismiss = { showPicker = false },
            onPick = { uri ->
                showPicker = false
                pickTarget?.let { handlePick(uri, it.kind, it.ratio, it.title) }
            },
        )
    }

    crop?.let { c ->
        androidx.compose.ui.window.Dialog(
            onDismissRequest = { crop = null },
            properties = androidx.compose.ui.window.DialogProperties(
                usePlatformDefaultWidth = false,
                decorFitsSystemWindows = false,
            ),
        ) {
            ImageCropper(
                uri = c.uri,
                ratio = c.ratio,
                title = c.title,
                onCancel = { crop = null },
                onDone = { bmp ->
                    crop = null
                    busy = true
                    scope.launch {
                        BackgroundAssets.saveBitmap(ctx, bmp, c.kind)
                            .onSuccess { name -> applyAsset(store, c.kind, name) }
                            .onFailure { toast(ctx, it.message ?: "保存失败") }
                        busy = false
                    }
                },
            )
        }
    }
}

/** 素材存好之后，按用途写回对应的设置字段 */
private fun applyAsset(store: SettingsStore, kind: String, name: String) {
    store.update { s ->
        when (kind) {
            BackgroundAssets.KIND_BG ->
                s.copy(background = s.background.copy(mode = "image", image = name))
            BackgroundAssets.KIND_ASSISTANT ->
                s.copy(bubble = s.bubble.copy(assistantImage = name))
            else ->
                s.copy(bubble = s.bubble.copy(image = name))
        }
    }
}

/** 选图时记住「这次是给哪个位置选的」 */
private data class PickTarget(
    val kind: String,
    val ratio: Float,
    val title: String,
)

private data class PendingCrop(
    val uri: android.net.Uri,
    val kind: String,
    val ratio: Float,
    val title: String,
)

@Composable
private fun PreviewCard(settings: Settings, skin: Skin) {
    val family = rememberMessageFont(settings.font)
    val size = messageFontSize(settings.font)

    Box(
        Modifier
            .fillMaxWidth()
            .height(210.dp)
            .clip(RoundedCornerShape(16.dp))
            .border(0.8.dp, skin.chipBorder, RoundedCornerShape(16.dp))
    ) {
        when {
            settings.background.hasImage ->
                AppBackground(settings.background, skin, still = true)
            settings.background.mode == "aurora" -> {
                Box(Modifier.fillMaxSize().background(skin.bgBrush))
                AuroraBackground(skin, active = false)
            }
            else -> Box(Modifier.fillMaxSize().background(skin.bgBrush))
        }

        Column(
            Modifier
                .fillMaxSize()
                .padding(14.dp),
            verticalArrangement = Arrangement.Center,
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                BubbleSurface(
                    style = settings.bubble,
                    skin = skin,
                    shape = RoundedCornerShape(16.dp),
                ) {
                    Box(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                        Text(
                            "在海底也要发光",
                            color = skin.userText,
                            fontSize = size.sp,
                            fontFamily = family,
                        )
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            Text(
                "回复的正文用同一套字体，行距会跟着字号一起变。",
                color = skin.text,
                fontSize = size.sp,
                lineHeight = (size * 1.55f).sp,
                fontFamily = family,
            )
        }
    }
}

@Composable
private fun Label(text: String, skin: Skin) {
    Text(
        text,
        color = skin.sub,
        fontSize = 12.sp,
        fontWeight = FontWeight.Medium,
        modifier = Modifier.padding(top = 20.dp, bottom = 6.dp),
    )
}

@Composable
private fun Chip(
    text: String,
    active: Boolean,
    skin: Skin,
    onClick: () -> Unit,
) {
    Box(
        Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (active) skin.accent else skin.chipBg)
            .border(0.8.dp, if (active) Color.Transparent else skin.chipBorder, RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp)
    ) {
        Text(
            text,
            color = if (active) Color.White else skin.chipText,
            fontSize = 12.5.sp,
        )
    }
}

@Composable
private fun SliderRow(
    title: String,
    hint: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    skin: Skin,
    onChange: (Float) -> Unit,
) {
    Column(Modifier.padding(top = 14.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, color = skin.text, fontSize = 14.sp)
                Text(hint, color = skin.faint, fontSize = 11.sp)
            }
            Text(
                String.format("%.2f", value),
                color = skin.sub, fontSize = 12.sp,
            )
        }
        Slider(
            value = value,
            onValueChange = onChange,
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = skin.accent,
                activeTrackColor = skin.accent,
                inactiveTrackColor = skin.chipBorder,
            ),
        )
    }
}

private fun toast(ctx: Context, msg: String) {
    Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show()
}

/** 纯色模式的色块，选中时描一圈主色 */
@Composable
private fun SwatchDot(hex: String, current: String, skin: Skin, onClick: () -> Unit) {
    val selected = current.equals(hex, ignoreCase = true)
    Box(
        Modifier
            .size(38.dp)
            .clip(CircleShape)
            .background(parseHexColor(hex, skin.bgColor))
            .border(
                width = if (selected) 2.dp else 0.8.dp,
                color = if (selected) skin.accent else skin.chipBorder,
                shape = CircleShape,
            )
            .clickable(onClick = onClick)
    )
}
