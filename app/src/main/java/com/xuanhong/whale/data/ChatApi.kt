package com.xuanhong.whale.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit

/**
 * OpenAI 兼容的对话客户端。支持三种进阶能力：
 *  1. 思考模式：按服务商推断参数格式（deepseek / openrouter / openai / qwen）
 *  2. 联网：DeepSeek 走服务端工具 deepseek_web_search；其它模型走本地 function calling
 *  3. 多模态：图片以 base64 data URL 放进 content 数组
 */
object ChatApi {

    /**
     * 一次回复里最多几轮工具调用。
     * 每一轮都可能调多个工具，所以 8 轮足够拆解复杂问题；
     * 再高只是给模型更多机会绕圈子，也会显著拉长等待。
     */
    private const val MAX_TOOL_ROUNDS = 8

    /** 最近一次真实发出的请求，供调试查看（Key 已脱敏、base64 已省略） */
    @Volatile
    var lastDebug: RequestDebug? = null
        private set

    /** 正在执行的请求，点「停止」时真正把它掐掉，而不是让它在后台跑完 */
    @Volatile
    private var activeCall: okhttp3.Call? = null

    fun cancelActive() {
        activeCall?.cancel()
    }

    private val prettyJson = Json { prettyPrint = true }

    private fun mask(key: String): String =
        if (key.length <= 10) "***" else key.take(6) + "…" + key.takeLast(4)

    private fun shrinkImages(body: String): String =
        Regex("\"data:([a-z]+/[a-z0-9.+-]+);base64,([A-Za-z0-9+/=]{80,})\"")
            .replace(body) { m ->
                val mime = m.groupValues[1]
                val len = m.groupValues[2].length
                "\"data:$mime;base64,<已省略 $len 字符>\""
            }

    private val json = Json { ignoreUnknownKeys = true; isLenient = true; encodeDefaults = true }

    val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(300, TimeUnit.SECONDS)
            .writeTimeout(180, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()
    }

    private fun endpoint(baseUrl: String): String {
        val b = baseUrl.trim().trimEnd('/')
        return if (b.endsWith("/chat/completions")) b else "$b/chat/completions"
    }

    // ---------------------------------------------------------------- 主入口

    suspend fun stream(
        cfg: ChatRequestConfig,
        history: List<Msg>,
        onDelta: (String) -> Unit,
        onReasoning: (String) -> Unit,
        onStatus: (String) -> Unit = {},
        onSources: (List<Source>) -> Unit = {},
        onUsage: (Usage) -> Unit = {},
        /** 结束原因：stop / length / content_filter / tool_calls，流没正常结束则为 null */
        onFinish: (String?) -> Unit = {},
        /** 续写模式：把最后一条 assistant 当作已写好的前缀，让模型接着往下写 */
        continuation: Boolean = false,
    ): String = withContext(Dispatchers.IO) {

        val msgs = mutableListOf<JsonObject>()
        val sys = buildSystemPrompt(cfg)
        if (sys.isNotBlank()) {
            msgs.add(buildJsonObject {
                put("role", "system")
                put("content", sys)
            })
        }
        history.forEach { m ->
            if (m.role != "user" && m.role != "assistant") return@forEach
            if (m.content.isBlank() && m.atts.isEmpty()) return@forEach
            msgs.add(buildMessage(m))
        }

        // 前缀续写：DeepSeek 官方认 prefix 字段，其它服务商靠上下文自然接续
        if (continuation && msgs.size > 1) {
            val last = msgs.last()
            if (last["role"].strOrNull() == "assistant") {
                val patched = last.toMutableMap()
                patched["prefix"] = JsonPrimitive(true)
                msgs[msgs.lastIndex] = JsonObject(patched)
            }
        }

        val answer = StringBuilder()
        val allSources = mutableListOf<Source>()
        var totalUsage: Usage? = null
        var round = 0

        var lastFinish: String? = null

        while (round < MAX_TOOL_ROUNDS) {
            round++

            // 上一轮的工具可能刚改过记忆。每轮重建 system，
            // 否则模型手里是第一次请求时的旧快照，容易在过时内容上做决定
            if (cfg.memoryOn && cfg.memoryInject) {
                val fresh = cfg.memoryRead?.invoke() ?: cfg.memoryText
                val sys = buildSystemPrompt(cfg.copy(memoryText = fresh))
                if (sys.isNotBlank()) {
                    val idx = msgs.indexOfFirst { it["role"].strOrNull() == "system" }
                    val obj = buildJsonObject {
                        put("role", "system")
                        put("content", sys)
                    }
                    if (idx >= 0) msgs[idx] = obj else msgs.add(0, obj)
                }
            }

            val res = streamOnce(cfg, msgs, onDelta, onReasoning, onStatus)
            answer.append(res.text)
            res.usage?.let { totalUsage = totalUsage?.plus(it) ?: it }
            lastFinish = res.finishReason

            if (res.toolCalls.isEmpty()) break

            // 回填 assistant 的 tool_calls，再执行工具
            msgs.add(buildJsonObject {
                put("role", "assistant")
                put("content", JsonNull)
                putJsonArray("tool_calls") {
                    res.toolCalls.forEach { tc ->
                        addJsonObject {
                            put("id", tc.id)
                            put("type", "function")
                            putJsonObject("function") {
                                put("name", tc.name)
                                val args = tc.args.toString()
                                put("arguments", if (args.isBlank()) "{}" else args)
                            }
                        }
                    }
                }
            })

            res.toolCalls.forEach { tc ->
                val output = runTool(tc, cfg, onStatus, allSources)
                msgs.add(buildJsonObject {
                    put("role", "tool")
                    put("tool_call_id", tc.id)
                    put("content", output)
                })
            }
        }

        // 轮数用完时模型还想继续调工具，得让用户知道这不是完整回答
        if (lastFinish == "tool_calls") {
            val tip = "\n\n（工具调用轮数已达上限，回答可能没说完，可以再发一条「继续」。）"
            answer.append(tip)
            onDelta(tip)
        }

        if (allSources.isNotEmpty()) onSources(allSources)
        totalUsage?.let { onUsage(it) }
        onFinish(lastFinish)
        answer.toString()
    }

    // ---------------------------------------------------------------- 构建消息

    /**
     * system prompt 拼装。
     * 开了记忆就在末尾附一份当前内容 —— 模型每轮都能直接看到记过什么，
     * 不用先调一次工具去读，省一轮往返。
     */
    private fun buildSystemPrompt(cfg: ChatRequestConfig): String = buildString {
        if (cfg.systemPrompt.isNotBlank()) append(cfg.systemPrompt)

        // 声明了 memory 工具才允许模型改。
        // DeepSeek 服务端搜索模式下工具数组不能混装，那种模式等于没有记忆工具，
        // prompt 的口径必须跟着改，不然模型会去调一个不存在的工具
        val toolReady = cfg.memoryApply != null && cfg.search?.mode != "server"

        if (cfg.memoryOn && cfg.memoryInject) {
            if (isNotEmpty()) append("\n\n")
            // 用正文里不容易出现的分隔符，记忆内容本身顶不掉块的边界
            append("<<<MEMORY>>>\n")
            append(cfg.memoryText.ifBlank { "（还没有记录）" })
            append("\n<<<END MEMORY>>>\n")
            when {
                toolReady ->
                    append("以上是你之前记下的内容，每轮都会带上。用户提到值得长期保留的信息")
                        .append("（称呼、偏好、正在做的项目、明确要求你记住的事）时，用 memory 工具更新：")
                        .append("write 覆盖整份（要先把旧内容合并进去），append 追加一条。不要记录一次性的闲聊。")
                cfg.memoryApply != null ->
                    append("以上是你之前记下的内容。当前模式下没有记忆工具，本轮只读，不要尝试修改。")
                else ->
                    append("以上是你之前记下的内容。工具调用已关闭，本轮只读，不要尝试修改。")
            }
        } else if (cfg.memoryOn && toolReady) {
            if (isNotEmpty()) append("\n\n")
            // 关掉了自动注入。告诉模型记忆还在，需要时自己去读，
            // 否则它会在看不到旧内容的情况下 append，越堆越乱
            append("你有一份长期记忆，但这一轮没有自动带进上下文。")
            append("需要回忆时用 memory 工具 read 查看；要修改也先 read，再决定 write 还是 append。")
        } else if (cfg.memoryOn) {
            if (isNotEmpty()) append("\n\n")
            append("（长期记忆这一轮没有带进上下文，当前模式下也没有读取它的工具。）")
        }
    }

    private fun buildMessage(m: Msg): JsonObject {
        val images = m.atts.filter { it.kind == "image" && it.dataUrl.isNotBlank() }
        val docText = m.atts.filter { it.kind == "text" && it.text.isNotBlank() }

        val bodyText = buildString {
            docText.forEach { a ->
                append("【文件：${a.name}】\n")
                append(a.text.take(20000))
                append("\n【文件结束】\n\n")
            }
            append(m.content)
        }

        return buildJsonObject {
            put("role", m.role)
            if (images.isEmpty()) {
                put("content", bodyText)
            } else {
                putJsonArray("content") {
                    addJsonObject {
                        put("type", "text")
                        put("text", if (bodyText.isBlank()) "请看这张图" else bodyText)
                    }
                    images.forEach { img ->
                        addJsonObject {
                            put("type", "image_url")
                            putJsonObject("image_url") {
                                put("url", img.dataUrl)
                                put("detail", "high")
                            }
                        }
                    }
                }
            }
        }
    }

    // ---------------------------------------------------------------- 单轮请求

    private class ToolCallAcc {
        var id: String = ""
        var name: String = ""
        val args = StringBuilder()
    }

    private class OnceResult(
        val text: String,
        val toolCalls: List<ToolCallAcc>,
        val usage: Usage?,
        val finishReason: String?,
    )

    private fun streamOnce(
        cfg: ChatRequestConfig,
        msgs: List<JsonObject>,
        onDelta: (String) -> Unit,
        onReasoning: (String) -> Unit,
        onStatus: (String) -> Unit,
    ): OnceResult {

        val payload = buildJsonObject {
            put("model", cfg.model)
            put("stream", true)
            put("temperature", cfg.temperature.toDouble())
            put("messages", JsonArray(msgs))
            putJsonObject("stream_options") { put("include_usage", true) }
            applyThinking(cfg, this)
            applyTools(cfg, this)
        }

        val req = Request.Builder()
            .url(endpoint(cfg.baseUrl))
            .addHeader("Authorization", "Bearer ${cfg.apiKey}")
            .addHeader("Content-Type", "application/json")
            .addHeader("Accept", "text/event-stream")
            .addHeader("HTTP-Referer", "https://localhost/whale")
            .addHeader("X-Title", "Whale Chat")
            .post(payload.toString().toRequestBody("application/json".toMediaType()))
            .build()

        // 记录真实请求，供设置页查看
        val bodyStr = payload.toString()
        val pretty = runCatching {
            prettyJson.encodeToString(
                kotlinx.serialization.json.JsonElement.serializer(),
                json.parseToJsonElement(bodyStr)
            )
        }.getOrDefault(bodyStr)
        lastDebug = RequestDebug(
            url = endpoint(cfg.baseUrl),
            headers = buildString {
                append("Authorization: Bearer ***").append(mask(cfg.apiKey)).append('\n')
                append("Content-Type: application/json\n")
                append("Accept: text/event-stream\n")
                append("HTTP-Referer: https://localhost/whale\n")
                append("X-Title: Whale Chat")
            },
            body = shrinkImages(pretty).let {
                if (it.length > 30000) it.take(30000) + "\n…（已截断，完整 ${it.length} 字符）" else it
            },
            ts = System.currentTimeMillis(),
        )

        val sb = StringBuilder()
        val toolMap = LinkedHashMap<Int, ToolCallAcc>()
        var streamError: String? = null
        var usage: Usage? = null
        var sawDone = false
        var finishReason: String? = null

        val call = client.newCall(req)
        activeCall = call

        try {
            call.execute().use { resp ->
                if (!resp.isSuccessful) {
                    val err = runCatching { resp.body?.string() }.getOrNull().orEmpty()
                    throw ApiFailure(ApiErrorKind.HTTP, friendlyError(resp.code, err, cfg), resp.code)
                }
                val body = resp.body
                    ?: throw ApiFailure(ApiErrorKind.PROTOCOL, "响应体为空", resp.code)

                val ctype = resp.header("Content-Type").orEmpty()
                if (!ctype.contains("event-stream", ignoreCase = true)) {
                    val text = runCatching { body.string() }.getOrNull().orEmpty()
                    throw ApiFailure(
                        ApiErrorKind.PROTOCOL,
                        "服务端回的不是事件流（Content-Type: ${ctype.ifBlank { "缺失" }}）。" +
                            text.take(240).ifBlank { "检查 Base URL 是否正确。" },
                        resp.code,
                    )
                }

                SseReader(body.charStream()).read { ev ->
                    val data = ev.data.trim()
                    if (data.isEmpty()) return@read
                    if (data == "[DONE]") {
                        sawDone = true
                        return@read
                    }

                    val root = runCatching { json.parseToJsonElement(data).jsonObject }.getOrNull()
                        ?: return@read

                    (root["usage"] as? JsonObject)?.let { usage = parseUsage(it, cfg.model) }

                    // 流内错误帧：服务端生成到一半报错，随后关闭连接
                    val errObj = root["error"] as? JsonObject
                    if (errObj != null) {
                        streamError = explainStreamError(
                            errObj["message"].strOrNull() ?: "服务端中断了生成"
                        )
                        return@read
                    }

                    val choices = root["choices"] as? JsonArray ?: return@read
                    if (choices.isEmpty()) return@read
                    val choice = choices[0].jsonObject

                    choice["finish_reason"].strOrNull()?.let { finishReason = it }

                    val delta = choice["delta"] as? JsonObject ?: return@read

                    // DeepSeek 服务端联网工具：出现即提示
                    val serverTool = delta["server_tool_calls"] as? JsonArray
                    if (serverTool != null && serverTool.isNotEmpty()) {
                        onStatus("正在联网搜索…")
                    }

                    val reasoning = delta["reasoning_content"].strOrNull() ?: delta["reasoning"].strOrNull()
                    if (!reasoning.isNullOrEmpty()) onReasoning(reasoning)

                    val content = delta["content"].strOrNull()
                    if (!content.isNullOrEmpty()) {
                        sb.append(content)
                        onDelta(content)
                    }

                    val tcs = delta["tool_calls"] as? JsonArray
                    if (tcs != null) {
                        tcs.forEach { el ->
                            val o = el as? JsonObject ?: return@forEach
                            val idx = o["index"].strOrNull()?.toIntOrNull() ?: toolMap.size
                            val acc = toolMap.getOrPut(idx) { ToolCallAcc() }
                            o["id"].strOrNull()?.let { acc.id = it }
                            (o["function"] as? JsonObject)?.let { f ->
                                f["name"].strOrNull()?.let { if (it.isNotBlank()) acc.name = it }
                                f["arguments"].strOrNull()?.let { acc.args.append(it) }
                            }
                        }
                    }
                }
            }
        } catch (e: java.io.IOException) {
            // 点「停止」触发的本地取消，不该当成网络故障报给用户
            if (call.isCanceled()) throw kotlinx.coroutines.CancellationException("已停止")
            val partial = sb.toString().ifBlank { null }
            if (partial != null) {
                throw ApiFailure(
                    ApiErrorKind.INTERRUPTED,
                    "连接中断，回复不完整：${e.message ?: e.javaClass.simpleName}",
                    null,
                    partial,
                )
            }
            throw ApiFailure(ApiErrorKind.NETWORK, "网络不通：${e.message ?: e.javaClass.simpleName}")
        } finally {
            if (activeCall === call) activeCall = null
        }

        if (streamError != null) {
            throw ApiFailure(
                ApiErrorKind.STREAM,
                streamError!!,
                null,
                sb.toString().ifBlank { null },
            )
        }

        // 既没 [DONE] 也没 finish_reason，说明连接是断掉的而不是正常收尾
        if (!sawDone && finishReason == null) {
            throw ApiFailure(
                ApiErrorKind.INTERRUPTED,
                "连接断了，没收到完整回复",
                null,
                sb.toString().ifBlank { null },
            )
        }

        val calls = toolMap.values.filter { it.name.isNotBlank() }.map {
            if (it.id.isBlank()) it.id = "call_" + System.nanoTime()
            it
        }
        return OnceResult(sb.toString(), calls, usage, finishReason)
    }

    private fun parseUsage(o: JsonObject, model: String): Usage {
        val prompt = o["prompt_tokens"].strOrNull()?.toIntOrNull() ?: 0
        val completion = o["completion_tokens"].strOrNull()?.toIntOrNull() ?: 0

        var hit = o["prompt_cache_hit_tokens"].strOrNull()?.toIntOrNull() ?: 0
        if (hit == 0) {
            // OpenAI 风格字段
            val details = o["prompt_tokens_details"] as? JsonObject
            hit = details?.get("cached_tokens").strOrNull()?.toIntOrNull() ?: 0
        }
        var miss = o["prompt_cache_miss_tokens"].strOrNull()?.toIntOrNull() ?: 0
        if (miss == 0 && prompt > 0) miss = (prompt - hit).coerceAtLeast(0)

        val cost = Pricing.cost(model, prompt, completion, hit)
        return Usage(prompt = prompt, completion = completion, hit = hit, miss = miss, cost = cost)
    }

    /**
     * GET /models 拉取该服务商的可用模型。
     * OpenAI 兼容接口都是 `{base}/models`，但有人把根地址填成不带 /v1、也有把完整的
     * /chat/completions 贴进来的，所以按几种可能依次试，只有 404 才换下一个地址。
     */
    suspend fun fetchModels(baseUrl: String, apiKey: String): List<String> = withContext(Dispatchers.IO) {
        val base = baseUrl.trim().trimEnd('/')
        if (base.isBlank()) throw ApiFailure(ApiErrorKind.PROTOCOL, "先填 Base URL")

        val urls = buildList {
            if (base.endsWith("/chat/completions")) {
                add(base.removeSuffix("/chat/completions") + "/models")
            } else {
                add("$base/models")
                if (!base.endsWith("/v1")) add("$base/v1/models")
            }
        }.distinct()

        var last: ApiFailure? = null

        for (url in urls) {
            try {
                val req = Request.Builder()
                    .url(url)
                    .addHeader("Authorization", "Bearer $apiKey")
                    .addHeader("Accept", "application/json")
                    .get()
                    .build()

                client.newCall(req).execute().use { resp ->
                    val body = runCatching { resp.body?.string() }.getOrNull().orEmpty()
                    if (!resp.isSuccessful) {
                        last = ApiFailure(
                            ApiErrorKind.HTTP,
                            "获取模型列表失败（${resp.code}）：${body.take(160).replace("\n", " ")}",
                            resp.code,
                        )
                        // 只有路径不对才值得换个地址再试，鉴权/额度问题换哪儿都一样
                        if (resp.code != 404) throw last!!
                    } else {
                        val list = parseModelList(body)
                        if (list.isNotEmpty()) return@withContext list
                        last = ApiFailure(ApiErrorKind.PROTOCOL, "服务商返回的模型列表是空的")
                    }
                }
            } catch (e: java.io.IOException) {
                last = ApiFailure(ApiErrorKind.NETWORK, "网络不通：${e.message ?: e.javaClass.simpleName}")
            }
        }
        throw last ?: ApiFailure(ApiErrorKind.PROTOCOL, "这个服务商不提供模型列表接口")
    }

    /** 兼容三种形状：{"data":[{"id":..}]}、{"models":[...]}、直接一个数组 */
    private fun parseModelList(body: String): List<String> {
        val root = runCatching { json.parseToJsonElement(body) }.getOrNull() ?: return emptyList()
        val array = when (root) {
            is JsonArray -> root
            is JsonObject -> (root["data"] as? JsonArray) ?: (root["models"] as? JsonArray)
            else -> null
        } ?: return emptyList()

        return array.mapNotNull { el ->
            when (el) {
                is JsonObject -> el["id"].strOrNull() ?: el["name"].strOrNull()
                is JsonPrimitive -> el.contentOrNull
                else -> null
            }
        }.filter { it.isNotBlank() }.distinct()
    }

    /** 查询 DeepSeek 账户余额。仅 api.deepseek.com 可用。 */
    suspend fun fetchBalance(baseUrl: String, apiKey: String): Balance = withContext(Dispatchers.IO) {
        val root = runCatching {
            val u = java.net.URI(baseUrl.trim())
            "${u.scheme}://${u.host}"
        }.getOrNull() ?: "https://api.deepseek.com"

        val req = Request.Builder()
            .url("$root/user/balance")
            .addHeader("Authorization", "Bearer $apiKey")
            .get()
            .build()

        client.newCall(req).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw ApiFailure(
                    ApiErrorKind.HTTP,
                    "余额查询失败（${resp.code}）：${body.take(160)}",
                    resp.code,
                )
            }
            val o = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull()
                ?: throw ApiFailure(ApiErrorKind.PROTOCOL, "余额响应无法解析", resp.code)
            val first = (o["balance_infos"] as? JsonArray)?.firstOrNull() as? JsonObject
            Balance(
                available = o["is_available"].strOrNull()?.toBoolean() ?: false,
                currency = first?.get("currency").strOrNull() ?: "CNY",
                total = first?.get("total_balance").strOrNull()?.toDoubleOrNull() ?: 0.0,
                granted = first?.get("granted_balance").strOrNull()?.toDoubleOrNull() ?: 0.0,
                toppedUp = first?.get("topped_up_balance").strOrNull()?.toDoubleOrNull() ?: 0.0,
            )
        }
    }

    // ---------------------------------------------------------------- 工具执行

    private suspend fun runTool(
        tc: ToolCallAcc,
        cfg: ChatRequestConfig,
        onStatus: (String) -> Unit,
        sink: MutableList<Source>,
    ): String = when (tc.name) {
        "memory" -> runMemoryTool(tc, cfg, onStatus)
        "web_search" -> runWebSearchTool(tc, cfg, onStatus, sink)
        else -> "错误：未知工具 ${tc.name}"
    }

    private suspend fun runMemoryTool(
        tc: ToolCallAcc,
        cfg: ChatRequestConfig,
        onStatus: (String) -> Unit,
    ): String {
        val apply = cfg.memoryApply
        if (!cfg.memoryOn || apply == null) {
            return "错误：记忆功能没有开启，不要调用这个工具。"
        }

        val args = runCatching {
            json.parseToJsonElement(tc.args.toString()).jsonObject
        }.getOrNull()
        val action = args?.get("action").strOrNull()?.trim()?.lowercase().orEmpty()
        val content = args?.get("content").strOrNull().orEmpty()

        if (action !in listOf("read", "write", "append")) {
            return "错误：action 只能是 read / write / append。"
        }
        if (action != "read" && content.isBlank()) {
            return "错误：write 和 append 需要 content。"
        }

        onStatus(
            when (action) {
                "read" -> "读取记忆"
                "write" -> "更新记忆"
                else -> "追加记忆"
            }
        )
        return apply(action, content)
    }

    private suspend fun runWebSearchTool(
        tc: ToolCallAcc,
        cfg: ChatRequestConfig,
        onStatus: (String) -> Unit,
        sink: MutableList<Source>,
    ): String {
        val sc = cfg.search ?: return "错误：未配置搜索"
        val args = runCatching { json.parseToJsonElement(tc.args.toString()).jsonObject }.getOrNull()
        val query = args?.get("query").strOrNull()?.trim().orEmpty()
        if (query.isBlank()) return "错误：搜索关键词为空"

        onStatus("正在搜索：$query")
        val results = runCatching {
            SearchApi.search(
                engine = sc.engine,
                query = query,
                key = sc.key,
                baseUrl = sc.baseUrl,
                fallbackKey = sc.fallbackKey,
            )
        }.getOrElse { e ->
            return "搜索失败：${e.message?.take(200)}。请基于已有知识回答，或告知用户检索不可用。"
        }
        if (results.isEmpty()) return "搜索没有返回结果，请如实说明。"
        sink.addAll(results)
        return SearchApi.toContextBlock(query, results)
    }

    // ---------------------------------------------------------------- 思考参数

    private fun resolveFormat(cfg: ChatRequestConfig): String =
        Effort.resolveFormat(cfg.baseUrl, cfg.model, cfg.reasonFormat)

    private fun applyThinking(cfg: ChatRequestConfig, b: kotlinx.serialization.json.JsonObjectBuilder) {
        val fmt = resolveFormat(cfg)
        val on = cfg.thinking
        val level = cfg.effort.ifBlank { "high" }

        when (fmt) {
            "off" -> Unit

            // DeepSeek 官方：thinking 对象 + reasoning_effort（none/low/high/max）
            "deepseek" -> {
                if (!on) {
                    b.putJsonObject("thinking") { put("type", "disabled") }
                } else {
                    b.putJsonObject("thinking") { put("type", "enabled") }
                    Effort.map(level, "deepseek")?.let { b.put("reasoning_effort", it) }
                }
            }

            // Qwen3.8：enable_thinking + reasoning_effort（low/medium/xhigh，不能同时带 thinking_budget）
            "qwen38" -> {
                b.put("enable_thinking", on)
                if (on) Effort.map(level, "qwen38")?.let { b.put("reasoning_effort", it) }
            }

            // 百炼中转的 DeepSeek/GLM/Kimi：不发 thinking 对象，只发 enable_thinking + effort
            "bailian" -> {
                b.put("enable_thinking", on)
                if (on) Effort.map(level, "deepseek")?.let { b.put("reasoning_effort", it) }
            }

            // OpenRouter：统一的 reasoning 对象，7 档全支持
            "openrouter" -> {
                b.putJsonObject("reasoning") {
                    put("effort", if (on) Effort.map(level, "openrouter") ?: "high" else "none")
                }
            }

            // OpenAI 系：reasoning_effort（minimal/low/medium/high）
            "openai" -> {
                if (on) Effort.map(level, "openai")?.let { b.put("reasoning_effort", it) }
            }

            // 旧版 Qwen：只有布尔开关
            "qwen" -> b.put("enable_thinking", on)

            else -> Unit
        }
    }

    // ---------------------------------------------------------------- 工具声明

    private fun applyTools(cfg: ChatRequestConfig, b: kotlinx.serialization.json.JsonObjectBuilder) {
        val functions = mutableListOf<JsonObject>()
        var serverTool: String? = null

        cfg.search?.let { sc ->
            when (sc.mode) {
                "server" -> serverTool = "deepseek_web_search"
                "function" -> functions += webSearchTool()
            }
        }
        // DeepSeek 的服务端内置工具和普通 function 混在一个数组里容易 400，
        // 那种模式下记忆只读（内容仍然注入 system prompt）
        if (serverTool == null && cfg.memoryOn && cfg.memoryApply != null) {
            functions += memoryTool()
        }
        if (functions.isEmpty() && serverTool == null) return

        b.putJsonArray("tools") {
            serverTool?.let { type -> addJsonObject { put("type", type) } }
            functions.forEach { add(it) }
        }
    }

    private fun webSearchTool(): JsonObject = buildJsonObject {
        put("type", "function")
        putJsonObject("function") {
            put("name", "web_search")
            put(
                "description",
                "搜索互联网以获取实时信息。当问题涉及最新事件、具体数据、版本号、价格、" +
                    "人物现状等你无法确定或可能过时的信息时调用。一次只搜一个明确的查询词；" +
                    "问题需要从多个角度核对时，可以连续调用多次，不必一次问全。"
            )
            putJsonObject("parameters") {
                put("type", "object")
                putJsonObject("properties") {
                    putJsonObject("query") {
                        put("type", "string")
                        put("description", "简洁具体的搜索关键词，不超过 64 字")
                    }
                }
                putJsonArray("required") { add("query") }
            }
        }
    }

    private fun memoryTool(): JsonObject = buildJsonObject {
        put("type", "function")
        putJsonObject("function") {
            put("name", "memory")
            put(
                "description",
                "读写你的长期记忆。这份记忆每轮对话都会提供给你。" +
                    "write 覆盖整份记忆（需要自己合并旧内容），append 追加一条，read 查看当前内容。" +
                    "只在用户提供了值得长期保留的信息时更新，不要记录一次性的闲聊。"
            )
            putJsonObject("parameters") {
                put("type", "object")
                putJsonObject("properties") {
                    putJsonObject("action") {
                        put("type", "string")
                        putJsonArray("enum") {
                            add("read"); add("write"); add("append")
                        }
                        put("description", "要执行的动作")
                    }
                    putJsonObject("content") {
                        put("type", "string")
                        put("description", "write / append 时写入的内容；read 时留空")
                    }
                }
                putJsonArray("required") { add("action") }
            }
        }
    }

    // ---------------------------------------------------------------- 杂项

    private fun kotlinx.serialization.json.JsonElement?.strOrNull(): String? {
        val p = this as? JsonPrimitive ?: return null
        if (p is JsonNull) return null
        return p.contentOrNull
    }

    /**
     * 有些报错原文只有引擎作者看得懂，翻译成能动手的提示。
     *
     * peg-native 是 llama.cpp 的 chat parser：gpt-oss 这类模型用 Harmony 格式输出，
     * 一旦通道头写坏或混进非法 UTF-8，整轮对话会被直接丢弃。触发概率最高的场景
     * 就是请求里带了 tools —— 模型去构造工具调用，格式最容易崩。
     */
    private fun explainStreamError(raw: String): String {
        val low = raw.lowercase()
        return when {
            low.contains("peg-native") || low.contains("harmony") ->
                "本地推理引擎解析不了模型这次的输出，整轮被丢弃了。\n" +
                    "这是 llama.cpp 的 Harmony 格式校验失败，常见于 gpt-oss 这类对格式要求严格的模型，" +
                    "走工具调用分支时最容易触发。\n" +
                    "先把设置里的联网搜索关掉再试；还不行就升级 LM Studio，新版本对畸形输出更宽容。\n\n" +
                    "原文：" + raw
            else -> raw
        }
    }

    private fun friendlyError(code: Int, body: String, cfg: ChatRequestConfig): String {
        val snippet = body.take(400).replace("\n", " ")
        val low = body.lowercase()
        return when {
            low.contains("peg-native") || low.contains("harmony") -> explainStreamError(snippet)
            code == 400 && low.contains("prefix") ->
                "该服务商不支持前缀续写（400）。直接发一条新消息接着问吧。\n$snippet"
            code == 400 && (low.contains("tool") || low.contains("function")) ->
                "该服务商不支持工具调用（400）。到设置里把「智能搜索」关掉再试。\n$snippet"
            code == 400 && low.contains("image") ->
                "该模型不支持图片输入（400）。换用支持视觉的模型，或去掉图片。\n$snippet"
            code == 401 -> "API Key 无效或已过期（401）。请到设置里检查 Key。"
            code == 402 -> "余额不足（402）。请到服务商控制台充值。"
            code == 403 -> "无权限访问该模型（403）。"
            code == 404 -> "接口地址不对（404）。检查 Base URL 是否需要带 /v1。\n$snippet"
            code == 429 -> "请求过于频繁或额度用尽（429）。稍后再试，或换个服务商。"
            code in 500..599 -> "服务端错误（$code）。稍后重试。\n$snippet"
            else -> "请求失败（$code）。\n$snippet"
        }
    }
}

class ApiException(val code: Int, override val message: String) : Exception(message)

data class RequestDebug(
    val url: String,
    val headers: String,
    val body: String,
    val ts: Long,
)

data class SearchConfig(
    /** server = DeepSeek 服务端工具；function = 本地执行 */
    val mode: String,
    val engine: String,
    val key: String,
    val baseUrl: String,
    /** 仅当引擎是 deepseek 且 key 为空时，复用当前对话的 Key */
    val fallbackKey: String = "",
)

data class ChatRequestConfig(
    val baseUrl: String,
    val apiKey: String,
    val model: String,
    val systemPrompt: String = "",
    val temperature: Float = 1.0f,
    val thinking: Boolean = false,
    /** none / low / high / max */
    val effort: String = "high",
    /** auto / deepseek / openai / openrouter / qwen / off */
    val reasonFormat: String = "auto",
    val search: SearchConfig? = null,
    /** 是否允许模型读写长期记忆 */
    val memoryOn: Boolean = false,
    /** 是否把记忆内容带进每轮对话。关掉后模型可以靠 memory 工具自己读 */
    val memoryInject: Boolean = true,
    /** 当前记忆内容，会拼进 system prompt */
    val memoryText: String = "",
    /** 执行记忆的读写，交给上层处理（这里拿不到 Context） */
    val memoryApply: (suspend (action: String, content: String) -> String)? = null,
    /** 每轮重新取一次记忆内容，避免模型看到的是第一次请求时的旧快照 */
    val memoryRead: (() -> String)? = null,
)
