package com.xuanhong.whale.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private sealed interface Block {
    data class Code(val lang: String, val body: String) : Block
    data class Head(val level: Int, val body: String) : Block
    data class Bullets(val items: List<String>) : Block
    data class Ordered(val items: List<String>) : Block
    data class Quote(val body: String) : Block
    data class Para(val body: String) : Block
    data object Rule : Block
}

private fun splitBlocks(src: String): List<Block> {
    val out = mutableListOf<Block>()
    val lines = src.replace("\r\n", "\n").split("\n")
    var i = 0
    val para = StringBuilder()

    fun flushPara() {
        if (para.isNotBlank()) out.add(Block.Para(para.toString().trim()))
        para.setLength(0)
    }

    while (i < lines.size) {
        val line = lines[i]
        val t = line.trim()

        when {
            t.startsWith("```") -> {
                flushPara()
                val lang = t.removePrefix("```").trim()
                val body = StringBuilder()
                i++
                while (i < lines.size && !lines[i].trim().startsWith("```")) {
                    body.append(lines[i]).append("\n")
                    i++
                }
                out.add(Block.Code(lang, body.toString().trimEnd()))
            }

            t == "---" || t == "***" || t == "___" -> {
                flushPara(); out.add(Block.Rule)
            }

            t.startsWith("### ") -> { flushPara(); out.add(Block.Head(3, t.removePrefix("### "))) }
            t.startsWith("## ") -> { flushPara(); out.add(Block.Head(2, t.removePrefix("## "))) }
            t.startsWith("# ") -> { flushPara(); out.add(Block.Head(1, t.removePrefix("# "))) }

            t.startsWith("> ") || t == ">" -> {
                flushPara()
                val q = StringBuilder()
                while (i < lines.size && (lines[i].trim().startsWith(">") )) {
                    q.append(lines[i].trim().removePrefix(">").trim()).append("\n")
                    i++
                }
                out.add(Block.Quote(q.toString().trim()))
                continue
            }

            Regex("^[-*+]\\s+").containsMatchIn(t) -> {
                flushPara()
                val items = mutableListOf<String>()
                while (i < lines.size) {
                    val l = lines[i].trim()
                    if (Regex("^[-*+]\\s+").containsMatchIn(l)) {
                        items.add(l.replaceFirst(Regex("^[-*+]\\s+"), ""))
                        i++
                    } else if (l.isEmpty()) break
                    else if (l.startsWith("  ") || l.startsWith("\t")) {
                        if (items.isNotEmpty()) items[items.lastIndex] += " " + l.trim()
                        i++
                    } else break
                }
                out.add(Block.Bullets(items))
                continue
            }

            Regex("^\\d+[.)]\\s+").containsMatchIn(t) -> {
                flushPara()
                val items = mutableListOf<String>()
                while (i < lines.size) {
                    val l = lines[i].trim()
                    if (Regex("^\\d+[.)]\\s+").containsMatchIn(l)) {
                        items.add(l.replaceFirst(Regex("^\\d+[.)]\\s+"), ""))
                        i++
                    } else if (l.isEmpty()) break
                    else break
                }
                out.add(Block.Ordered(items))
                continue
            }

            t.isEmpty() -> flushPara()

            else -> para.append(line).append("\n")
        }
        i++
    }
    flushPara()
    return out
}

/** 行内解析：`code` **bold** *italic* [text](url) */
fun mdInline(
    text: String,
    body: Color,
    accent: Color,
    codeBg: Color,
    codeFg: Color,
): AnnotatedString = buildAnnotatedString {
    var i = 0
    while (i < text.length) {
        when {
            text[i] == '`' -> {
                val end = text.indexOf('`', i + 1)
                if (end > i) {
                    pushStyle(SpanStyle(fontFamily = FontFamily.Monospace, fontSize = 13.sp, background = codeBg, color = codeFg))
                    append(text.substring(i + 1, end))
                    pop()
                    i = end + 1
                } else { append(text[i]); i++ }
            }

            text.startsWith("**", i) -> {
                val end = text.indexOf("**", i + 2)
                if (end > i) {
                    pushStyle(SpanStyle(fontWeight = FontWeight.SemiBold, color = body))
                    appendInline(text.substring(i + 2, end), body, accent, codeBg, codeFg)
                    pop()
                    i = end + 2
                } else { append(text[i]); i++ }
            }

            text.startsWith("[", i) -> {
                val close = text.indexOf(']', i + 1)
                val open = if (close > 0 && close + 1 < text.length && text[close + 1] == '(') {
                    text.indexOf(')', close + 2)
                } else -1
                if (close > 0 && open > close) {
                    pushStyle(SpanStyle(color = accent, textDecoration = TextDecoration.Underline))
                    append(text.substring(i + 1, close))
                    pop()
                    i = open + 1
                } else { append(text[i]); i++ }
            }

            text[i] == '*' && i + 1 < text.length && text[i + 1] != '*' -> {
                val end = text.indexOf('*', i + 1)
                if (end > i) {
                    pushStyle(SpanStyle(fontStyle = FontStyle.Italic))
                    append(text.substring(i + 1, end))
                    pop()
                    i = end + 1
                } else { append(text[i]); i++ }
            }

            else -> { append(text[i]); i++ }
        }
    }
}

private fun androidx.compose.ui.text.AnnotatedString.Builder.appendInline(
    s: String, body: Color, accent: Color, codeBg: Color, codeFg: Color,
) {
    append(mdInline(s, body, accent, codeBg, codeFg))
}

/** 渲染 Markdown 到 Compose */
@Composable
fun MarkdownText(
    text: String,
    body: Color,
    accent: Color,
    codeBg: Color,
    codeFg: Color = body,
    fontSize: Int = 15,
    bodyFont: FontFamily = FontFamily.Default,
) {
    val blocks = remember(text) { splitBlocks(text) }
    // 包一层才能长按选中、走系统复制菜单
    SelectionContainer {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            blocks.forEach { b ->
                when (b) {
                is Block.Para -> Text(
                    mdInline(b.body, body, accent, codeBg, codeFg),
                    fontSize = fontSize.sp,
                    lineHeight = (fontSize * 1.62).sp,
                    color = body,
                    fontFamily = bodyFont,
                )

                is Block.Head -> Text(
                    mdInline(b.body, body, accent, codeBg, codeFg),
                    fontSize = when (b.level) { 1 -> 21.sp; 2 -> 18.sp; else -> 16.sp },
                    fontWeight = FontWeight.SemiBold,
                    color = body,
                    fontFamily = bodyFont,
                    lineHeight = when (b.level) { 1 -> 30.sp; 2 -> 27.sp; else -> 25.sp },
                )

                is Block.Bullets -> Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    b.items.forEach { item ->
                        Row {
                            Text("•", color = accent, fontSize = fontSize.sp, modifier = Modifier.padding(end = 8.dp))
                            Text(
                                mdInline(item, body, accent, codeBg, codeFg),
                                fontSize = fontSize.sp,
                                lineHeight = (fontSize * 1.6).sp,
                                color = body,
                                fontFamily = bodyFont,
                            )
                        }
                    }
                }

                is Block.Ordered -> Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    b.items.forEachIndexed { idx, item ->
                        Row {
                            Text("${idx + 1}.", color = accent, fontSize = fontSize.sp, modifier = Modifier.padding(end = 8.dp))
                            Text(
                                mdInline(item, body, accent, codeBg, codeFg),
                                fontSize = fontSize.sp,
                                lineHeight = (fontSize * 1.6).sp,
                                color = body,
                                fontFamily = bodyFont,
                            )
                        }
                    }
                }

                is Block.Quote -> Row {
                    Box(
                        Modifier
                            .padding(end = 10.dp)
                            .background(accent.copy(alpha = 0.45f))
                            .fillMaxWidth(0f)
                    ) {}
                    Box(
                        Modifier
                            .background(codeBg, RoundedCornerShape(6.dp))
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Text(
                            mdInline(b.body, body, accent, codeBg, codeFg),
                            fontSize = (fontSize - 1).sp,
                            lineHeight = ((fontSize - 1) * 1.6).sp,
                            color = body.copy(alpha = 0.82f),
                            fontFamily = bodyFont,
                        )
                    }
                }

                Block.Rule -> Box(
                    Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp)
                        .background(body.copy(alpha = 0.10f))
                        .padding(top = 1.dp)
                ) {}

                is Block.Code -> Column(
                    Modifier
                        .fillMaxWidth()
                        .background(codeBg, RoundedCornerShape(12.dp))
                        .padding(12.dp)
                ) {
                    if (b.lang.isNotBlank()) {
                        Text(
                            b.lang,
                            color = body.copy(alpha = 0.45f),
                            fontSize = 11.sp,
                            modifier = Modifier.padding(bottom = 6.dp)
                        )
                    }
                    Text(
                        b.body,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.5.sp,
                        lineHeight = 19.sp,
                        color = codeFg,
                        modifier = Modifier.horizontalScroll(rememberScrollState())
                    )
                }
            }
        }
    }
    }
}
