package com.xuanhong.whale.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit

/**
 * 三路搜索引擎统一接入：
 *  - deepseek  官方 /v1/tools/search（5 元 / 1000 次）
 *  - anysearch REST /v1/search
 *  - tavily    REST /search
 */
object SearchApi {

    private val json = Json { ignoreUnknownKeys = true; isLenient = true; }

    private val http by lazy {
        OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(45, TimeUnit.SECONDS)
            .build()
    }

    private fun deepseekUrl(base: String): String {
        val b = base.trim().trimEnd('/').ifBlank { "https://api.deepseek.com" }
        return if (b.endsWith("/v1") || b.endsWith("/v1/")) "$b/tools/search" else "$b/v1/tools/search"
    }

    /**
     * 执行搜索。
     * @param engine      deepseek / anysearch / tavily
     * @param key         搜索引擎专用 Key（与对话用的 Key 解耦）
     * @param baseUrl     搜索引擎专用端点，空则用各家默认值
     * @param fallbackKey 仅 DeepSeek 引擎：key 为空时复用（当前对话就是 DeepSeek 时才有意义）
     */
    suspend fun search(
        engine: String,
        query: String,
        key: String,
        baseUrl: String,
        fallbackKey: String = "",
        count: Int = 6,
    ): List<Source> = withContext(Dispatchers.IO) {
        when (engine) {
            "deepseek" -> deepseek(query, key.ifBlank { fallbackKey }, baseUrl, count)
            "anysearch" -> anysearch(query, key, baseUrl, count)
            "tavily" -> tavily(query, key, baseUrl, count)
            else -> emptyList()
        }
    }

    private fun post(url: String, key: String, body: String): String {
        val req = Request.Builder()
            .url(url)
            .addHeader("Authorization", "Bearer $key")
            .addHeader("X-API-Key", key)
            .addHeader("Content-Type", "application/json")
            .post(body.toRequestBody("application/json".toMediaType()))
            .build()
        http.newCall(req).execute().use { resp ->
            val text = resp.body?.string() ?: ""
            if (!resp.isSuccessful) {
                throw ApiException(resp.code, "搜索失败（${resp.code}）：${text.take(200)}")
            }
            return text
        }
    }

    // ---------- DeepSeek 官方 ----------
    private fun deepseek(query: String, key: String, base: String, count: Int): List<Source> {
        if (key.isBlank()) throw ApiException(-1, "DeepSeek 搜索需要 API Key")
        val payload = buildJsonObject {
            put("query", query.take(128))
            put("count", count.coerceIn(1, 50))
            put("need_content", false)
            put("ori_question", query.take(128))
        }
        val raw = post(deepseekUrl(base), key, payload.toString())
        val arr = runCatching {
            json.parseToJsonElement(raw).jsonObject["results"]!!.jsonArray
        }.getOrElse { return emptyList() }
        return arr.mapNotNull { el ->
            val o = el.jsonObject
            val url = o["url"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
            Source(
                title = o["title"]?.jsonPrimitive?.contentOrNull.orEmpty().ifBlank { url },
                url = url,
                snippet = (o["summary"]?.jsonPrimitive?.contentOrNull
                    ?: o["snippet"]?.jsonPrimitive?.contentOrNull).orEmpty(),
                site = o["site_name"]?.jsonPrimitive?.contentOrNull.orEmpty(),
            )
        }
    }

    // ---------- AnySearch ----------
    private fun anysearch(query: String, key: String, base: String, count: Int): List<Source> {
        val url = base.ifBlank { Presets.ANYSEARCH_BASE }
        val payload = buildJsonObject {
            put("query", query)
            put("max_results", count.coerceIn(1, 10))
            put("format", "json")
        }
        val raw = post(url, key, payload.toString())
        val root = runCatching { json.parseToJsonElement(raw).jsonObject }.getOrElse { return emptyList() }
        val arr = runCatching {
            (root["data"]?.jsonObject?.get("results") ?: root["results"])?.jsonArray
        }.getOrNull() ?: return emptyList()
        return arr.mapNotNull { el ->
            val o = el.jsonObject
            val u = o["url"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
            Source(
                title = o["title"]?.jsonPrimitive?.contentOrNull.orEmpty().ifBlank { u },
                url = u,
                snippet = (o["snippet"]?.jsonPrimitive?.contentOrNull
                    ?: o["content"]?.jsonPrimitive?.contentOrNull).orEmpty().take(1200),
                site = o["site_name"]?.jsonPrimitive?.contentOrNull.orEmpty(),
            )
        }
    }

    // ---------- Tavily ----------
    private fun tavily(query: String, key: String, base: String, count: Int): List<Source> {
        if (key.isBlank()) throw ApiException(-1, "Tavily 需要 API Key")
        val url = base.ifBlank { Presets.TAVILY_BASE }
        val payload = buildJsonObject {
            put("query", query)
            put("max_results", count.coerceIn(1, 20))
            put("include_answer", false)
            put("search_depth", "basic")
        }
        val raw = post(url, key, payload.toString())
        val arr = runCatching {
            json.parseToJsonElement(raw).jsonObject["results"]!!.jsonArray
        }.getOrElse { return emptyList() }
        return arr.mapNotNull { el ->
            val o = el.jsonObject
            val u = o["url"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
            Source(
                title = o["title"]?.jsonPrimitive?.contentOrNull.orEmpty().ifBlank { u },
                url = u,
                snippet = o["content"]?.jsonPrimitive?.contentOrNull.orEmpty().take(1200),
                site = "",
            )
        }
    }

    /** 把搜索结果压成可注入的上下文块 */
    fun toContextBlock(query: String, results: List<Source>): String {
        if (results.isEmpty()) return ""
        val sb = StringBuilder()
        sb.append("以下是针对用户问题实时联网检索到的资料（检索词：$query）。")
        sb.append("请优先依据这些资料回答，并在用到时标注来源序号，如 [1]。")
        sb.append("若资料不足以回答，请直接说明，不要编造。\n\n")
        results.forEachIndexed { i, s ->
            sb.append("[${i + 1}] ${s.title}\n")
            sb.append("URL: ${s.url}\n")
            if (s.snippet.isNotBlank()) sb.append("摘要: ${s.snippet.take(900)}\n")
            sb.append("\n")
        }
        return sb.toString()
    }
}
