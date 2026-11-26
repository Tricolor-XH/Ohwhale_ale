package com.xuanhong.whale.data

import java.io.BufferedReader
import java.io.Reader

/**
 * 一个完整的 SSE 事件。字段名与 WHATWG 规范一致。
 */
data class SseEvent(
    /** `event` 字段，缺省为 "message" */
    val event: String,
    /** 多行 data 以 \n 连接 */
    val data: String,
    /** 最近一次 id 字段 */
    val lastEventId: String,
)

/**
 * SSE（text/event-stream）解析，按 WHATWG 规范实现：
 * https://html.spec.whatwg.org/multipage/server-sent-events.html#event-stream-interpretation
 *
 * 字符流 → 按 CRLF / LF / CR 切行 → 字段累积 → 空行派发事件。
 * 注释行（服务端保活的 `: keep-alive`）直接忽略；`retry` 只对 EventSource 重连有意义，这里不处理。
 *
 * 与逐行 `readLine()` 的区别：
 *  - 裸 CR 也算换行（老式代理和部分网关会发）
 *  - 跨读取块的 CRLF 不会被误判成两个换行
 *  - 多行 data 按规范用 \n 拼接
 *  - 结尾缺空行时兜底派发，避免丢掉最后一条带 usage 的 chunk
 */
class SseReader(reader: Reader) {

    private val input =
        if (reader is BufferedReader) reader else BufferedReader(reader, 8192)

    private val data = StringBuilder()
    private var hasData = false
    private var eventType = ""
    private var lastEventId = ""

    /** 阻塞读到流结束；每遇到一个完整事件回调一次。 */
    fun read(onEvent: (SseEvent) -> Unit) {
        val line = StringBuilder()
        var afterCr = false

        while (true) {
            val c = input.read()
            if (c < 0) break
            val ch = c.toChar()

            when {
                ch == '\r' -> {
                    emitLine(line, onEvent)
                    line.setLength(0)
                    afterCr = true
                }

                ch == '\n' -> {
                    // CRLF 里的 LF 已经由上面的 CR 处理过了
                    if (afterCr) afterCr = false else {
                        emitLine(line, onEvent)
                        line.setLength(0)
                    }
                }

                else -> {
                    afterCr = false
                    line.append(ch)
                }
            }
        }

        // 流结束时可能还剩下最后一行没换行符；补一次派发，别丢数据。
        if (line.isNotEmpty()) emitLine(line, onEvent)
        dispatch(onEvent)
    }

    private fun emitLine(line: StringBuilder, onEvent: (SseEvent) -> Unit) {
        if (line.isEmpty()) {
            dispatch(onEvent)
            return
        }
        if (line[0] == ':') return

        val s = line.toString()
        val colon = s.indexOf(':')
        val field = if (colon < 0) s else s.substring(0, colon)
        var value = if (colon < 0) "" else s.substring(colon + 1)
        if (value.startsWith(" ")) value = value.substring(1)

        when (field) {
            "data" -> {
                if (hasData) data.append('\n')
                data.append(value)
                hasData = true
            }

            "event" -> eventType = value
            "id" -> if (!value.contains('\u0000')) lastEventId = value
        }
    }

    private fun dispatch(onEvent: (SseEvent) -> Unit) {
        if (!hasData) {
            eventType = ""
            return
        }
        val ev = SseEvent(if (eventType.isEmpty()) "message" else eventType, data.toString(), lastEventId)
        data.setLength(0)
        hasData = false
        eventType = ""
        onEvent(ev)
    }
}
