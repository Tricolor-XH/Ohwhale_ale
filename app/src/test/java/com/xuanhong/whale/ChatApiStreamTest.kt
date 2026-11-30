package com.xuanhong.whale

import com.xuanhong.whale.data.ApiErrorKind
import com.xuanhong.whale.data.ApiFailure
import com.xuanhong.whale.data.ChatApi
import com.xuanhong.whale.data.ChatRequestConfig
import com.xuanhong.whale.data.Msg
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.Closeable
import java.net.ServerSocket
import java.net.Socket
import kotlin.concurrent.thread

/**
 * 用本地假服务器真跑一遍 HTTP 流，验证 SSE 解析和错误分类，
 * 不是只靠编译通过来赌。每个用例自己起一个端口。
 */
class ChatApiStreamTest {

    private class FakeServer(private val reply: (Socket) -> Unit) : Closeable {
        private val server = ServerSocket(0)
        val port: Int get() = server.localPort

        init {
            thread(isDaemon = true) {
                while (!server.isClosed) {
                    val s = runCatching { server.accept() }.getOrNull() ?: break
                    runCatching { reply(s) }
                    runCatching { s.close() }
                }
            }
        }

        override fun close() {
            runCatching { server.close() }
        }
    }

    private fun readRequestHead(socket: Socket) {
        val input = socket.getInputStream().bufferedReader()
        while (true) {
            val line = input.readLine() ?: return
            if (line.isEmpty()) return
        }
    }

    private fun respond(
        socket: Socket,
        body: String,
        status: String = "200 OK",
        contentType: String = "text/event-stream",
    ) {
        readRequestHead(socket)
        val bytes = body.toByteArray(Charsets.UTF_8)
        val head = buildString {
            append("HTTP/1.1 ").append(status).append("\r\n")
            append("Content-Type: ").append(contentType).append("\r\n")
            append("Content-Length: ").append(bytes.size).append("\r\n")
            append("Connection: close\r\n\r\n")
        }
        val out = socket.getOutputStream()
        out.write(head.toByteArray(Charsets.UTF_8))
        out.write(bytes)
        out.flush()
    }

    private fun cfg(port: Int) = ChatRequestConfig(
        baseUrl = "http://127.0.0.1:$port",
        apiKey = "test-key",
        model = "deepseek-flash",
    )

    private fun ask(port: Int, onDelta: (String) -> Unit = {}, onFinish: (String?) -> Unit = {}) =
        runBlocking {
            ChatApi.stream(
                cfg = cfg(port),
                history = listOf(Msg(role = "user", content = "hi")),
                onDelta = onDelta,
                onReasoning = {},
                onFinish = onFinish,
            )
        }

    @Test
    fun `normal stream with crlf and done marker`() {
        val body = buildString {
            append("data: {\"choices\":[{\"index\":0,\"delta\":{\"content\":\"你\"}}]}\r\n\r\n")
            append("data: {\"choices\":[{\"index\":0,\"delta\":{\"content\":\"好\"},\"finish_reason\":\"stop\"}]}\r\n\r\n")
            append("data: {\"choices\":[],\"usage\":{\"prompt_tokens\":10,\"completion_tokens\":2}}\r\n\r\n")
            append("data: [DONE]\r\n\r\n")
        }
        var finish: String? = null
        val deltas = StringBuilder()
        FakeServer { respond(it, body) }.use { srv ->
            val text = ask(srv.port, { d -> deltas.append(d) }, { finish = it })
            assertEquals("你好", text)
            assertEquals("你好", deltas.toString())
        }
        assertEquals("stop", finish)
    }

    @Test
    fun `bare cr line endings are accepted`() {
        // 部分网关会发裸 CR，逐行 readLine 的解析器在这里会漏内容
        val body = "data: {\"choices\":[{\"index\":0,\"delta\":{\"content\":\"ok\"},\"finish_reason\":\"stop\"}]}\r\r"
        FakeServer { respond(it, body) }.use { srv ->
            assertEquals("ok", ask(srv.port))
        }
    }

    @Test
    fun `reasoning content goes to its own channel`() {
        val body = buildString {
            append("data: {\"choices\":[{\"index\":0,\"delta\":{\"reasoning_content\":\"想\"}}]}\n\n")
            append("data: {\"choices\":[{\"index\":0,\"delta\":{\"content\":\"答\"},\"finish_reason\":\"stop\"}]}\n\n")
            append("data: [DONE]\n\n")
        }
        val thought = StringBuilder()
        FakeServer { respond(it, body) }.use { srv ->
            runBlocking {
                ChatApi.stream(
                    cfg = cfg(srv.port),
                    history = listOf(Msg(role = "user", content = "hi")),
                    onDelta = {},
                    onReasoning = { thought.append(it) },
                )
            }
        }
        assertEquals("想", thought.toString())
    }

    @Test
    fun `stream that ends without finish marker is interrupted`() {
        val body = "data: {\"choices\":[{\"index\":0,\"delta\":{\"content\":\"半截\"}}]}\n\n"
        FakeServer { respond(it, body) }.use { srv ->
            val e = runCatching { ask(srv.port) }.exceptionOrNull()
            assertTrue("应该抛 ApiFailure，实际 $e", e is ApiFailure)
            assertEquals(ApiErrorKind.INTERRUPTED, (e as ApiFailure).kind)
            // 已经收到的内容要能留住
            assertEquals("半截", e.partial)
            // 断流换通道也没用，不该触发备用
            assertEquals(false, e.failoverWorthy)
        }
    }

    @Test
    fun `non event stream response is a protocol error`() {
        FakeServer {
            respond(it, """{"error":{"message":"bad"}}""", contentType = "application/json")
        }.use { srv ->
            val e = runCatching { ask(srv.port) }.exceptionOrNull()
            assertTrue(e is ApiFailure)
            assertEquals(ApiErrorKind.PROTOCOL, (e as ApiFailure).kind)
        }
    }

    @Test
    fun `rate limit is http error and worth failing over`() {
        FakeServer {
            respond(it, """{"error":{"message":"rate limited"}}""", status = "429 Too Many Requests")
        }.use { srv ->
            val e = runCatching { ask(srv.port) }.exceptionOrNull()
            assertTrue(e is ApiFailure)
            val f = e as ApiFailure
            assertEquals(ApiErrorKind.HTTP, f.kind)
            assertEquals(429, f.status)
            assertTrue(f.failoverWorthy)
        }
    }

    @Test
    fun `bad request is not worth failing over`() {
        FakeServer {
            respond(it, """{"error":{"message":"invalid model"}}""", status = "400 Bad Request")
        }.use { srv ->
            val e = runCatching { ask(srv.port) }.exceptionOrNull() as ApiFailure
            assertEquals(ApiErrorKind.HTTP, e.kind)
            assertEquals(false, e.failoverWorthy)
        }
    }

    @Test
    fun `in stream error frame is reported as stream error`() {
        val body = buildString {
            append("data: {\"choices\":[{\"index\":0,\"delta\":{\"content\":\"开头\"}}]}\n\n")
            append("data: {\"error\":{\"message\":\"upstream timeout\"}}\n\n")
        }
        FakeServer { respond(it, body) }.use { srv ->
            val e = runCatching { ask(srv.port) }.exceptionOrNull() as ApiFailure
            assertEquals(ApiErrorKind.STREAM, e.kind)
            assertTrue(e.message.contains("upstream timeout"))
            assertEquals("开头", e.partial)
        }
    }

    @Test
    fun `peg native error is translated into something actionable`() {
        // LM Studio / llama.cpp 解析 gpt-oss 的 Harmony 输出失败时的原文
        val body = buildString {
            append("data: {\"choices\":[{\"index\":0,\"delta\":{\"reasoning_content\":\"thinking\"}}]}\n\n")
            append(
                "data: {\"error\":{\"code\":500,\"message\":\"The model produced output that does not " +
                    "match the expected peg-native format\",\"type\":\"server_error\"}}\n\n"
            )
        }
        FakeServer { respond(it, body) }.use { srv ->
            val e = runCatching { ask(srv.port) }.exceptionOrNull() as ApiFailure
            assertEquals(ApiErrorKind.STREAM, e.kind)
            // 要给出能动手的建议，而不是让用户去猜 peg-native 是什么
            assertTrue("缺少联网搜索的提示：${e.message}", e.message.contains("联网搜索"))
            // 原文保留，方便贴给模型作者排查
            assertTrue("原文被吃掉了", e.message.contains("peg-native"))
        }
    }
}
