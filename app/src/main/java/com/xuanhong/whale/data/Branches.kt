package com.xuanhong.whale.data

/** 某个节点的兄弟版本：ids 是同一父节点下的全部候选，index 是当前选中的那个 */
data class VersionInfo(
    val ids: List<String>,
    val index: Int,
) {
    val size: Int get() = ids.size
    val hasMultiple: Boolean get() = ids.size > 1
}

/**
 * 消息树的分支算法，模型照搬 DeepSeek 官方 chat-demo 的 branches.ts：
 * 消息扁平存放，靠 parentId 往上找、selectedChildId 往下走；
 * 展示内容和请求上下文都只取当前选中的那一条路径。
 *
 * 这样做的好处是"重新生成"和"编辑提问"都只是多挂一个兄弟节点，
 * 旧分支原样留在树里，随时能切回去。
 */
object Branches {

    /** 旧版线性会话补成单分支树；已有 rootId 的原样返回 */
    fun normalize(c: Conversation): Conversation {
        if (c.rootId != null || c.messages.isEmpty()) return c
        val linked = c.messages.mapIndexed { i, m ->
            m.copy(
                parentId = c.messages.getOrNull(i - 1)?.id,
                selectedChildId = c.messages.getOrNull(i + 1)?.id,
            )
        }
        return c.copy(messages = linked, rootId = linked.first().id)
    }

    /** 当前选中的分支，从根沿 selectedChildId 走到头 */
    fun path(c: Conversation): List<Msg> {
        if (c.messages.isEmpty()) return emptyList()
        val root = c.rootId ?: c.messages.first().id
        val byId = c.messages.associateBy { it.id }
        val out = ArrayList<Msg>(c.messages.size)
        val seen = HashSet<String>()
        var cur: String? = root
        while (cur != null && seen.add(cur)) {
            val m = byId[cur] ?: break
            out.add(m)
            cur = m.selectedChildId
        }
        return out
    }

    /** 从根到指定节点的链（用于以某条消息为上下文重算） */
    fun pathTo(c: Conversation, id: String): List<Msg> {
        val byId = c.messages.associateBy { it.id }
        val chain = ArrayList<Msg>()
        val seen = HashSet<String>()
        var cur: String? = id
        while (cur != null && seen.add(cur)) {
            val m = byId[cur] ?: break
            chain.add(m)
            cur = m.parentId
        }
        chain.reverse()
        return chain
    }

    /** 把新消息挂到 parentId 下并选中这条新分支，原有对话保持不变 */
    fun append(c: Conversation, parentId: String?, newMsgs: List<Msg>): Conversation {
        if (newMsgs.isEmpty()) return c
        val base = normalize(c)
        val linked = newMsgs.mapIndexed { i, m ->
            m.copy(
                parentId = if (i == 0) parentId else newMsgs[i - 1].id,
                selectedChildId = newMsgs.getOrNull(i + 1)?.id,
            )
        }
        val first = linked.first()
        val touched = base.messages.map { m ->
            if (m.id == parentId) m.copy(selectedChildId = first.id) else m
        }
        return base.copy(
            rootId = if (parentId == null) first.id else base.rootId,
            messages = touched + linked,
        )
    }

    /** 切到某个兄弟版本；只允许切「父节点在当前路径上」的节点 */
    fun select(c: Conversation, msgId: String): Conversation {
        val base = normalize(c)
        val msg = base.messages.firstOrNull { it.id == msgId } ?: return c
        // 目标自己通常不在当前路径上（它就是待切过去的那个），要看它父节点可不可见
        val visible = path(base)
        val parentVisible = msg.parentId == null || visible.any { it.id == msg.parentId }
        if (!parentVisible) return c
        return base.copy(
            rootId = if (msg.parentId == null) msgId else base.rootId,
            messages = base.messages.map { m ->
                if (m.id == msg.parentId) m.copy(selectedChildId = msgId) else m
            },
        )
    }

    /** 每个节点所属的兄弟组与下标，供 ‹2/3› 显示 */
    fun versions(c: Conversation): Map<String, VersionInfo> {
        if (c.messages.isEmpty()) return emptyMap()
        val groups = LinkedHashMap<String?, MutableList<String>>()
        c.messages.forEach { m ->
            groups.getOrPut(m.parentId) { mutableListOf() }.add(m.id)
        }
        val out = HashMap<String, VersionInfo>(c.messages.size)
        groups.values.forEach { ids ->
            ids.forEachIndexed { i, id -> out[id] = VersionInfo(ids.toList(), i) }
        }
        return out
    }
}
