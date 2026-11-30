package com.xuanhong.whale

import com.xuanhong.whale.data.ChatApi
import com.xuanhong.whale.data.ChatRequestConfig
import com.xuanhong.whale.data.Msg
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.Closeable
import java.io.InputStream
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread

/**
 * 记忆开关组合的端到端验证。
 *
 * 不看代码里怎么写的，直接抓发出去的请求体：
 * 三个开关（toolCalls / memoryOn / memoryInject）任意组合，
 * 请求里到底有没有记忆段、有没有 memory 工具，一验便知。
 */
class ChatApiMemoryTest {

    private class FakeServer(private val reply: (Socket, Int) -> Unit) : Closeable {
        private val server = ServerSocket(0)
        private val hits = AtomicInteger(0)
        val port: Int get() = server.localPort
        val count: Int get() = hits.get()

        init {
            thread(isDaemon = true) {
                while (!server.isClosed) {
                    val s = runCatching { server.accept() }.getOrNull() ?: break
                    runCatching { reply(s, hits.incrementAndGet()) }
                    runCatching { s.close() }
                }
            }
        }

        override fun close() {
            runCatching { server.close() }
        }
    }

    private fun readLine(input: InputStream): String {
        val sb = StringBuilder()
        while (true) {
            val b = input.read()
            if (b < 0) break
            if (b == '\n'.code) break
            if (b != '\r'.code) sb.append(b.toChar())
        }
        return sb.toString()
    }

    /** 把请求体原样读出来，后面好断言 */
    private fun captureBody(socket: Socket): String {
        val input = socket.getInputStream()
        var length = 0
        while (true) {
            val line = readLine(input)
            if (line.isEmpty()) break
            if (line.startsWith("Content-Length:", ignoreCase = true)) {
                length = line.substringAfter(':').trim().toIntOrNull() ?: 0
            }
        }
        if (length <= 0) return ""
        val buf = ByteArray(length)
        var off = 0
        while (off < length) {
            val n = input.read(buf, off, length - off)
            if (n <= 0) break
            off += n
        }
        return String(buf, 0, off, Charsets.UTF_8)
    }

    private fun send(socket: Socket, body: String) {
        val bytes = body.toByteArray(Charsets.UTF_8)
        val head = "HTTP/1.1 200 OK\r\nContent-Type: text/event-stream\r\n" +
            "Content-Length: ${bytes.size}\r\nConnection: close\r\n\r\n"
        val out = socket.getOutputStream()
        out.write(head.toByteArray(Charsets.UTF_8))
        out.write(bytes)
        out.flush()
    }

    private fun textReply(text: String): String = buildString {
        val ev = buildJsonObject {
            putJsonArray("choices") {
                addJsonObject {
                    put("index", 0)
                    putJsonObject("delta") { put("content", text) }
                    put("finish_reason", "stop")
                }
            }
        }
        append("data: ").append(ev).append("\r\n\r\n")
        append("data: [DONE]\r\n\r\n")
    }

    private fun cfg(port: Int) = ChatRequestConfig(
        baseUrl = "http://127.0.0.1:$port",
        apiKey = "k",
        model = "deepseek-flash",
        systemPrompt = "你是助手",
    )

    private fun run(
        port: Int,
        cfg: ChatRequestConfig,
        history: List<Msg> = listOf(Msg(role = "user", content = "hi")),
    ): String = runBlocking {
        ChatApi.stream(
            cfg = cfg,
            history = history,
            onDelta = {},
            onReasoning = {},
        )
    }

    @Test
    fun `memory content and tool are both present when enabled`() {
        var body = ""
        FakeServer { s, _ ->
            body = captureBody(s)
            send(s, textReply("好"))
        }.use { srv ->
            run(
                srv.port,
                cfg(srv.port).copy(
                    memoryOn = true,
                    memoryInject = true,
                    memoryText = "用户叫轩鸿，喜欢深色主题",
                    memoryApply = { _, _ -> "ok" },
                ),
            )
        }
        assertTrue("记忆段没注入", body.contains("<<<MEMORY>>>"))
        assertTrue("记忆内容丢了", body.contains("用户叫轩鸿"))
        assertTrue("memory 工具没声明", body.contains("\"name\":\"memory\""))
        assertTrue("没告诉模型可以更新", body.contains("append"))
    }

    @Test
    fun `inject off keeps tool but drops the content block`() {
        var body = ""
        FakeServer { s, _ ->
            body = captureBody(s)
            send(s, textReply("好"))
        }.use { srv ->
            run(
                srv.port,
                cfg(srv.port).copy(
                    memoryOn = true,
                    memoryInject = false,
                    memoryText = "这段不该出现的内容",
                    memoryApply = { _, _ -> "ok" },
                ),
            )
        }
        assertFalse("关掉注入后内容还是被塞进去了", body.contains("这段不该出现的内容"))
        assertFalse("记忆段不该出现", body.contains("<<<MEMORY>>>"))
        // 但工具还在，并且要提示模型自己去读
        assertTrue("memory 工具被误删", body.contains("\"name\":\"memory\""))
        assertTrue("没提示模型去 read", body.contains("read"))
    }

    @Test
    fun `tool calls off removes memory tool and switches prompt to read only`() {
        var body = ""
        FakeServer { s, _ ->
            body = captureBody(s)
            send(s, textReply("好"))
        }.use { srv ->
            run(
                srv.port,
                cfg(srv.port).copy(
                    memoryOn = true,
                    memoryInject = true,
                    memoryText = "用户叫轩鸿",
                    memoryApply = null, // ViewModel 在 toolCalls=false 时就是这个状态
                ),
            )
        }
        assertTrue("记忆内容仍然要能看到", body.contains("用户叫轩鸿"))
        assertTrue("应该说明本轮只读", body.contains("只读"))
        assertFalse("工具总开关关了还声明了 memory", body.contains("\"name\":\"memory\""))
    }

    @Test
    fun `memory off means nothing at all`() {
        var body = ""
        FakeServer { s, _ ->
            body = captureBody(s)
            send(s, textReply("好"))
        }.use { srv ->
            run(
                srv.port,
                cfg(srv.port).copy(
                    memoryOn = false,
                    memoryInject = true,
                    memoryText = "不该出现",
                    memoryApply = { _, _ -> "ok" },
                ),
            )
        }
        assertFalse(body.contains("<<<MEMORY>>>"))
        assertFalse(body.contains("不该出现"))
        assertFalse(body.contains("\"name\":\"memory\""))
    }

    @Test
    fun `model calling memory actually executes it and continues`() {
        val captured = mutableListOf<String>()
        var appliedAction: String? = null
        var appliedContent: String? = null

        FakeServer { s, n ->
            captured += captureBody(s)
            if (n == 1) {
                // 第一轮：模型决定写记忆
                val ev = buildJsonObject {
                    putJsonArray("choices") {
                        addJsonObject {
                            put("index", 0)
                            putJsonObject("delta") {
                                putJsonArray("tool_calls") {
                                    addJsonObject {
                                        put("index", 0)
                                        put("id", "call_1")
                                        put("type", "function")
                                        putJsonObject("function") {
                                            put("name", "memory")
                                            put(
                                                "arguments",
                                                "{\"action\":\"append\",\"content\":\"喜欢深色主题\"}"
                                            )
                                        }
                                    }
                                }
                            }
                            put("finish_reason", "tool_calls")
                        }
                    }
                }
                send(s, "data: $ev\r\n\r\ndata: [DONE]\r\n\r\n")
            } else {
                send(s, textReply("记住了"))
            }
        }.use { srv ->
            val text = run(
                srv.port,
                cfg(srv.port).copy(
                    memoryOn = true,
                    memoryInject = true,
                    memoryText = "",
                    memoryApply = { a, c ->
                        appliedAction = a
                        appliedContent = c
                        "已追加"
                    },
                ),
                history = listOf(Msg(role = "user", content = "记住我喜欢深色主题")),
            )
            assertEquals("工具没被调用", "append", appliedAction)
            assertEquals("参数没传对", "喜欢深色主题", appliedContent)
            assertTrue("第二轮该正常收尾", text.contains("记住了"))
            assertEquals("应该发生两轮请求", 2, captured.size)
            // 第二轮请求里要能看到工具返回值，模型才知道写成功了
            assertTrue("工具结果没回填给模型", captured[1].contains("已追加"))
        }
    }

    @Test
    fun `unknown action is rejected without touching storage`() {
        var touched = false
        FakeServer { s, n ->
            captureBody(s)
            if (n == 1) {
                val ev = buildJsonObject {
                    putJsonArray("choices") {
                        addJsonObject {
                            put("index", 0)
                            putJsonObject("delta") {
                                putJsonArray("tool_calls") {
                                    addJsonObject {
                                        put("index", 0)
                                        put("id", "c1")
                                        put("type", "function")
                                        putJsonObject("function") {
                                            put("name", "memory")
                                            put("arguments", "{\"action\":\"delete_all\"}")
                                        }
                                    }
                                }
                            }
                            put("finish_reason", "tool_calls")
                        }
                    }
                }
                send(s, "data: $ev\r\n\r\ndata: [DONE]\r\n\r\n")
            } else {
                send(s, textReply("好的"))
            }
        }.use { srv ->
            run(
                srv.port,
                cfg(srv.port).copy(
                    memoryOn = true,
                    memoryInject = true,
                    memoryApply = { _, _ ->
                        touched = true
                        "不该走到这里"
                    },
                ),
            )
        }
        assertFalse("非法 action 不应该被执行", touched)
    }
}
