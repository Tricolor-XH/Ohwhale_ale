package com.xuanhong.whale.vm

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.xuanhong.whale.data.ApiFailure
import com.xuanhong.whale.data.Att
import com.xuanhong.whale.data.Branches
import com.xuanhong.whale.data.ChatApi
import com.xuanhong.whale.data.ChatRequestConfig
import com.xuanhong.whale.data.Conversation
import com.xuanhong.whale.data.HistoryStore
import com.xuanhong.whale.data.Msg
import com.xuanhong.whale.data.Presets
import com.xuanhong.whale.data.SearchConfig
import com.xuanhong.whale.data.Settings
import com.xuanhong.whale.data.MemoryStore
import com.xuanhong.whale.data.SettingsStore
import com.xuanhong.whale.data.Source
import com.xuanhong.whale.data.Usage
import com.xuanhong.whale.data.VersionInfo
import com.xuanhong.whale.data.activateProfile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class ChatViewModel(app: Application) : AndroidViewModel(app) {

    val store = SettingsStore(app)
    private val historyStore = HistoryStore(app)
    private val appCtx = app.applicationContext

    /**
     * 模型调 memory 工具时执行的实际动作。
     * 放在这里是因为 ChatApi 拿不到 Context，而读写文件需要它。
     */
    private val applyMemory: suspend (String, String) -> String = { action, content ->
        when (action) {
            "read" -> MemoryStore.read(appCtx).ifBlank { "（记忆是空的）" }

            "write" -> {
                val willTruncate = content.trim().length > MemoryStore.MAX_CHARS
                MemoryStore.write(appCtx, content).fold(
                    onSuccess = {
                        val len = MemoryStore.read(appCtx).length
                        if (willTruncate) {
                            // 不能让模型以为整段都写进去了
                            "已覆盖记忆，但内容超过 ${MemoryStore.MAX_CHARS} 字，只保留了前 $len 字。"
                        } else {
                            "已覆盖记忆，现在共 $len 字。"
                        }
                    },
                    onFailure = { "写入失败：${it.message}" },
                )
            }

            "append" -> {
                val before = MemoryStore.read(appCtx).length
                MemoryStore.append(appCtx, content).fold(
                    onSuccess = {
                        val after = MemoryStore.read(appCtx).length
                        when {
                            after <= before ->
                                "追加失败：记忆已满（${MemoryStore.MAX_CHARS} 字），这条没有写进去。" +
                                    "请先用 write 精简整份再追加。"
                            after >= MemoryStore.MAX_CHARS ->
                                "已追加，但已到 ${MemoryStore.MAX_CHARS} 字上限，末尾被截断了。" +
                                    "现在共 $after 字，建议精简。"
                            else -> "已追加，现在共 $after 字。"
                        }
                    },
                    onFailure = { "写入失败：${it.message}" },
                )
            }

            else -> "未知动作：$action"
        }
    }

    /**
     * 整个会话，含所有分支。
     * UI 只读 [messages]——那是当前选中的那一条路径。
     */
    var session by mutableStateOf(Conversation())
        private set

    private var pathFrom: Conversation? = null
    private var pathCache: List<Msg> = emptyList()

    /** 当前分支的可视消息 */
    val messages: List<Msg>
        get() {
            val s = session
            if (pathFrom !== s) {
                pathFrom = s
                pathCache = Branches.path(s)
            }
            return pathCache
        }

    private var verFrom: Conversation? = null
    private var verCache: Map<String, VersionInfo> = emptyMap()

    /** 每个节点在同父兄弟里的位置，供 ‹2/3› 切换器使用 */
    val versions: Map<String, VersionInfo>
        get() {
            val s = session
            if (verFrom !== s) {
                verFrom = s
                verCache = Branches.versions(s)
            }
            return verCache
        }

    var conversations by mutableStateOf<List<Conversation>>(emptyList())
        private set

    var currentId by mutableStateOf<String?>(null)
        private set

    var generating by mutableStateOf(false)
        private set

    /** 生成过程中的阶段提示，例如「正在联网搜索…」 */
    var phase by mutableStateOf("")
        private set

    var toast by mutableStateOf<String?>(null)

    var balance by mutableStateOf<com.xuanhong.whale.data.Balance?>(null)
        private set
    var balanceLoading by mutableStateOf(false)
        private set
    var balanceError by mutableStateOf<String?>(null)
        private set

    private var job: Job? = null

    /** 正在生成的那条 assistant 消息，停止时要知道标记谁 */
    private var activeId: String? = null

    init {
        viewModelScope.launch {
            conversations = historyStore.load().sortedByDescending { it.updatedAt }
            if (session.messages.isEmpty()) newChat()
        }
    }

    // ---------------- 会话管理 ----------------

    fun newChat() {
        stop()
        currentId = null
        session = Conversation()
        phase = ""
    }

    fun open(id: String) {
        val c = conversations.firstOrNull { it.id == id } ?: return
        stop()
        currentId = c.id
        session = Branches.normalize(c)
        phase = ""
    }

    fun delete(id: String) {
        conversations = conversations.filterNot { it.id == id }
        if (currentId == id) newChat()
        persist()
    }

    private fun persist() {
        val id = currentId ?: return
        if (session.messages.isEmpty()) return
        // 流式中的半成品不写盘，下次打开看不到卡住的转圈
        val clean = session.messages.map { if (it.streaming) it.copy(streaming = false) else it }
        val title = Branches.path(session).firstOrNull { it.role == "user" }
            ?.content?.take(24)?.replace("\n", " ")?.ifBlank { "新对话" } ?: "新对话"
        val conv = session.copy(
            id = id,
            title = title,
            messages = clean,
            updatedAt = System.currentTimeMillis(),
        )
        session = conv
        conversations = (conversations.filterNot { it.id == id } + conv)
            .sortedByDescending { it.updatedAt }
        viewModelScope.launch { historyStore.save(conversations) }
    }

    // ---------------- 发送与生成 ----------------

    fun stop() {
        val id = activeId
        job?.cancel()
        job = null
        ChatApi.cancelActive()
        if (id != null) {
            patch(id) {
                val had = it.content.isNotBlank() || it.reasoning.isNotBlank()
                it.copy(
                    streaming = false,
                    // 有内容才能续写；什么都没有的停止没有意义
                    stopped = had,
                    error = it.error && !had,
                )
            }
        }
        activeId = null
        generating = false
        phase = ""
        persist()
    }

    fun send(text: String, atts: List<Att> = emptyList()) {
        val input = text.trim()
        if ((input.isEmpty() && atts.isEmpty()) || generating) return
        if (!store.state.value.ready) {
            toast = "先去设置里填 API Key"
            return
        }
        askUnder(messages.lastOrNull()?.id, input, atts)
    }

    /** 在 parentId 下挂一条 user + 一条空 assistant，然后开始生成 */
    private fun askUnder(parentId: String?, text: String, atts: List<Att>) {
        if (currentId == null) currentId = Msg.newId()
        val user = Msg(role = "user", content = text.trim(), atts = atts)
        val assistant = Msg(role = "assistant", content = "", streaming = true)
        session = Branches.append(session, parentId, listOf(user, assistant))
        generate(assistant.id, continuation = false)
    }

    /** 给某个提问再生成一个回答：挂在同一个 user 下面，成为兄弟分支 */
    fun regenerate(assistantId: String) {
        if (generating) return
        val m = session.messages.firstOrNull { it.id == assistantId } ?: return
        if (m.role != "assistant") return
        val userId = m.parentId ?: return
        if (!store.state.value.ready) {
            toast = "先去设置里填 API Key"
            return
        }
        if (currentId == null) currentId = Msg.newId()
        val assistant = Msg(role = "assistant", content = "", streaming = true)
        session = Branches.append(session, userId, listOf(assistant))
        generate(assistant.id, continuation = false)
    }

    /** 改提问：原提问留在树里，新提问成为它的兄弟分支 */
    fun editMessage(userId: String, newText: String) {
        if (generating) return
        val m = session.messages.firstOrNull { it.id == userId } ?: return
        if (m.role != "user") return
        val t = newText.trim()
        if (t.isBlank() || t == m.content) return
        if (!store.state.value.ready) {
            toast = "先去设置里填 API Key"
            return
        }
        askUnder(m.parentId, t, m.atts)
    }

    /** 停止过或写满上下文之后，接着往下写；原内容保留，新内容追加在后面 */
    fun continueReply(assistantId: String) {
        if (generating) return
        val m = session.messages.firstOrNull { it.id == assistantId } ?: return
        if (m.role != "assistant" || m.content.isBlank()) return
        if (!store.state.value.ready) {
            toast = "先去设置里填 API Key"
            return
        }
        generate(assistantId, continuation = true)
    }

    fun switchVersion(msgId: String) {
        if (generating) return
        session = Branches.select(session, msgId)
        persist()
    }

    /** 按 id 就地改一条消息。流式更新走这里，避免整表重建。 */
    private fun patch(id: String, f: (Msg) -> Msg) {
        val s = session
        val idx = s.messages.indexOfFirst { it.id == id }
        if (idx < 0) return
        val list = s.messages.toMutableList()
        list[idx] = f(list[idx])
        session = s.copy(messages = list)
    }

    private fun generate(assistantId: String, continuation: Boolean) {
        val s = store.state.value
        val baseContent = if (continuation) {
            session.messages.firstOrNull { it.id == assistantId }?.content.orEmpty()
        } else ""
        val baseReasoning = if (continuation) {
            session.messages.firstOrNull { it.id == assistantId }?.reasoning.orEmpty()
        } else ""

        patch(assistantId) {
            it.copy(streaming = true, error = false, stopped = false, finishReason = "")
        }

        generating = true
        activeId = assistantId

        job = viewModelScope.launch {
            val primary = ChatRequestConfig(
                baseUrl = s.baseUrl,
                apiKey = s.apiKey,
                model = s.model,
                systemPrompt = s.systemPrompt,
                temperature = s.temperature,
                thinking = s.thinking,
                effort = s.reasonEffort,
                reasonFormat = s.reasonFormat,
                search = buildSearchConfig(s),
                memoryOn = s.memoryOn,
                memoryInject = s.memoryInject,
                memoryText = if (s.memoryOn && s.memoryInject) MemoryStore.read(appCtx) else "",
                // 工具调用总开关关掉时，记忆只读：内容照常注入，但不给写入口
                memoryApply = if (s.memoryOn && s.toolCalls) applyMemory else null,
                memoryRead = if (s.memoryOn && s.memoryInject) {
                    { MemoryStore.read(appCtx) }
                } else {
                    null
                },
            )
            val fbOfficial = s.fbProviderId == "deepseek" || s.fbBaseUrl.contains("api.deepseek.com")
            val fallback = if (s.fbReady) ChatRequestConfig(
                baseUrl = s.fbBaseUrl,
                apiKey = s.fbApiKey,
                model = s.fbModel,
                systemPrompt = s.systemPrompt,
                temperature = s.temperature,
                thinking = s.thinking,
                effort = s.reasonEffort,
                reasonFormat = s.reasonFormat,
                // 备用通道一律走本地 function calling，服务端工具只认 deepseek-flash
                search = primary.search?.let { cfg ->
                    SearchConfig(
                        mode = "function",
                        engine = cfg.engine.ifBlank { "deepseek" },
                        key = cfg.key,
                        baseUrl = cfg.baseUrl,
                        fallbackKey = if (fbOfficial) s.fbApiKey else "",
                    )
                },
                memoryOn = s.memoryOn,
                memoryInject = s.memoryInject,
                memoryText = if (s.memoryOn && s.memoryInject) MemoryStore.read(appCtx) else "",
                memoryApply = if (s.memoryOn && s.toolCalls) applyMemory else null,
                memoryRead = if (s.memoryOn && s.memoryInject) {
                    { MemoryStore.read(appCtx) }
                } else {
                    null
                },
            ) else null
            val attempts = listOfNotNull(primary, fallback)

            // 上下文取到这条 assistant 的祖先链；续写时把自己也带上，当已写好的前缀
            val ctx = Branches.pathTo(session, assistantId).let {
                if (continuation) it else it.dropLast(1)
            }

            phase = when {
                primary.search != null && s.thinking -> "正在深度思考…"
                primary.search != null -> "正在生成…"
                s.thinking -> "正在深度思考…"
                else -> "正在生成…"
            }

            val contentBuf = StringBuilder()
            val reasonBuf = StringBuilder()
            var renderedLen = 0
            var renderedReasonLen = 0
            var usedNote = ""
            var finish: String? = null

            val ticker = launch(Dispatchers.Main) {
                while (isActive) {
                    delay(55)
                    if (contentBuf.length != renderedLen || reasonBuf.length != renderedReasonLen) {
                        patch(assistantId) {
                            it.copy(
                                content = baseContent + contentBuf,
                                reasoning = baseReasoning + reasonBuf,
                            )
                        }
                        renderedLen = contentBuf.length
                        renderedReasonLen = reasonBuf.length
                    }
                }
            }

            var fatal: Throwable? = null
            var sources: List<Source> = emptyList()
            var gotUsage: Usage? = null

            try {
                for (i in attempts.indices) {
                    val cfg = attempts[i]
                    contentBuf.setLength(0)
                    reasonBuf.setLength(0)
                    try {
                        ChatApi.stream(
                            cfg = cfg,
                            history = ctx,
                            onDelta = { d -> contentBuf.append(d) },
                            onReasoning = { r -> reasonBuf.append(r) },
                            onStatus = { st ->
                                viewModelScope.launch(Dispatchers.Main) { phase = st }
                            },
                            onSources = { got -> sources = got },
                            onUsage = { u -> gotUsage = u },
                            onFinish = { f -> finish = f },
                            continuation = continuation,
                        )
                        fatal = null
                        if (i > 0) usedNote = "主通道不可用，本条由备用通道 ${cfg.model} 生成"
                        break
                    } catch (ce: kotlinx.coroutines.CancellationException) {
                        throw ce
                    } catch (e: Throwable) {
                        fatal = e
                        val hasOutput = contentBuf.isNotEmpty() || reasonBuf.isNotEmpty()
                        // 只有「换个通道可能有用」且还没吐出内容时才接管，否则直接报错
                        val canFailover = (e as? ApiFailure)?.failoverWorthy == true
                        if (i < attempts.lastIndex && canFailover && !hasOutput) {
                            phase = "主通道不可用，切换备用通道…"
                            continue
                        }
                        break
                    }
                }

                if (fatal == null) {
                    patch(assistantId) {
                        it.copy(
                            content = baseContent + contentBuf,
                            reasoning = baseReasoning + reasonBuf,
                            streaming = false,
                            sources = if (sources.isNotEmpty()) sources else it.sources,
                            note = usedNote,
                            usage = gotUsage,
                            finishReason = finish.orEmpty(),
                            // 写满上下文也算可续写，跟用户主动停止同等对待
                            stopped = finish == "length",
                        )
                    }
                } else {
                    val msg = (fatal as? ApiFailure)?.let { "${it.label}：${it.message}" }
                        ?: fatal?.message ?: "未知错误"
                    patch(assistantId) {
                        val had = (baseContent + contentBuf).isNotBlank()
                        it.copy(
                            content = if (had) baseContent + contentBuf else msg,
                            reasoning = baseReasoning + reasonBuf,
                            streaming = false,
                            error = !had,
                            note = usedNote,
                        )
                    }
                }
            } finally {
                ticker.cancel()
                generating = false
                phase = ""
                if (activeId == assistantId) activeId = null
                persist()
            }
        }
    }

    /**
     * 联网策略：
     *  - DeepSeek 官方 + deepseek-flash → 服务端工具，模型自己决定搜不搜
     *  - 其它模型 → 本地 function calling，搜索后端仍可指向 DeepSeek 官方 Search API
     */
    private fun buildSearchConfig(s: Settings): SearchConfig? {
        if (!s.searchOn || s.searchEngine == "off") return null
        // 「允许模型调用工具」是总闸：关掉之后连服务端内置搜索也不该发出去
        if (!s.toolCalls) return null
        val official = s.providerId == "deepseek" || s.baseUrl.contains("api.deepseek.com")
        val serverCapable = official && s.model.startsWith("deepseek-flash")
        if (serverCapable) {
            return SearchConfig(mode = "server", engine = "deepseek", key = "", baseUrl = "")
        }

        // 走本地 function calling 的前提是真有一个能用的搜索 Key。
        // 没有 Key 还把 tools 声明发出去，模型会去调一个注定失败的工具，
        // 顺带被带进工具调用分支——gpt-oss 这类严格遵循 Harmony 格式的模型
        // 一旦输出畸形，llama.cpp 直接把整轮丢掉（报 peg-native 错）。
        val usableKey = s.searchKey.ifBlank { if (official) s.apiKey else "" }
        if (usableKey.isBlank()) return null

        // 用户手动关掉工具调用时，同样只发纯文本请求
        if (!s.toolCalls) return null

        return SearchConfig(
            mode = "function",
            engine = s.searchEngine,
            key = s.searchKey,
            baseUrl = s.searchBaseUrl,
            fallbackKey = if (official) s.apiKey else "",
        )
    }

    fun clearAll() {
        conversations = emptyList()
        newChat()
        viewModelScope.launch { historyStore.save(emptyList()) }
    }

    fun modelList(): List<String> {
        val s = store.state.value
        val preset = Presets.byIdOrGeneric(s.providerId)
        return (preset.models + s.model).filter { it.isNotBlank() }.distinct()
    }

    /** 跨服务商切换模型：整份配置（端点 / Key / 模型）随之切换 */
    fun switchModel(providerId: String, model: String) {
        store.update { s ->
            if (providerId == s.providerId) {
                s.copy(model = model)
            } else {
                s.activateProfile(providerId).copy(model = model)
            }
        }
    }

    fun switchProvider(providerId: String) {
        store.update { it.activateProfile(providerId) }
    }

    /** 新增一个空白自定义服务商并切过去 */
    fun addCustomProvider() {
        store.update { s ->
            val n = s.profiles.count { it.custom } + 1
            val p = com.xuanhong.whale.data.newCustomProfile(n)
            s.copy(
                providerId = p.id,
                baseUrl = "",
                apiKey = "",
                model = "",
                profiles = s.profiles + p,
            )
        }
    }

    /** 删除服务商。若删的是当前用的，先切到别的再删，避免被 withActiveProfile 复活。 */
    fun removeProvider(id: String) {
        store.update { s ->
            var cur = s
            if (s.providerId == id) {
                val fallback = s.profiles.firstOrNull { it.id != id } ?: return@update s
                cur = s.copy(
                    providerId = fallback.id,
                    baseUrl = fallback.baseUrl,
                    apiKey = fallback.apiKey,
                    model = fallback.lastModel.ifBlank {
                        fallback.displayModels().firstOrNull().orEmpty()
                    },
                )
            }
            cur.copy(profiles = cur.profiles.filterNot { it.id == id })
        }
    }

    fun renameProvider(id: String, name: String) {
        store.update { s ->
            s.copy(profiles = s.profiles.map { if (it.id == id) it.copy(name = name) else it })
        }
    }

    /** 增删某个服务商下自定义的模型名 */
    fun addModel(providerId: String, model: String) {
        val m = model.trim()
        if (m.isBlank()) return
        store.update { s ->
            val target = s.profiles.firstOrNull { it.id == providerId }
            val current = target?.models ?: Presets.byIdOrGeneric(providerId).models
            if (current.contains(m)) s
            else s.copy(
                profiles = s.profiles.map {
                    if (it.id == providerId) it.copy(models = current + m) else it
                }
            )
        }
    }

    fun removeModel(providerId: String, model: String) {
        store.update { s ->
            s.copy(
                profiles = s.profiles.map {
                    if (it.id == providerId) it.copy(models = it.models - model) else it
                }
            )
        }
    }

    var modelsLoading by mutableStateOf(false)
        private set

    /** 从当前服务商的 /models 拉一遍可用模型，合并进它的列表（不覆盖手填的） */
    fun fetchModels() {
        if (modelsLoading) return
        val s = store.state.value
        if (s.baseUrl.isBlank()) {
            toast = "先填 Base URL 再获取"
            return
        }
        modelsLoading = true
        viewModelScope.launch {
            runCatching { ChatApi.fetchModels(s.baseUrl, s.apiKey) }
                .onSuccess { list ->
                    store.update { st ->
                        val mine = st.profiles.firstOrNull { it.id == st.providerId }?.models.orEmpty()
                        st.copy(
                            profiles = st.profiles.map {
                                if (it.id == st.providerId) {
                                    it.copy(models = (mine + list).distinct())
                                } else {
                                    it
                                }
                            }
                        )
                    }
                    toast = "拿到 ${list.size} 个模型"
                }
                .onFailure { e ->
                    toast = (e as? ApiFailure)?.message ?: e.message ?: "获取失败"
                }
            modelsLoading = false
        }
    }

    fun refreshBalance() {
        val s = store.state.value
        if (!s.baseUrl.contains("deepseek.com")) {
            balance = null
            return
        }
        if (s.apiKey.isBlank()) {
            balance = null
            return
        }
        balanceLoading = true
        viewModelScope.launch {
            runCatching { ChatApi.fetchBalance(s.baseUrl, s.apiKey) }
                .onSuccess {
                    balance = it
                    balanceError = null
                }
                .onFailure {
                    balanceError = it.message?.take(90) ?: "查询失败"
                }
            balanceLoading = false
        }
    }
}
