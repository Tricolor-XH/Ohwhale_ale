package com.xuanhong.whale.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.io.File

/** 会话历史持久化（单文件 JSON，简单可靠） */
class HistoryStore(ctx: Context) {

    private val file = File(ctx.filesDir, "conversations.json")
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        encodeDefaults = true
        prettyPrint = false
    }

    suspend fun load(): List<Conversation> = withContext(Dispatchers.IO) {
        if (!file.exists()) return@withContext emptyList()
        runCatching {
            json.decodeFromString(ListSerializer(Conversation.serializer()), file.readText())
                // 旧版本存的是线性列表，读出来先补成单分支树
                .map { Branches.normalize(it) }
        }.getOrDefault(emptyList())
    }

    suspend fun save(list: List<Conversation>) = withContext(Dispatchers.IO) {
        runCatching {
            file.writeText(json.encodeToString(ListSerializer(Conversation.serializer()), list))
        }
    }
}
