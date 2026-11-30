package com.xuanhong.whale.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xuanhong.whale.BuildConfig
import com.xuanhong.whale.data.Presets
import com.xuanhong.whale.data.Settings
import com.xuanhong.whale.data.MemoryStore
import com.xuanhong.whale.data.SettingsStore
import com.xuanhong.whale.data.ThemeStyle

@Composable
fun SettingsScreen(
    settings: Settings,
    store: SettingsStore,
    vm: com.xuanhong.whale.vm.ChatViewModel,
    onBack: () -> Unit,
    onClearHistory: () -> Unit,
    onPersonalize: () -> Unit = {},
) {
    val skin = LocalSkin.current
    val ctx = androidx.compose.ui.platform.LocalContext.current
    var memoryDraft by remember { mutableStateOf("") }
    var showMemoryEditor by remember { mutableStateOf(false) }
    var memoryLen by remember { mutableStateOf(MemoryStore.read(ctx).length) }
    var showClearMemory by remember { mutableStateOf(false) }
    var newModel by remember { mutableStateOf("") }
    var showRequest by remember { mutableStateOf(false) }

    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .height(52.dp)
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CircleIconButton(onClick = onBack) {
                Icon(Icons.Filled.ArrowBack, null, tint = skin.text, modifier = Modifier.size(21.dp))
            }
            Text(
                "设置",
                color = skin.text,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(start = 4.dp),
            )
        }

        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = skin.hpad)
                .padding(bottom = 40.dp)
                .imePadding()
        ) {
            SettingGroup(
                title = "外观",
                summary = (if (settings.theme == ThemeStyle.GEMINI) "Gemini 风" else "DeepSeek 风") +
                    " · " + when (settings.darkMode) {
                    "dark" -> "深色"
                    "light" -> "浅色"
                    else -> "跟随系统"
                },
                skin = skin,
            ) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ThemeCard(
                    name = "DeepSeek 风",
                    selected = settings.theme == ThemeStyle.DEEPSEEK,
                    skin = skin,
                    modifier = Modifier.weight(1f),
                    onClick = { store.update { it.copy(theme = ThemeStyle.DEEPSEEK) } },
                ) { DeepSeekPreview(skin.dark) }
                ThemeCard(
                    name = "Gemini 风",
                    selected = settings.theme == ThemeStyle.GEMINI,
                    skin = skin,
                    modifier = Modifier.weight(1f),
                    onClick = { store.update { it.copy(theme = ThemeStyle.GEMINI) } },
                ) { GeminiPreview(skin.dark) }
            }

            Text("深浅色", color = skin.sub, fontSize = 11.5.sp, modifier = Modifier.padding(top = 12.dp))
            Row(
                Modifier.padding(top = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(
                    "auto" to "跟随系统",
                    "light" to "浅色",
                    "dark" to "深色",
                ).forEach { (id, label) ->
                    val active = settings.darkMode == id
                    Box(
                        Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (active) skin.accent else skin.chipBg)
                            .border(0.8.dp, skin.chipBorder, RoundedCornerShape(10.dp))
                            .clickable { store.update { it.copy(darkMode = id) } }
                            .padding(horizontal = 14.dp, vertical = 7.dp)
                    ) {
                        Text(
                            label,
                            color = if (active) Color.White else skin.chipText,
                            fontSize = 12.sp,
                        )
                    }
                }
            }

            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(skin.chipBg)
                    .clickable { onPersonalize() }
                    .padding(horizontal = 14.dp, vertical = 13.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text("个性化", color = skin.text, fontSize = 14.sp)
                    Text(
                        "换成自己的图、动图或视频，还有消息字体",
                        color = skin.faint, fontSize = 11.sp,
                    )
                }
                Text("›", color = skin.faint, fontSize = 16.sp)
            }

            }

            SettingGroup(
                title = "模型与服务",
                summary = settings.model,
                skin = skin,
            ) {
            SectionTitle("服务商", skin)
            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                settings.profiles.forEach { p ->
                    val active = settings.providerId == p.id
                    val preset = Presets.byIdOrGeneric(p.id)
                    // 改过名就显示自己起的名字，没改过用预设短名（省地方）
                    val label = if (p.name.isNotBlank() && p.name != preset.name) {
                        p.name
                    } else {
                        preset.short.ifBlank { p.name }
                    }
                    Row(
                        Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (active) skin.accentSoft else skin.chipBg)
                            .border(
                                1.dp,
                                if (active) skin.accent.copy(alpha = 0.5f) else skin.chipBorder,
                                RoundedCornerShape(14.dp)
                            )
                            .clickable { vm.switchProvider(p.id) }
                            .padding(horizontal = 14.dp, vertical = 9.dp)
                    ) {
                        Text(
                            label,
                            color = if (active) skin.accent else skin.chipText,
                            fontSize = 13.sp,
                            fontWeight = if (active) FontWeight.Medium else FontWeight.Normal
                        )
                    }
                }
                Row(
                    Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .border(0.8.dp, skin.accent.copy(alpha = 0.5f), RoundedCornerShape(14.dp))
                        .clickable { vm.addCustomProvider() }
                        .padding(horizontal = 13.dp, vertical = 9.dp)
                ) {
                    Text("+ 新建", color = skin.accent, fontSize = 13.sp)
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(
                Presets.byIdOrGeneric(settings.providerId).note,
                color = skin.faint,
                fontSize = 11.5.sp,
            )

            val curProf = settings.currentProfile
            if (curProf != null) {
                FieldRow(
                    label = "服务商名称",
                    value = curProf.name,
                    onChange = { v -> vm.renameProvider(curProf.id, v) },
                    skin = skin,
                    placeholder = "给它起个名字",
                )
            }
            if (curProf?.custom == true) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(skin.dangerSoft)
                        .clickable { vm.removeProvider(curProf.id) }
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                ) {
                    Text("删除这个服务商", color = skin.danger, fontSize = 12.5.sp)
                }
            }

            SectionTitle("连接", skin)
            FieldRow(
                label = "Base URL",
                value = settings.baseUrl,
                onChange = { v -> store.update { it.copy(baseUrl = v.trim()) } },
                skin = skin,
                placeholder = "https://api.deepseek.com",
            )
            FieldRow(
                label = "API Key",
                value = settings.apiKey,
                onChange = { v ->
                    store.update { s ->
                        s.copy(
                            apiKey = v.trim(),
                            providerKeys = s.providerKeys + (s.providerId to v.trim()),
                        )
                    }
                },
                skin = skin,
                placeholder = "sk-...",
                secret = true,
            )
            FieldRow(
                label = "模型",
                value = settings.model,
                onChange = { v -> store.update { it.copy(model = v.trim()) } },
                skin = skin,
                placeholder = "deepseek-flash",
            )
            val profModels = settings.profiles.firstOrNull { it.id == settings.providerId }
                ?.displayModels()
                ?: Presets.byIdOrGeneric(settings.providerId).models.filter { it.isNotBlank() }

            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "该服务商下的模型（点选中，× 删除）",
                    color = skin.sub, fontSize = 11.5.sp,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    if (vm.modelsLoading) "获取中…" else "从服务商获取",
                    color = if (vm.modelsLoading) skin.faint else skin.accent,
                    fontSize = 11.5.sp,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(enabled = !vm.modelsLoading) { vm.fetchModels() }
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                )
            }
            Row(
                Modifier
                    .padding(top = 6.dp)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                profModels.forEach { m ->
                    val active = settings.model == m
                    Row(
                        Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (active) skin.accent else skin.chipBg)
                            .border(0.8.dp, skin.chipBorder, RoundedCornerShape(10.dp))
                            .clickable { store.update { it.copy(model = m) } }
                            .padding(start = 10.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            m,
                            color = if (active) Color.White else skin.chipText,
                            fontSize = 11.5.sp,
                        )
                        Spacer(Modifier.width(3.dp))
                        Text(
                            "×",
                            color = if (active) Color.White.copy(alpha = 0.85f) else skin.faint,
                            fontSize = 13.sp,
                            modifier = Modifier
                                .clip(CircleShape)
                                .clickable { vm.removeModel(settings.providerId, m) }
                                .padding(horizontal = 4.dp),
                        )
                    }
                }
            }

            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(skin.chipBg)
                        .border(0.8.dp, skin.chipBorder, RoundedCornerShape(10.dp))
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    if (newModel.isEmpty()) {
                        Text("添加模型名，例如 deepseek-chat", color = skin.inputHint, fontSize = 12.sp)
                    }
                    BasicTextField(
                        value = newModel,
                        onValueChange = { newModel = it },
                        textStyle = TextStyle(color = skin.text, fontSize = 12.sp),
                        cursorBrush = SolidColor(skin.accent),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                Spacer(Modifier.width(8.dp))
                Box(
                    Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(skin.accentSoft)
                        .clickable {
                            vm.addModel(settings.providerId, newModel)
                            newModel = ""
                        }
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                ) {
                    Text("添加", color = skin.accent, fontSize = 12.sp)
                }
            }
            val keyUrl = Presets.byIdOrGeneric(settings.providerId).keyUrl
            if (keyUrl.isNotBlank()) {
                Text(
                    "Key 申请：$keyUrl",
                    color = skin.accent.copy(alpha = 0.8f),
                    fontSize = 11.sp,
                    modifier = Modifier.padding(top = 10.dp),
                )
            }

            }

            SettingGroup(
                title = "对话",
                summary = "温度 ${String.format("%.1f", settings.temperature)}",
                skin = skin,
            ) {
            SectionTitle("生成", skin)
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text("默认开启深度思考", color = skin.text, fontSize = 14.sp)
                    Text(
                        "关闭后不发送任何思考参数",
                        color = skin.faint, fontSize = 11.sp
                    )
                }
                Switch(
                    checked = settings.thinking,
                    onCheckedChange = { v -> store.update { it.copy(thinking = v) } },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = skin.accent,
                        uncheckedThumbColor = Color.White,
                        uncheckedTrackColor = if (skin.dark) Color(0xFF3A3D45) else Color(0xFFD8DADF),
                        uncheckedBorderColor = Color.Transparent,
                    )
                )
            }
            if (settings.thinking) {
                Text("思考强度", color = skin.sub, fontSize = 11.5.sp, modifier = Modifier.padding(top = 6.dp))
                Row(
                    Modifier.padding(top = 6.dp).horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    com.xuanhong.whale.data.Effort.LEVELS.forEach { (id, label) ->
                        val active = settings.reasonEffort == id
                        Box(
                            Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (active) skin.accent else skin.chipBg)
                                .border(0.8.dp, skin.chipBorder, RoundedCornerShape(10.dp))
                                .clickable { store.update { it.copy(reasonEffort = id) } }
                                .padding(horizontal = 14.dp, vertical = 7.dp)
                        ) {
                            Text(
                                label,
                                color = if (active) Color.White else skin.chipText,
                                fontSize = 12.sp,
                            )
                        }
                    }
                }

                run {
                    val fmt = com.xuanhong.whale.data.Effort.resolveFormat(
                        settings.baseUrl, settings.model, settings.reasonFormat
                    )
                    val actual = com.xuanhong.whale.data.Effort.map(settings.reasonEffort, fmt)
                    Text(
                        "识别为「${com.xuanhong.whale.data.Effort.FORMATS.firstOrNull { it.first == fmt }?.second ?: fmt}」格式，实际发送："
                            + if (actual != null) "reasoning_effort = $actual" else "不发送思考强度",
                        color = skin.accent.copy(alpha = 0.85f),
                        fontSize = 11.sp,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }

                Text(
                    "思考参数格式",
                    color = skin.sub, fontSize = 11.5.sp,
                    modifier = Modifier.padding(top = 12.dp)
                )
                Row(
                    Modifier.padding(top = 6.dp).horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    com.xuanhong.whale.data.Effort.FORMATS.forEach { (id, label) ->
                        val active = settings.reasonFormat == id
                        Box(
                            Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (active) skin.accentSoft else skin.chipBg)
                                .border(
                                    1.dp,
                                    if (active) skin.accent.copy(alpha = 0.5f) else skin.chipBorder,
                                    RoundedCornerShape(10.dp)
                                )
                                .clickable { store.update { it.copy(reasonFormat = id) } }
                                .padding(horizontal = 11.dp, vertical = 6.dp)
                        ) {
                            Text(
                                label,
                                color = if (active) skin.accent else skin.chipText,
                                fontSize = 11.5.sp,
                            )
                        }
                    }
                }
                Text(
                    "各家取值域不一样，所以不会原样透传，而是按格式映射：" +
                        "DeepSeek 只认 low/high/max（中、极高都折成 high）；" +
                        "Qwen3.8 只认 low/medium/xhigh（高、极高、最大都折成 xhigh，传别的会 400）；" +
                        "OpenRouter 支持全部六档；OpenAI 是 minimal/low/medium/high。" +
                        "报错时先看上面的「实际发送」，再对照服务商文档改格式。",
                    color = skin.faint, fontSize = 10.5.sp, lineHeight = 15.sp,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("温度", color = skin.text, fontSize = 14.sp)
                Spacer(Modifier.width(12.dp))
                Slider(
                    value = settings.temperature,
                    onValueChange = { v -> store.update { it.copy(temperature = (v * 10).toInt() / 10f) } },
                    valueRange = 0f..2f,
                    modifier = Modifier.weight(1f),
                    colors = SliderDefaults.colors(
                        thumbColor = skin.accent,
                        activeTrackColor = skin.accent,
                        inactiveTrackColor = skin.chipBg,
                    )
                )
                Text(
                    String.format("%.1f", settings.temperature),
                    color = skin.sub, fontSize = 12.sp, modifier = Modifier.width(30.dp)
                )
            }
            FieldRow(
                label = "系统提示词",
                value = settings.systemPrompt,
                onChange = { v -> store.update { it.copy(systemPrompt = v) } },
                skin = skin,
                placeholder = "留空则不发送 system 消息",
                singleLine = false,
            )

            SectionTitle("图片", skin)
            Text(
                "发送前对图片的处理方式。原图不缩放、不重编码，细节完整，" +
                    "但请求体更大、更容易超时，token 消耗也更高。",
                color = skin.faint, fontSize = 11.5.sp, lineHeight = 17.sp,
            )
            Row(
                Modifier.padding(top = 8.dp).horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(
                    "eco" to "省流 · 1024",
                    "standard" to "标准 · 1600",
                    "original" to "原图不压缩",
                ).forEach { (id, label) ->
                    val active = settings.imageQuality == id
                    Box(
                        Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (active) skin.accent else skin.chipBg)
                            .border(0.8.dp, skin.chipBorder, RoundedCornerShape(10.dp))
                            .clickable { store.update { it.copy(imageQuality = id) } }
                            .padding(horizontal = 12.dp, vertical = 7.dp)
                    ) {
                        Text(
                            label,
                            color = if (active) Color.White else skin.chipText,
                            fontSize = 12.sp,
                        )
                    }
                }
            }
            if (settings.imageQuality == "original") {
                Text(
                    "原图仅支持 JPEG / PNG / GIF / WebP，且不超过 12MB；" +
                        "HEIC 等格式会自动转成 JPEG。超过 12MB 也会自动压缩，否则上传多半会超时。",
                    color = skin.faint, fontSize = 10.5.sp, lineHeight = 15.sp,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }

            }

            SettingGroup(
                title = "记忆",
                summary = when {
                    !settings.memoryOn -> "未开启"
                    memoryLen == 0 -> "已开启 · 还没记东西"
                    else -> "已开启 · $memoryLen 字"
                },
                skin = skin,
            ) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("长期记忆", color = skin.text, fontSize = 14.sp)
                        Text(
                            "模型可以读写一个本地文本文件，内容每轮自动带进对话。" +
                                "它只在你给出值得长期保留的信息时才会写，闲聊不会记。",
                            color = skin.faint, fontSize = 11.sp, lineHeight = 16.sp,
                        )
                    }
                    Switch(
                        checked = settings.memoryOn,
                        onCheckedChange = { v ->
                            store.update { it.copy(memoryOn = v) }
                        },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = skin.accent,
                            uncheckedThumbColor = Color.White,
                            uncheckedTrackColor = if (skin.dark) Color(0xFF3A3D45) else Color(0xFFD8DADF),
                            uncheckedBorderColor = Color.Transparent,
                        ),
                    )
                }

                if (settings.memoryOn) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(top = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("每轮带进对话", color = skin.text, fontSize = 13.5.sp)
                            Text(
                                "关掉后记忆不再塞进提示词，话题切换时想少点干扰就关它。" +
                                    "文件还在，工具可用时模型能自己读。",
                                color = skin.faint, fontSize = 11.sp, lineHeight = 16.sp,
                            )
                        }
                        Switch(
                            checked = settings.memoryInject,
                            onCheckedChange = { v ->
                                store.update { it.copy(memoryInject = v) }
                            },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color.White,
                                checkedTrackColor = skin.accent,
                                uncheckedThumbColor = Color.White,
                                uncheckedTrackColor = if (skin.dark) Color(0xFF3A3D45) else Color(0xFFD8DADF),
                                uncheckedBorderColor = Color.Transparent,
                            ),
                        )
                    }
                }

                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(top = 10.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(skin.chipBg)
                        .clickable {
                            memoryDraft = MemoryStore.read(ctx)
                            showMemoryEditor = true
                        }
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "查看和编辑记忆",
                        color = skin.accent, fontSize = 13.sp,
                        modifier = Modifier.weight(1f),
                    )
                    Text("›", color = skin.faint, fontSize = 16.sp)
                }

                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(skin.dangerSoft)
                        .clickable { showClearMemory = true }
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                ) {
                    Text("清空记忆", color = skin.danger, fontSize = 13.sp)
                }
            }

            SettingGroup(
                title = "联网搜索",
                summary = if (!settings.searchOn || settings.searchEngine == "off") {
                    "未开启"
                } else {
                    "已开启 · " + when (settings.searchEngine) {
                        "tavily" -> "Tavily"
                        "anysearch" -> "AnySearch"
                        else -> "DeepSeek"
                    }
                },
                skin = skin,
            ) {
            Text(
                "开启后模型自己判断要不要联网，不需要你每次手动点。" +
                    "DeepSeek flash 走官方服务端联网工具；其它模型走本地工具调用，检索后端由下面选择。",
                color = skin.faint, fontSize = 11.5.sp, lineHeight = 17.sp,
            )
            Spacer(Modifier.height(8.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Presets.searchEngines.forEach { (id, name) ->
                    val active = settings.searchEngine == id
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (active) skin.accentSoft else Color.Transparent)
                            .border(
                                0.8.dp,
                                if (active) skin.accent.copy(alpha = 0.4f) else skin.chipBorder,
                                RoundedCornerShape(12.dp)
                            )
                            .clickable { store.update { it.copy(searchEngine = id) } }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            name,
                            color = if (active) skin.accent else skin.text,
                            fontSize = 13.5.sp,
                            modifier = Modifier.weight(1f)
                        )
                        if (active) Icon(
                            Icons.Filled.Check, null,
                            tint = skin.accent, modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
            when (settings.searchEngine) {
                "deepseek" -> {
                    FieldRow(
                        label = "DeepSeek 搜索 Key（可留空）",
                        value = settings.searchKey,
                        onChange = { v -> store.update { it.copy(searchKey = v.trim()) } },
                        skin = skin, placeholder = "sk-...", secret = true,
                    )
                    FieldRow(
                        label = "搜索端点（可留空）",
                        value = settings.searchBaseUrl,
                        onChange = { v -> store.update { it.copy(searchBaseUrl = v.trim()) } },
                        skin = skin, placeholder = "https://api.deepseek.com",
                    )
                    Text(
                        "留空则复用当前对话的 Key —— 那只在对话本身用 DeepSeek 时有效。" +
                            "用第三方模型时想走 DeepSeek 搜索，就必须在这里单独填一个 DeepSeek Key。" +
                            "按次计费，5 元 / 1000 次检索。",
                        color = skin.faint, fontSize = 11.sp, lineHeight = 16.sp,
                        modifier = Modifier.padding(top = 6.dp)
                    )
                }
                "anysearch" -> {
                    FieldRow(
                        label = "AnySearch Key",
                        value = settings.searchKey,
                        onChange = { v -> store.update { it.copy(searchKey = v.trim()) } },
                        skin = skin, placeholder = "any_...", secret = true,
                    )
                    FieldRow(
                        label = "AnySearch 端点（可留空）",
                        value = settings.searchBaseUrl,
                        onChange = { v -> store.update { it.copy(searchBaseUrl = v.trim()) } },
                        skin = skin, placeholder = Presets.ANYSEARCH_BASE,
                    )
                }
                "tavily" -> {
                    FieldRow(
                        label = "Tavily Key",
                        value = settings.searchKey,
                        onChange = { v -> store.update { it.copy(searchKey = v.trim()) } },
                        skin = skin, placeholder = "tvly-...", secret = true,
                    )
                    Text(
                        "每月 1000 次免费额度，可在 tavily.com 注册获取。",
                        color = skin.faint, fontSize = 11.sp, modifier = Modifier.padding(top = 6.dp)
                    )
                }
            }

            if (settings.searchEngine != "off") {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("允许模型调用工具", color = skin.text, fontSize = 14.sp)
                        Text(
                            "关掉后请求里不带工具定义，模型不会尝试联网。" +
                                "本地模型对输出格式要求严格时（比如 gpt-oss），关掉能避开解析报错。",
                            color = skin.faint, fontSize = 11.sp, lineHeight = 16.sp,
                        )
                    }
                    Switch(
                        checked = settings.toolCalls,
                        onCheckedChange = { v -> store.update { it.copy(toolCalls = v) } },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = skin.accent,
                            uncheckedThumbColor = Color.White,
                            uncheckedTrackColor = if (skin.dark) Color(0xFF3A3D45) else Color(0xFFD8DADF),
                            uncheckedBorderColor = Color.Transparent,
                        )
                    )
                }

                val officialNow = settings.providerId == "deepseek" ||
                    settings.baseUrl.contains("api.deepseek.com")
                val hasKey = settings.searchKey.isNotBlank() || officialNow
                if (!hasKey) {
                    Text(
                        "现在没有可用的搜索 Key，所以就算开着联网，也不会真的发出工具调用。",
                        color = skin.faint, fontSize = 11.sp, lineHeight = 16.sp,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                }
            }

            }

            SettingGroup(
                title = "高级",
                summary = "",
                skin = skin,
            ) {
            SectionTitle("备用通道", skin)
            Text(
                "主通道返回 429/402（额度用尽、限流）时自动改用这里的配置重试，动的是你自己的 API，不会中断对话。",
                color = skin.faint, fontSize = 11.5.sp, lineHeight = 17.sp,
            )
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text("额度耗尽自动接管", color = skin.text, fontSize = 14.sp)
                    Text(
                        if (settings.fbReady) "已配置" else "填了 Key 才生效",
                        color = if (settings.fbReady) skin.accent else skin.faint,
                        fontSize = 11.sp,
                    )
                }
                Switch(
                    checked = settings.autoFallback,
                    onCheckedChange = { v -> store.update { it.copy(autoFallback = v) } },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = skin.accent,
                        uncheckedThumbColor = Color.White,
                        uncheckedTrackColor = if (skin.dark) Color(0xFF3A3D45) else Color(0xFFD8DADF),
                        uncheckedBorderColor = Color.Transparent,
                    )
                )
            }
            if (settings.autoFallback) {
                Row(
                    Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Presets.providers.filter { it.id != "custom" }.forEach { p ->
                        val active = settings.fbProviderId == p.id
                        Row(
                            Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (active) skin.accentSoft else skin.chipBg)
                                .border(
                                    1.dp,
                                    if (active) skin.accent.copy(alpha = 0.5f) else skin.chipBorder,
                                    RoundedCornerShape(12.dp)
                                )
                                .clickable {
                                    store.update { s ->
                                        s.copy(
                                            fbProviderId = p.id,
                                            fbBaseUrl = p.baseUrl.ifBlank { s.fbBaseUrl },
                                            fbModel = p.models.firstOrNull().orEmpty().ifBlank { s.fbModel },
                                        )
                                    }
                                }
                                .padding(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            Text(
                                p.short,
                                color = if (active) skin.accent else skin.chipText,
                                fontSize = 12.5.sp,
                            )
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                FieldRow(
                    label = "备用 Base URL",
                    value = settings.fbBaseUrl,
                    onChange = { v -> store.update { it.copy(fbBaseUrl = v.trim()) } },
                    skin = skin,
                    placeholder = "https://api.siliconflow.cn/v1",
                )
                FieldRow(
                    label = "备用 API Key",
                    value = settings.fbApiKey,
                    onChange = { v -> store.update { it.copy(fbApiKey = v.trim()) } },
                    skin = skin,
                    placeholder = "sk-...",
                    secret = true,
                )
                FieldRow(
                    label = "备用模型",
                    value = settings.fbModel,
                    onChange = { v -> store.update { it.copy(fbModel = v.trim()) } },
                    skin = skin,
                    placeholder = "deepseek-ai/DeepSeek-V3",
                )
            }

            SectionTitle("调试", skin)
            Text(
                "查看最近一次真正发出去的 HTTP 请求，可对照服务商文档排查参数问题。",
                color = skin.faint, fontSize = 11.sp, lineHeight = 16.sp,
            )
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(skin.chipBg)
                    .border(0.8.dp, skin.chipBorder, RoundedCornerShape(12.dp))
                    .clickable { showRequest = true }
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("查看最近一次请求", color = skin.chipText, fontSize = 13.5.sp, modifier = Modifier.weight(1f))
                Text("›", color = skin.faint, fontSize = 16.sp)
            }

            }

            SettingGroup(
                title = "数据",
                summary = "",
                skin = skin,
            ) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(skin.dangerSoft)
                    .clickable { onClearHistory() }
                    .padding(horizontal = 14.dp, vertical = 13.dp),
            ) {
                Text("清空全部会话", color = skin.danger, fontSize = 13.5.sp)
            }

            }

            Spacer(Modifier.height(30.dp))
            Text(
                "哦鲸鲸 ${BuildConfig.VERSION_NAME} · 自建客户端",
                color = skin.sub, fontSize = 11.5.sp, lineHeight = 17.sp,
            )
            Spacer(Modifier.height(3.dp))
            Text(
                "内容由你配置的模型服务生成，与 DeepSeek 官方 APP 无关",
                color = skin.faint, fontSize = 11.sp, lineHeight = 17.sp,
            )
            Spacer(Modifier.height(12.dp))
            Text(
                "Tricolor作",
                color = skin.faint, fontSize = 11.sp,
            )
        }
    }

    if (showRequest) {
        RequestSheet(skin) { showRequest = false }
    }

    if (showClearMemory) {
        AlertDialog(
            onDismissRequest = { showClearMemory = false },
            containerColor = skin.sheetBg,
            title = { Text("清空记忆？", color = skin.text, fontSize = 15.sp) },
            text = {
                Text(
                    "删掉之后模型就不记得之前的事了，无法恢复。",
                    color = skin.sub, fontSize = 13.sp, lineHeight = 19.sp,
                )
            },
            confirmButton = {
                Text(
                    "清空",
                    color = skin.danger,
                    fontSize = 14.sp,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable {
                            MemoryStore.clear(ctx)
                            memoryLen = 0
                            showClearMemory = false
                        }
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                )
            },
            dismissButton = {
                Text(
                    "取消",
                    color = skin.sub,
                    fontSize = 14.sp,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { showClearMemory = false }
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                )
            },
        )
    }

    if (showMemoryEditor) {
        AlertDialog(
            onDismissRequest = { showMemoryEditor = false },
            containerColor = skin.sheetBg,
            title = {
                Text("长期记忆", color = skin.text, fontSize = 15.sp)
            },
            text = {
                OutlinedTextField(
                    value = memoryDraft,
                    onValueChange = { memoryDraft = it.take(MemoryStore.MAX_CHARS) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(240.dp),
                    textStyle = androidx.compose.ui.text.TextStyle(
                        fontSize = 13.sp,
                        color = skin.text,
                        lineHeight = 19.sp,
                    ),
                    placeholder = {
                        Text("还没有记录任何内容", color = skin.faint, fontSize = 13.sp)
                    },
                )
            },
            confirmButton = {
                Text(
                    "保存",
                    color = skin.accent,
                    fontSize = 14.sp,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable {
                            MemoryStore.write(ctx, memoryDraft)
                            memoryLen = MemoryStore.read(ctx).length
                            showMemoryEditor = false
                        }
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                )
            },
            dismissButton = {
                Text(
                    "取消",
                    color = skin.sub,
                    fontSize = 14.sp,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { showMemoryEditor = false }
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                )
            },
        )
    }
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun RequestSheet(skin: Skin, onDismiss: () -> Unit) {
    val clip = androidx.compose.ui.platform.LocalClipboardManager.current
    val d = com.xuanhong.whale.data.ChatApi.lastDebug

    androidx.compose.material3.ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = skin.sheetBg,
        dragHandle = null,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(18.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("最近一次请求", color = skin.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.weight(1f))
                if (d != null) {
                    Text(
                        "复制",
                        color = skin.accent,
                        fontSize = 12.sp,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable {
                                clip.setText(
                                    androidx.compose.ui.text.AnnotatedString(
                                        "POST ${d.url}\n\n${d.headers}\n\n${d.body}"
                                    )
                                )
                            }
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
            }
            Spacer(Modifier.height(12.dp))

            if (d == null) {
                Text(
                    "本次运行的进程还没有发过请求。先发一条消息再回来。",
                    color = skin.faint, fontSize = 12.sp,
                )
            } else {
                Text(
                    "POST ${d.url}",
                    color = skin.sub, fontSize = 11.sp,
                    fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                )
                Spacer(Modifier.height(10.dp))
                Text("── 请求头 ──", color = skin.faint, fontSize = 10.sp)
                Text(
                    d.headers,
                    color = skin.chipText, fontSize = 10.5.sp,
                    lineHeight = 15.sp,
                    fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                )
                Spacer(Modifier.height(12.dp))
                Text("── 请求体 ──", color = skin.faint, fontSize = 10.sp)
                Spacer(Modifier.height(4.dp))
                Box(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp)
                        .verticalScroll(rememberScrollState())
                        .clip(RoundedCornerShape(10.dp))
                        .background(skin.codeBg)
                        .padding(10.dp)
                ) {
                    Text(
                        d.body,
                        color = skin.text, fontSize = 10.sp, lineHeight = 15.sp,
                        fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                    )
                }
            }

            Spacer(Modifier.height(12.dp))
            Text(
                "这是发给模型的真实 JSON。Key 已打码，图片 base64 已省略以免撑爆页面。",
                color = skin.faint, fontSize = 10.sp, lineHeight = 14.sp,
            )
        }
    }
}

/**
 * 可折叠的设置分组。
 * 收起时标题右侧留一句摘要（当前值），不用展开也能知道现在是什么状态。
 */
@Composable
private fun SettingGroup(
    title: String,
    summary: String,
    skin: Skin,
    defaultOpen: Boolean = false,
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit,
) {
    var open by androidx.compose.runtime.saveable.rememberSaveable {
        androidx.compose.runtime.mutableStateOf(defaultOpen)
    }

    Column(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(skin.chipBg)
                .border(0.8.dp, skin.chipBorder, RoundedCornerShape(14.dp))
                .clickable { open = !open }
                .padding(horizontal = 14.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    title,
                    color = skin.text,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                )
                if (summary.isNotBlank()) {
                    Text(
                        summary,
                        color = skin.faint,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
            }
            androidx.compose.material3.Icon(
                Icons.Filled.ArrowDropDown,
                null,
                tint = skin.faint,
                modifier = Modifier
                    .size(22.dp)
                    .rotate(if (open) 180f else 0f),
            )
        }

        androidx.compose.animation.AnimatedVisibility(visible = open) {
            Column(Modifier.padding(top = 6.dp)) { content() }
        }
    }
}

@Composable
private fun SectionTitle(text: String, skin: Skin) {
    Text(
        text,
        color = skin.sub,
        fontSize = 12.sp,
        fontWeight = FontWeight.Medium,
        modifier = Modifier.padding(top = 22.dp, bottom = 10.dp),
    )
}

@Composable
private fun ThemeCard(
    name: String,
    selected: Boolean,
    skin: Skin,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    content: @Composable () -> Unit,
) {
    Column(
        modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .background(if (selected) skin.accentSoft else Color.Transparent)
            .border(
                if (selected) 1.6.dp else 0.8.dp,
                if (selected) skin.accent else skin.chipBorder,
                RoundedCornerShape(16.dp)
            )
            .padding(10.dp)
    ) {
        content()
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                name,
                color = if (selected) skin.accent else skin.chipText,
                fontSize = 12.5.sp,
                fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
            )
            if (selected) {
                Spacer(Modifier.width(4.dp))
                Icon(Icons.Filled.Check, null, tint = skin.accent, modifier = Modifier.size(13.dp))
            }
        }
    }
}

@Composable
private fun DeepSeekPreview(dark: Boolean) {
    val p = skinOf(ThemeStyle.DEEPSEEK, dark)
    Column(
        Modifier
            .fillMaxWidth()
            .height(66.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(p.bgColor)
            .border(0.8.dp, p.chipBorder, RoundedCornerShape(10.dp)),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        WhaleArt(width = 54.dp)
        Spacer(Modifier.height(4.dp))
        Box(
            Modifier
                .width(46.dp).height(5.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(p.chipBorder)
        )
    }
}

@Composable
private fun GeminiPreview(dark: Boolean) {
    val p = skinOf(ThemeStyle.GEMINI, dark)
    Column(
        Modifier
            .fillMaxWidth()
            .height(66.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(p.bgBrush)
            .padding(10.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            Modifier
                .width(52.dp).height(6.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(
                    Brush.horizontalGradient(
                        listOf(Color(0xFF4285F4), Color(0xFF9B72CB), Color(0xFFD96570))
                    )
                )
        )
        Spacer(Modifier.height(5.dp))
        Box(
            Modifier
                .width(34.dp).height(4.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(p.faint.copy(alpha = 0.45f))
        )
        Spacer(Modifier.height(8.dp))
        Box(
            Modifier
                .fillMaxWidth().height(14.dp)
                .clip(RoundedCornerShape(7.dp))
                .background(p.inputBg)
        )
    }
}

@Composable
private fun FieldRow(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    skin: Skin,
    placeholder: String = "",
    secret: Boolean = false,
    singleLine: Boolean = true,
) {
    var revealed by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, color = skin.sub, fontSize = 11.5.sp)
            if (secret) {
                Spacer(Modifier.width(8.dp))
                Text(
                    if (revealed) "隐藏" else "显示",
                    color = skin.accent, fontSize = 11.sp,
                    modifier = Modifier.clickable { revealed = !revealed }
                )
            }
        }
        Spacer(Modifier.height(5.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(11.dp))
                .background(skin.chipBg)
                .border(0.8.dp, skin.chipBorder, RoundedCornerShape(11.dp))
                .padding(horizontal = 12.dp, vertical = 11.dp)
        ) {
            if (value.isEmpty()) {
                Text(placeholder, color = skin.inputHint, fontSize = 13.sp)
            }
            BasicTextField(
                value = value,
                onValueChange = onChange,
                textStyle = TextStyle(color = skin.text, fontSize = 13.sp),
                cursorBrush = SolidColor(skin.accent),
                singleLine = singleLine,
                maxLines = if (singleLine) 1 else 5,
                visualTransformation = if (secret && !revealed) PasswordVisualTransformation() else VisualTransformation.None,
                keyboardOptions = KeyboardOptions(
                    keyboardType = if (secret) KeyboardType.Password else KeyboardType.Text
                ),
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
