package com.xuanhong.whale.data

import kotlinx.serialization.Serializable

@Serializable
data class Source(
    val title: String = "",
    val url: String = "",
    val snippet: String = "",
    val site: String = "",
)

@Serializable
data class Att(
    val id: String = Msg.newId(),
    val name: String = "",
    /** text | image */
    val kind: String = "text",
    val mime: String = "",
    /** 文档提取出的纯文本 */
    val text: String = "",
    /** 图片的 base64 data URL */
    val dataUrl: String = "",
    val bytes: Int = 0,
)

@Serializable
data class Usage(
    val prompt: Int = 0,
    val completion: Int = 0,
    val hit: Int = 0,
    val miss: Int = 0,
    /** 折算人民币，未知模型为 0 */
    val cost: Double = 0.0,
) {
    val total: Int get() = prompt + completion
    val cacheRate: Float get() = if (prompt <= 0) 0f else hit.toFloat() / prompt

    operator fun plus(o: Usage) = Usage(
        prompt = prompt + o.prompt,
        completion = completion + o.completion,
        hit = hit + o.hit,
        miss = miss + o.miss,
        cost = cost + o.cost,
    )
}

@Serializable
data class Msg(
    val id: String = newId(),
    val role: String,               // "user" | "assistant" | "system"
    val content: String = "",
    val reasoning: String = "",
    val sources: List<Source> = emptyList(),
    val atts: List<Att> = emptyList(),
    val usage: Usage? = null,
    val error: Boolean = false,
    val streaming: Boolean = false,
    val note: String = "",
    val ts: Long = System.currentTimeMillis(),
    /** 父消息 id；null 表示这是会话的根 */
    val parentId: String? = null,
    /** 当前选中哪个子消息；null 表示这条是当前分支的末端 */
    val selectedChildId: String? = null,
    /** 用户主动停止过，可以继续生成 */
    val stopped: Boolean = false,
    /** 服务端给的结束原因：stop / length / content_filter / tool_calls */
    val finishReason: String = "",
) {
    companion object {
        fun newId(): String = java.util.UUID.randomUUID().toString().replace("-", "").take(12)
    }
}

@Serializable
data class Conversation(
    val id: String = Msg.newId(),
    val title: String = "新对话",
    /** 扁平存放全部节点，靠 parentId / selectedChildId 串成树 */
    val messages: List<Msg> = emptyList(),
    /** 根节点 id；旧数据为空，加载时补齐 */
    val rootId: String? = null,
    val updatedAt: Long = System.currentTimeMillis(),
)
