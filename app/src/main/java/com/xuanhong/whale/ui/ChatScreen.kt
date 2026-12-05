package com.xuanhong.whale.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.graphics.asImageBitmap
import com.xuanhong.whale.data.Att
import com.xuanhong.whale.data.AttachLoader
import com.xuanhong.whale.data.Msg
import com.xuanhong.whale.data.Settings
import com.xuanhong.whale.data.ThemeStyle
import com.xuanhong.whale.vm.ChatViewModel
import kotlinx.coroutines.launch

@Composable
fun ChatScreen(
    vm: ChatViewModel,
    settings: Settings,
    onOpenDrawer: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val skin = LocalSkin.current
    val messages = vm.messages
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    var showBalance by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Msg?>(null) }

    // 本次会话累计用量
    val sessionUsage = remember(messages.size, messages.lastOrNull()?.usage) {
        var acc = com.xuanhong.whale.data.Usage()
        messages.forEach { m -> m.usage?.let { acc += it } }
        acc
    }

    LaunchedEffect(Unit) { vm.refreshBalance() }

    // 滚到真正的列表末端（正向布局下最后一项可能高于一屏，再补一次 scrollBy）
    val jumpToBottom: suspend () -> Unit = {
        val n = listState.layoutInfo.totalItemsCount
        if (n > 0) {
            listState.scrollToItem(n - 1)
            listState.scrollBy(2_000_000f)
        }
    }

    // 仅用于显示「回到底部」按钮，不参与任何自动滚动
    val atBottom by remember {
        androidx.compose.runtime.derivedStateOf {
            val info = listState.layoutInfo
            val last = info.visibleItemsInfo.lastOrNull()
            last == null || (last.index >= info.totalItemsCount - 1 &&
                last.offset + last.size <= info.viewportEndOffset + 24)
        }
    }

    /**
     * 唯一的自动滚动时机：用户自己发出新消息、或打开某个历史会话。
     * 模型流式输出期间完全不动，停在哪儿就看哪儿。
     */
    val userCount = messages.count { it.role == "user" }
    val tailId = messages.lastOrNull()?.id
    LaunchedEffect(userCount, vm.currentId, tailId) {
        if (userCount > 0) {
            kotlinx.coroutines.delay(80)
            jumpToBottom()
        }
    }

    Box(Modifier.fillMaxSize()) {
        when {
            // 只在聊天页生效的自定义背景，交给这一层画；
            // 全应用那种已经在 WhaleTheme 里铺好了
            settings.background.hasImage && settings.background.scope == "chat" ->
                AppBackground(settings.background, skin)

            settings.background.mode == "aurora" && settings.backgroundFx ->
                AuroraBackground(
                    skin = skin,
                    active = messages.isNotEmpty(),
                    modifier = Modifier.fillMaxSize(),
                )
        }

        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
        ) {
        TopBar(
            title = if (messages.isEmpty()) "" else (vm.conversations.firstOrNull { it.id == vm.currentId }?.title ?: ""),
            skin = skin,
            balance = vm.balance,
            onMenu = onOpenDrawer,
            onNew = { vm.newChat() },
            onSettings = onOpenSettings,
            onTapBalance = {
                vm.refreshBalance()
                showBalance = true
            },
        )

        Box(Modifier.weight(1f)) {
            if (messages.isEmpty()) {
                EmptyState(skin = skin, onPick = { vm.send(it) })
            } else {
                val lastUserId = messages.lastOrNull { it.role == "user" }?.id
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.Bottom,
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(
                        start = skin.hpad, end = skin.hpad, top = 8.dp, bottom = 12.dp
                    ),
                ) {
                    items(messages, key = { it.id }) { m ->
                        MessageItem(
                            msg = m,
                            skin = skin,
                            version = vm.versions[m.id],
                            isLastUser = m.id == lastUserId,
                            font = settings.font,
                            bubble = settings.bubble,
                            reasoningStyle = settings.reasoningStyle,
                            onSwitchVersion = { vm.switchVersion(it) },
                            onRegenerate = { vm.regenerate(it) },
                            onContinue = { vm.continueReply(it) },
                            onEdit = { editing = it },
                        )
                    }
                    if (vm.phase.isNotBlank()) {
                        item(key = "phase") {
                            Row(
                                Modifier.padding(top = 6.dp, bottom = 2.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                DotsLoading(skin.accent, 16.dp)
                                Spacer(Modifier.width(8.dp))
                                Text(vm.phase, color = skin.sub, fontSize = 12.5.sp)
                            }
                        }
                    }
                }

                if (!atBottom) {
                    Box(
                        Modifier
                            .align(Alignment.BottomEnd)
                            .padding(end = 14.dp, bottom = 10.dp)
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(skin.sheetBg)
                            .border(0.8.dp, skin.chipBorder, CircleShape)
                            .clickable { scope.launch { jumpToBottom() } },
                        contentAlignment = Alignment.Center,
                    ) {
                        androidx.compose.material3.Icon(
                            androidx.compose.material.icons.Icons.Filled.KeyboardArrowDown,
                            contentDescription = "回到底部",
                            tint = skin.sub,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
        }

        Composer(
            skin = skin,
            settings = settings,
            generating = vm.generating,
            sessionUsage = sessionUsage,
            onSend = { t, a -> vm.send(t, a) },
            onStop = { vm.stop() },
            onToggleThinking = { vm.store.update { s -> s.copy(thinking = !s.thinking) } },
            onToggleSearch = { vm.store.update { s -> s.copy(searchOn = !s.searchOn) } },
            onPickModel = { pid, m -> vm.switchModel(pid, m) },
            onOpenSettings = onOpenSettings,
        )
        }
    }

    if (showBalance) {
        BalanceSheet(vm = vm, skin = skin, onDismiss = { showBalance = false })
    }

    editing?.let { target ->
        EditQuestionDialog(
            original = target.content,
            skin = skin,
            onDismiss = { editing = null },
            onConfirm = { text ->
                editing = null
                vm.editMessage(target.id, text)
            },
        )
    }
}

/** 编辑提问：确认后挂成原提问的兄弟分支，旧对话原样保留 */
@Composable
private fun EditQuestionDialog(
    original: String,
    skin: Skin,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var text by remember { mutableStateOf(original) }
    androidx.compose.ui.window.Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(skin.sheetBg)
                .padding(18.dp)
        ) {
            Text("编辑提问", color = skin.text, fontSize = 15.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(4.dp))
            Text(
                "保存后会新开一条分支重新回答，原来的对话留在 ‹ › 里可以切回去。",
                color = skin.faint,
                fontSize = 11.sp,
                lineHeight = 16.sp,
            )
            Spacer(Modifier.height(12.dp))
            Box(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(skin.inputBg)
                    .padding(12.dp)
            ) {
                BasicTextField(
                    value = text,
                    onValueChange = { text = it },
                    textStyle = TextStyle(color = skin.text, fontSize = 14.sp, lineHeight = 21.sp),
                    cursorBrush = SolidColor(skin.accent),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 220.dp),
                )
            }
            Spacer(Modifier.height(14.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                Text(
                    "取消",
                    color = skin.sub,
                    fontSize = 13.sp,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onDismiss)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    "保存并重新回答",
                    color = if (text.isBlank()) skin.faint else skin.accent,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(enabled = text.isNotBlank()) { onConfirm(text) }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                )
            }
        }
    }
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun BalanceSheet(vm: ChatViewModel, skin: Skin, onDismiss: () -> Unit) {
    androidx.compose.material3.ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = skin.sheetBg,
        dragHandle = null,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(20.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("DeepSeek 余额", color = skin.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.weight(1f))
                Text(
                    "刷新",
                    color = skin.accent,
                    fontSize = 12.sp,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { vm.refreshBalance() }
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                )
            }
            Spacer(Modifier.height(16.dp))

            val b = vm.balance
            when {
                vm.balanceLoading -> Row(verticalAlignment = Alignment.CenterVertically) {
                    DotsLoading(skin.accent, 18.dp)
                    Spacer(Modifier.width(8.dp))
                    Text("查询中…", color = skin.sub, fontSize = 12.5.sp)
                }

                b != null -> {
                    Text(
                        "¥" + String.format(java.util.Locale.US, "%.2f", b.total),
                        color = if (b.available) skin.text else skin.danger,
                        fontSize = 34.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "赠金 ¥${String.format(java.util.Locale.US, "%.2f", b.granted)}" +
                            "　·　充值 ¥${String.format(java.util.Locale.US, "%.2f", b.toppedUp)}",
                        color = skin.sub,
                        fontSize = 11.5.sp,
                    )
                    if (!b.available) {
                        Spacer(Modifier.height(8.dp))
                        Text("余额不足以继续调用 API", color = skin.danger, fontSize = 11.5.sp)
                    }
                }

                else -> Text(
                    vm.balanceError ?: "点右上角「刷新」查询",
                    color = if (vm.balanceError != null) skin.danger else skin.faint,
                    fontSize = 12.sp,
                    lineHeight = 18.sp,
                )
            }

            if (b != null && vm.balanceError != null) {
                Spacer(Modifier.height(8.dp))
                Text(vm.balanceError!!, color = skin.danger, fontSize = 11.sp)
            }

            Spacer(Modifier.height(18.dp))
            Text(
                "数据来自 GET /user/balance，只有 DeepSeek 官方端点提供。" +
                    "当前余额是实时的，不会随对话自动刷新。",
                color = skin.faint,
                fontSize = 10.5.sp,
                lineHeight = 15.sp,
            )
        }
    }
}

@Composable
private fun TopBar(
    title: String,
    skin: Skin,
    balance: com.xuanhong.whale.data.Balance?,
    onMenu: () -> Unit,
    onNew: () -> Unit,
    onSettings: () -> Unit,
    onTapBalance: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .height(52.dp)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CircleIconButton(onClick = onMenu) {
            androidx.compose.material3.Icon(
                Icons.Filled.Menu, null, tint = skin.text,
                modifier = Modifier.size(22.dp)
            )
        }
        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
            if (title.isNotBlank()) {
                Text(
                    title, color = skin.text, fontSize = 14.sp,
                    maxLines = 1, textAlign = TextAlign.Center,
                    fontWeight = FontWeight.Medium,
                )
            }
        }
        if (balance != null) {
            Row(
                Modifier
                    .padding(end = 4.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(skin.chipBg)
                    .clickable(onClick = onTapBalance)
                    .padding(horizontal = 9.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "¥" + String.format(java.util.Locale.US, "%.2f", balance.total),
                    color = if (balance.available) skin.sub else skin.danger,
                    fontSize = 11.sp,
                )
            }
        }
        CircleIconButton(onClick = onSettings) {
            androidx.compose.material3.Icon(
                Icons.Filled.Settings, null, tint = skin.sub,
                modifier = Modifier.size(20.dp)
            )
        }
        CircleIconButton(onClick = onNew) {
            androidx.compose.material3.Icon(
                Icons.Filled.Add, null, tint = skin.text,
                modifier = Modifier.size(24.dp)
            )
        }
    }
}

/* ---------------- 空态 ---------------- */

@Composable
private fun EmptyState(skin: Skin, onPick: (String) -> Unit) {
    if (skin.style == ThemeStyle.GEMINI) {
        GeminiEmpty(skin, onPick)
    } else {
        DeepSeekEmpty(skin, onPick)
    }
}

@Composable
private fun DeepSeekEmpty(skin: Skin, onPick: (String) -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .padding(horizontal = skin.hpad),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.weight(1f))
        WhaleArt(width = 156.dp)
        Spacer(Modifier.height(22.dp))
        Text(
            "有什么可以帮你的？",
            fontSize = 21.sp,
            fontWeight = FontWeight.SemiBold,
            color = skin.text,
        )
        Spacer(Modifier.height(6.dp))
        val quote = remember { com.xuanhong.whale.data.Quotes.today() }
        Text(
            quote.first,
            fontSize = 12.5.sp,
            color = skin.faint,
            textAlign = TextAlign.Center,
        )
        Text(
            "—— ${quote.second}",
            fontSize = 10.5.sp,
            color = skin.faint.copy(alpha = 0.7f),
            modifier = Modifier.padding(top = 3.dp),
        )
        Spacer(Modifier.weight(1f))
    }
}

@Composable
private fun GeminiEmpty(skin: Skin, onPick: (String) -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .padding(horizontal = skin.hpad),
    ) {
        Spacer(Modifier.height(40.dp))
        Text("你好，", style = titleStyle(30), modifier = Modifier.padding(bottom = 0.dp))
        Text("想聊点什么？", style = titleStyle(30))
        Spacer(Modifier.height(10.dp))
        val quote = remember { com.xuanhong.whale.data.Quotes.today() }
        Text(
            quote.first,
            color = skin.sub,
            fontSize = 13.5.sp,
            lineHeight = 20.sp,
        )
        Text(
            "—— ${quote.second}",
            color = skin.faint.copy(alpha = 0.75f),
            fontSize = 11.sp,
            modifier = Modifier.padding(top = 4.dp),
        )
        Spacer(Modifier.weight(1f))
    }
}

/* ---------------- 输入区 ---------------- */

@Composable
private fun Composer(
    skin: Skin,
    settings: Settings,
    generating: Boolean,
    sessionUsage: com.xuanhong.whale.data.Usage,
    onSend: (String, List<Att>) -> Unit,
    onStop: () -> Unit,
    onToggleThinking: () -> Unit,
    onToggleSearch: () -> Unit,
    onPickModel: (String, String) -> Unit,
    onOpenSettings: () -> Unit,
) {
    var text by rememberSaveable { mutableStateOf("") }
    var atts by remember { mutableStateOf<List<Att>>(emptyList()) }
    var loadingAtt by remember { mutableStateOf(false) }
    var showModelSheet by remember { mutableStateOf(false) }
    val isGemini = skin.style == ThemeStyle.GEMINI
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()

    var showAttachMenu by remember { mutableStateOf(false) }
    var showMediaPicker by remember { mutableStateOf(false) }
    var cameraUri by remember { mutableStateOf<android.net.Uri?>(null) }

    fun loadAttach(uri: android.net.Uri) {
        loadingAtt = true
        scope.launch {
            val res = AttachLoader.load(ctx, uri, settings.imageQuality)
            loadingAtt = false
            res.onSuccess { atts = atts + it }
            res.onFailure {
                android.widget.Toast.makeText(
                    ctx,
                    it.message ?: "读取失败",
                    android.widget.Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    val picker = androidx.activity.compose.rememberLauncherForActivityResult(
        contract = androidx.activity.result.contract.ActivityResultContracts.OpenDocument()
    ) { uri: android.net.Uri? ->
        if (uri != null) loadAttach(uri)
    }

    val takePicture = androidx.activity.compose.rememberLauncherForActivityResult(
        contract = androidx.activity.result.contract.ActivityResultContracts.TakePicture()
    ) { ok ->
        if (ok) cameraUri?.let { loadAttach(it) }
    }

    val mediaPermLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        contract = androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        if (grants.isNotEmpty() && grants.values.all { it }) {
            showMediaPicker = true
        } else {
            // 拒绝授权就退回系统文件选择器，附件功能不能因此断掉
            picker.launch(arrayOf("image/*"))
        }
    }

    fun launchCamera() {
        showAttachMenu = false
        runCatching {
            val dir = java.io.File(ctx.cacheDir, "camera").apply { mkdirs() }
            val f = java.io.File(dir, "shot_${System.currentTimeMillis()}.jpg")
            val uri = androidx.core.content.FileProvider.getUriForFile(
                ctx, "${ctx.packageName}.fileprovider", f
            )
            cameraUri = uri
            takePicture.launch(uri)
        }.onFailure {
            android.widget.Toast.makeText(
                ctx, "打不开相机", android.widget.Toast.LENGTH_SHORT
            ).show()
        }
    }

    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = skin.hpad)
            .padding(bottom = 10.dp)
            .imePadding()
            .navigationBarsPadding()
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(skin.inputRadius))
                .background(skin.inputBg)
                .then(
                    if (skin.inputBorder.alpha > 0f)
                        Modifier.border(1.dp, skin.inputBorder, RoundedCornerShape(skin.inputRadius))
                    else Modifier
                )
                .padding(start = 16.dp, end = 10.dp, top = 12.dp, bottom = 8.dp)
        ) {
            if (atts.isNotEmpty() || loadingAtt) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    atts.take(4).forEach { a ->
                        AttChip(a, skin) { atts = atts - a }
                    }
                    if (loadingAtt) {
                        Text(
                            "解析中…",
                            color = skin.faint,
                            fontSize = 11.sp,
                            modifier = Modifier.padding(8.dp),
                        )
                    }
                }
            }
            Row(verticalAlignment = Alignment.Bottom) {
                BasicTextField(
                    value = text,
                    onValueChange = { text = it },
                    modifier = Modifier
                        .weight(1f)
                        .padding(bottom = 8.dp),
                    textStyle = TextStyle(color = skin.text, fontSize = 15.sp, lineHeight = 22.sp),
                    cursorBrush = SolidColor(skin.accent),
                    maxLines = 6,
                    decorationBox = { inner ->
                        Box {
                            if (text.isEmpty()) {
                                Text(
                                    if (isGemini) "问问哦鲸鲸" else "发消息或按住说话",
                                    color = skin.inputHint,
                                    fontSize = 15.sp,
                                )
                            }
                            inner()
                        }
                    },
                )
            }

            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // 附件入口常驻在左边，跟发送按钮分开 ——
                // 之前两者共用一个位置，一有文字就变发送，图片根本加不进来
                Box(
                    Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .clickable { showAttachMenu = true },
                    contentAlignment = Alignment.Center,
                ) {
                    PlusIcon(skin.sub, 17.dp)
                }
                Spacer(Modifier.width(2.dp))

                MiniToggle(
                    active = settings.thinking,
                    skin = skin,
                    onClick = onToggleThinking,
                ) { c -> ThinkIcon(c, 15.dp) }
                Spacer(Modifier.width(2.dp))
                MiniToggle(
                    active = settings.searchOn,
                    skin = skin,
                    onClick = onToggleSearch,
                ) { c -> GlobeIcon(c, 15.dp) }

                Spacer(Modifier.width(6.dp))

                Row(
                    Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(9.dp))
                        .clickable { showModelSheet = true }
                        .padding(horizontal = 6.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        modelLabel(settings),
                        color = skin.sub,
                        fontSize = 11.5.sp,
                        maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    androidx.compose.material3.Icon(
                        Icons.Filled.ArrowDropDown, null,
                        tint = skin.faint,
                        modifier = Modifier.size(16.dp),
                    )
                }

                if (generating) {
                    Box(
                        Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(skin.accent)
                            .clickable { onStop() },
                        contentAlignment = Alignment.Center,
                    ) { StopIcon(Color.White, 14.dp) }
                } else {
                    val canSend = text.isNotBlank() || atts.isNotEmpty()
                    Box(
                        Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(
                                if (canSend) skin.accent
                                else if (isGemini) skin.inputBg.copy(alpha = 0.6f)
                                else skin.inputBg
                            )
                            .then(
                                if (canSend) Modifier.clickable {
                                    val t = text
                                    val a = atts
                                    text = ""
                                    atts = emptyList()
                                    onSend(t, a)
                                } else Modifier
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        ArrowUpIcon(if (canSend) Color.White else skin.faint, 17.dp)
                    }
                }
            }
        }
        if (sessionUsage.total > 0) {
            Text(
                buildString {
                    append(fmtTokens(sessionUsage.total))
                    append(" tokens")
                    if (sessionUsage.cost > 0) {
                        append(" · ¥").append(fmtCost(sessionUsage.cost))
                    }
                    append(" · 缓存 ").append((sessionUsage.cacheRate * 100).toInt()).append("%")
                },
                color = skin.faint,
                fontSize = 10.sp,
                modifier = Modifier.padding(top = 6.dp, start = 4.dp),
            )
        }
        if (!settings.ready) {
            Text(
                "还没配置 API Key，点右下角按钮或用右上角设置",
                color = skin.faint,
                fontSize = 11.sp,
                modifier = Modifier.padding(top = 6.dp, start = 4.dp),
            )
        }
    }

    if (showModelSheet) {
        ModelPickerSheet(
            settings = settings,
            skin = skin,
            onPick = { pid, m ->
                onPickModel(pid, m)
                showModelSheet = false
            },
            onDismiss = { showModelSheet = false },
        )
    }

    if (showAttachMenu) {
        AttachMenuSheet(
            onDismiss = { showAttachMenu = false },
            onCamera = { launchCamera() },
            onImage = {
                showAttachMenu = false
                if (com.xuanhong.whale.data.MediaLibrary.hasPermission(ctx)) {
                    showMediaPicker = true
                } else {
                    mediaPermLauncher.launch(
                        com.xuanhong.whale.data.MediaLibrary.requiredPermissions()
                    )
                }
            },
            onFile = {
                showAttachMenu = false
                picker.launch(
                    arrayOf(
                        "text/*",
                        "application/pdf",
                        "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                        "application/msword",
                        "application/octet-stream",
                    )
                )
            },
        )
    }

    if (showMediaPicker) {
        MediaPickerSheet(
            onDismiss = { showMediaPicker = false },
            onPick = { uri ->
                showMediaPicker = false
                loadAttach(uri)
            },
        )
    }
}

private fun modelLabel(s: Settings): String {
    val m = s.model.ifBlank { "未选模型" }
    if (s.providerId == "deepseek") return m
    val p = s.profiles.firstOrNull { it.id == s.providerId }
    val preset = com.xuanhong.whale.data.Presets.byIdOrGeneric(s.providerId)
    // 改过名就用自己的名字
    val short = if (p != null && p.name.isNotBlank() && p.name != preset.name) {
        p.name
    } else {
        preset.short.ifBlank { preset.name }
    }
    return "$short · $m"
}

private fun fmtTokens(n: Int): String = when {
    n >= 1_000_000 -> String.format(java.util.Locale.US, "%.2fM", n / 1_000_000.0)
    n >= 1000 -> String.format(java.util.Locale.US, "%.1fk", n / 1000.0)
    else -> n.toString()
}

private fun fmtCost(v: Double): String = when {
    v <= 0 -> "0"
    v < 0.0001 -> "<0.0001"
    v < 0.01 -> String.format(java.util.Locale.US, "%.4f", v)
    else -> String.format(java.util.Locale.US, "%.3f", v)
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun ModelPickerSheet(
    settings: Settings,
    skin: Skin,
    onPick: (String, String) -> Unit,
    onDismiss: () -> Unit,
) {
    androidx.compose.material3.ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = skin.sheetBg,
        dragHandle = null,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 18.dp)
                .padding(top = 18.dp, bottom = 20.dp)
        ) {
            Text("选择模型", color = skin.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(4.dp))
            Text(
                "可以跨服务商切换，端点和 Key 会一起换。",
                color = skin.faint, fontSize = 11.sp,
            )
            Spacer(Modifier.height(10.dp))

            Column(
                Modifier
                    .heightIn(max = 440.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                settings.profiles.forEach { p ->
                    val hasKey = if (p.id == settings.providerId) {
                        settings.apiKey.isNotBlank()
                    } else {
                        p.apiKey.isNotBlank()
                    }
                    // 档案里的名字优先，内置服务商改名后也能生效
                    val label = p.name.ifBlank {
                        com.xuanhong.whale.data.Presets.byIdOrGeneric(p.id).name
                    }
                    Row(
                        Modifier.padding(top = 12.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(label, color = skin.sub, fontSize = 11.5.sp, fontWeight = FontWeight.Medium)
                        Spacer(Modifier.width(6.dp))
                        if (!hasKey) {
                            Text("未配 Key", color = skin.faint, fontSize = 9.5.sp)
                        }
                    }
                    val models = p.displayModels()
                    models.forEach { m ->
                        val active = settings.providerId == p.id && settings.model == m
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (active) skin.accentSoft else Color.Transparent)
                                .clickable { onPick(p.id, m) }
                                .padding(horizontal = 10.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                m,
                                color = if (active) skin.accent else skin.text,
                                fontSize = 13.sp,
                                maxLines = 1,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            if (active) {
                                androidx.compose.material3.Icon(
                                    Icons.Filled.Check, null,
                                    tint = skin.accent,
                                    modifier = Modifier.size(15.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AttChip(a: Att, skin: Skin, onRemove: () -> Unit) {
    Row(
        Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (skin.style == ThemeStyle.GEMINI) Color.White else skin.bgColor)
            .border(0.8.dp, skin.chipBorder, RoundedCornerShape(10.dp))
            .padding(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val bmp = if (a.kind == "image") remember(a.dataUrl) { decodeDataUrl(a.dataUrl) } else null
        if (bmp != null) {
            androidx.compose.foundation.Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = null,
                modifier = Modifier
                    .size(56.dp)
                    .clip(RoundedCornerShape(10.dp)),
                contentScale = androidx.compose.ui.layout.ContentScale.Crop,
            )
        } else {
            Text(
                if (a.kind == "image") "🖼" else "📄",
                fontSize = 15.sp,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
        }
        Spacer(Modifier.width(5.dp))
        Text(
            a.name.take(14),
            color = skin.chipText,
            fontSize = 10.5.sp,
            maxLines = 1,
        )
        Spacer(Modifier.width(4.dp))
        Box(
            Modifier
                .size(20.dp)
                .clip(CircleShape)
                .clickable { onRemove() },
            contentAlignment = Alignment.Center,
        ) {
            Text("×", color = skin.faint, fontSize = 14.sp)
        }
    }
}

@Composable
private fun PlusIcon(tint: Color, size: androidx.compose.ui.unit.Dp) {
    androidx.compose.foundation.Canvas(Modifier.size(size)) {
        val u = this.size.minDimension / 24f
        val w = 2.1f * u
        val cap = androidx.compose.ui.graphics.StrokeCap.Round
        drawLine(
            tint,
            start = androidx.compose.ui.geometry.Offset(12f * u, 5.5f * u),
            end = androidx.compose.ui.geometry.Offset(12f * u, 18.5f * u),
            strokeWidth = w, cap = cap,
        )
        drawLine(
            tint,
            start = androidx.compose.ui.geometry.Offset(5.5f * u, 12f * u),
            end = androidx.compose.ui.geometry.Offset(18.5f * u, 12f * u),
            strokeWidth = w, cap = cap,
        )
    }
}

@Composable
private fun ArrowUpIcon(tint: Color, size: androidx.compose.ui.unit.Dp) {
    androidx.compose.foundation.Canvas(Modifier.size(size)) {
        val u = this.size.minDimension / 24f
        val p = androidx.compose.ui.graphics.Path().apply {
            moveTo(12f * u, 4.4f * u)
            lineTo(12f * u, 19.4f * u)
            moveTo(5.2f * u, 11.2f * u)
            lineTo(12f * u, 4.4f * u)
            lineTo(18.8f * u, 11.2f * u)
        }
        drawPath(
            p, tint,
            style = androidx.compose.ui.graphics.drawscope.Stroke(
                width = 2.2f * u,
                cap = androidx.compose.ui.graphics.StrokeCap.Round,
                join = androidx.compose.ui.graphics.StrokeJoin.Round,
            )
        )
    }
}
