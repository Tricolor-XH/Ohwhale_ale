package com.xuanhong.whale

import com.xuanhong.whale.data.ApiErrorKind
import com.xuanhong.whale.data.ApiFailure
import com.xuanhong.whale.data.ChatApi
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.Closeable
import java.net.ServerSocket
import java.net.Socket
import java.util.Collections
import kotlin.concurrent.thread

/**
 * 模型列表接口的行为：形状兼容、路径回退、失败不瞎试。
 * 同样用本地假服务器，不依赖真服务商。
 */
class FetchModelsTest {

    private class Server(handler: (String) -> Pair<String, String>) : Closeable {
        private val ss = ServerSocket(0)
        val port: Int get() = ss.localPort
        val paths: MutableList<String> = Collections.synchronizedList(mutableListOf())

        init {
            thread(isDaemon = true) {
                while (!ss.isClosed) {
                    val s: Socket = runCatching { ss.accept() }.getOrNull() ?: break
                    runCatching {
                        val input = s.getInputStream().bufferedReader()
                        val requestLine = input.readLine().orEmpty()
                        val path = requestLine.split(" ").getOrNull(1).orEmpty()
                        paths.add(path)
                        while (true) {
                            val line = input.readLine() ?: break
                            if (line.isEmpty()) break
                        }
                        val (status, body) = handler(path)
                        val bytes = body.toByteArray(Charsets.UTF_8)
                        val head = buildString {
                            append("HTTP/1.1 ").append(status).append("\r\n")
                            append("Content-Type: application/json\r\n")
                            append("Content-Length: ").append(bytes.size).append("\r\n")
                            append("Connection: close\r\n\r\n")
                        }
                        val out = s.getOutputStream()
                        out.write(head.toByteArray(Charsets.UTF_8))
                        out.write(bytes)
                        out.flush()
                    }
                    runCatching { s.close() }
                }
            }
        }

        override fun close() {
            runCatching { ss.close() }
        }
    }

    private fun base(port: Int) = "http://127.0.0.1:$port"

    @Test
    fun `openai data shape`() {
        Server { "200 OK" to """{"data":[{"id":"m1"},{"id":"m2"}]}""" }.use { srv ->
            val list = runBlocking { ChatApi.fetchModels(base(srv.port), "k") }
            assertEquals(listOf("m1", "m2"), list)
            assertEquals(listOf("/models"), srv.paths)
        }
    }

    @Test
    fun `models array shape`() {
        Server { "200 OK" to """{"models":["a","b"]}""" }.use { srv ->
            assertEquals(listOf("a", "b"), runBlocking { ChatApi.fetchModels(base(srv.port), "k") })
        }
    }

    @Test
    fun `bare array shape`() {
        Server { "200 OK" to """[{"id":"only"}]""" }.use { srv ->
            assertEquals(listOf("only"), runBlocking { ChatApi.fetchModels(base(srv.port), "k") })
        }
    }

    @Test
    fun `falls back to v1 path when root returns 404`() {
        Server { path ->
            if (path.startsWith("/v1/models")) {
                "200 OK" to """{"data":[{"id":"via-v1"}]}"""
            } else {
                "404 Not Found" to "nope"
            }
        }.use { srv ->
            val list = runBlocking { ChatApi.fetchModels(base(srv.port), "k") }
            assertEquals(listOf("via-v1"), list)
            // 先试 /models，404 之后才试 /v1/models
            assertEquals(listOf("/models", "/v1/models"), srv.paths)
        }
    }

    @Test
    fun `strips chat completions suffix`() {
        Server { path ->
            if (path == "/models") "200 OK" to """{"data":[{"id":"ok"}]}""" else "404 Not Found" to ""
        }.use { srv ->
            val list = runBlocking {
                ChatApi.fetchModels("http://127.0.0.1:${srv.port}/chat/completions", "k")
            }
            assertEquals(listOf("ok"), list)
        }
    }

    @Test
    fun `auth failure does not try another path`() {
        Server { "401 Unauthorized" to """{"error":{"message":"bad key"}}""" }.use { srv ->
            val e = runCatching { runBlocking { ChatApi.fetchModels(base(srv.port), "k") } }
                .exceptionOrNull()
            assertTrue("应该抛 ApiFailure，实际 $e", e is ApiFailure)
            assertEquals(ApiErrorKind.HTTP, (e as ApiFailure).kind)
            assertEquals(401, e.status)
            // 鉴权错换路径也没用，只应请求一次
            assertEquals(1, srv.paths.size)
        }
    }

    @Test
    fun `empty list is reported instead of silently returning nothing`() {
        Server { "200 OK" to """{"data":[]}""" }.use { srv ->
            val e = runCatching { runBlocking { ChatApi.fetchModels(base(srv.port), "k") } }
                .exceptionOrNull()
            assertTrue(e is ApiFailure)
            assertEquals(ApiErrorKind.PROTOCOL, (e as ApiFailure).kind)
        }
    }

    @Test
    fun `blank base url fails without any request`() {
        val e = runCatching { runBlocking { ChatApi.fetchModels("   ", "k") } }.exceptionOrNull()
        assertTrue(e is ApiFailure)
        assertEquals(ApiErrorKind.PROTOCOL, (e as ApiFailure).kind)
    }
}
