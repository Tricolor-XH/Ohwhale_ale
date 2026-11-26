package com.xuanhong.whale

import com.xuanhong.whale.data.SseReader
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.StringReader

class SseReaderTest {

    private fun parse(raw: String): List<String> {
        val out = mutableListOf<String>()
        SseReader(StringReader(raw)).read { out.add(it.data) }
        return out
    }

    @Test
    fun `basic stream splits on blank line`() {
        val ev = parse("data: a\n\ndata: b\n\n")
        assertEquals(listOf("a", "b"), ev)
    }

    @Test
    fun `crlf is treated as one newline`() {
        val ev = parse("data: a\r\n\r\ndata: b\r\n\r\n")
        assertEquals(listOf("a", "b"), ev)
    }

    @Test
    fun `bare cr is a valid line break`() {
        val ev = parse("data: a\r\rdata: b\r\r")
        assertEquals(listOf("a", "b"), ev)
    }

    @Test
    fun `multi line data joins with newline`() {
        val ev = parse("data: line1\ndata: line2\n\n")
        assertEquals(listOf("line1\nline2"), ev)
    }

    @Test
    fun `comments and keepalive are ignored`() {
        val ev = parse(": keep-alive\n\ndata: real\n\n")
        assertEquals(listOf("real"), ev)
    }

    @Test
    fun `event and id fields are captured`() {
        val events = mutableListOf<String>()
        var lastEvent = ""
        var lastId = ""
        SseReader(StringReader("event: delta\nid: 42\ndata: x\n\n")).read {
            lastEvent = it.event
            lastId = it.lastEventId
            events.add(it.data)
        }
        assertEquals(listOf("x"), events)
        assertEquals("delta", lastEvent)
        assertEquals("42", lastId)
    }

    @Test
    fun `data without trailing blank line is still delivered`() {
        // 有些网关最后一条 chunk 不带空行，丢了就会漏掉 usage
        assertEquals(listOf("tail"), parse("data: tail"))
    }

    @Test
    fun `empty data field counts as an event with empty body`() {
        // 规范里 "data:" 空值也是有 data 的，只是内容为空
        assertEquals(listOf(""), parse("data:\n\n"))
    }

    @Test
    fun `payload larger than the read buffer survives`() {
        val big = "x".repeat(20_000)
        val ev = parse("data: $big\n\n")
        assertEquals(1, ev.size)
        assertEquals(big.length, ev[0].length)
    }

    @Test
    fun `json payload keeps its braces`() {
        val json = """{"choices":[{"delta":{"content":"hi"}}]}"""
        assertEquals(listOf(json), parse("data: $json\n\n"))
    }

    @Test
    fun `field without colon is treated as empty field name`() {
        // 规范：没有冒号的行，字段名是整行、值为空；未知字段忽略
        assertEquals(listOf("ok"), parse("bogus\ndata: ok\n\n"))
    }
}
