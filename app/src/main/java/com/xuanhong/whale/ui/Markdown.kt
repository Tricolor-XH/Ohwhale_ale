package com.xuanhong.whale.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import com.caverock.androidsvg.SVG
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

internal sealed interface Block {
    data class Code(val lang: String, val body: String) : Block
    data class Head(val level: Int, val body: String) : Block
    data class Bullets(val items: List<String>) : Block
    data class Ordered(val items: List<String>) : Block
    data class Quote(val body: String) : Block
    data class Para(val body: String) : Block
    /** 表格：表头 + 数据行，单元格里允许行内格式 */
    data class Table(val header: List<String>, val rows: List<List<String>>) : Block
    data object Rule : Block
}

/** 把 `| a | b |` 拆成 ["a","b"] */
private fun parseTableRow(line: String): List<String> =
    line.trim().trim('|').split('|').map { it.trim() }

/** 分隔行长得像 |---|:---:|---| */
private fun isTableSeparator(cells: List<String>): Boolean =
    cells.isNotEmpty() && cells.all { cell ->
        cell.isNotEmpty() && cell.all { it == '-' || it == ':' }
    }

internal fun splitBlocks(src: String): List<Block> {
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

            // 表格：连续的以 | 开头的行，第二行是 --- 分隔。
            // 不是合法表格就退回普通段落，别把 | 当格式吃掉
            t.startsWith("|") -> {
                flushPara()
                val raw = mutableListOf<List<String>>()
                while (i < lines.size && lines[i].trim().startsWith("|")) {
                    raw.add(parseTableRow(lines[i]))
                    i++
                }
                val sep = raw.getOrNull(1)
                if (raw.size >= 2 && sep != null && isTableSeparator(sep)) {
                    out.add(Block.Table(raw.first(), raw.drop(2)))
                } else {
                    raw.forEach { r ->
                        para.append("| ").append(r.joinToString(" | ")).append(" |\n")
                    }
                }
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

                is Block.Table -> MarkdownTable(
                    header = b.header,
                    rows = b.rows,
                    body = body,
                    accent = accent,
                    codeBg = codeBg,
                    codeFg = codeFg,
                    fontSize = fontSize,
                    bodyFont = bodyFont,
                )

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

                is Block.Code -> if (b.lang.equals("svg", ignoreCase = true)) {
                    SvgBlock(
                        code = b.body,
                        body = body,
                        accent = accent,
                        codeBg = codeBg,
                        codeFg = codeFg,
                        bodyFont = bodyFont,
                    )
                } else {
                    Column(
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
}

/**
 * Markdown 表格。
 *
 * 宽度按每列最长内容估算，窄列不浪费空间；总宽超屏就横向滚动 ——
 * 不做等分挤压，中文列等分后经常变成一字一行。
 */
@Composable
private fun MarkdownTable(
    header: List<String>,
    rows: List<List<String>>,
    body: Color,
    accent: Color,
    codeBg: Color,
    codeFg: Color,
    fontSize: Int,
    bodyFont: FontFamily,
) {
    val cols = maxOf(header.size, rows.maxOfOrNull { it.size } ?: 0)
    if (cols == 0) return

    // 粗略按字符数估宽：中文约等于字号，英文窄，取 0.72 折中
    val widths = remember(header, rows, fontSize) {
        (0 until cols).map { c ->
            val longest = (listOf(header) + rows)
                .maxOfOrNull { it.getOrNull(c)?.length ?: 0 } ?: 0
            (longest * fontSize * 0.72f).dp.coerceIn(72.dp, 260.dp)
        }
    }
    val totalWidth = widths.fold(0.dp) { acc, w -> acc + w }

    val line = body.copy(alpha = 0.15f)
    val headerBg = body.copy(alpha = 0.06f)

    Column(
        Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .clip(RoundedCornerShape(10.dp))
            .border(1.dp, line, RoundedCornerShape(10.dp))
    ) {
        Row(Modifier.background(headerBg)) {
            for (c in 0 until cols) {
                TableCell(
                    text = header.getOrNull(c).orEmpty(),
                    isHeader = true,
                    width = widths[c],
                    body = body, accent = accent,
                    codeBg = codeBg, codeFg = codeFg,
                    fontSize = fontSize, bodyFont = bodyFont,
                )
            }
        }
        rows.forEach { row ->
            Box(Modifier.width(totalWidth).height(1.dp).background(line))
            Row {
                for (c in 0 until cols) {
                    TableCell(
                        text = row.getOrNull(c).orEmpty(),
                        isHeader = false,
                        width = widths[c],
                        body = body, accent = accent,
                        codeBg = codeBg, codeFg = codeFg,
                        fontSize = fontSize, bodyFont = bodyFont,
                    )
                }
            }
        }
    }
}

@Composable
private fun TableCell(
    text: String,
    isHeader: Boolean,
    width: androidx.compose.ui.unit.Dp,
    body: Color,
    accent: Color,
    codeBg: Color,
    codeFg: Color,
    fontSize: Int,
    bodyFont: FontFamily,
) {
    Text(
        mdInline(text, body, accent, codeBg, codeFg),
        modifier = Modifier
            .width(width)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        color = if (isHeader) body else body.copy(alpha = 0.9f),
        fontSize = (fontSize * 0.92f).sp,
        lineHeight = (fontSize * 1.45f).sp,
        fontWeight = if (isHeader) FontWeight.SemiBold else FontWeight.Normal,
        fontFamily = bodyFont,
    )
}


/**
 * SVG 代码块。
 *
 * 模型画示意图时通常直接吐 ```svg，之前这里只会显示一坨源码。
 * 现在当场渲染成图，源码折叠在下面 —— 想核对时还能看到原始代码。
 */
@Composable
private fun SvgBlock(
    code: String,
    body: Color,
    accent: Color,
    codeBg: Color,
    codeFg: Color,
    bodyFont: FontFamily,
) {
    var bmp by remember(code) { mutableStateOf<Bitmap?>(null) }
    var loading by remember(code) { mutableStateOf(true) }
    var showCode by remember(code) { mutableStateOf(false) }
    var zoom by remember(code) { mutableStateOf(false) }

    LaunchedEffect(code) {
        loading = true
        bmp = withContext(Dispatchers.Default) { renderSvgToBitmap(code) }
        loading = false
    }

    // 示意图基本是黑线，不管深浅模式都给一块纸白底，否则深色下完全看不见
    val paper = Color(0xFFF7F8FA)
    val ink = Color(0xFF6B7078)

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        when {
            loading -> Box(
                Modifier
                    .fillMaxWidth()
                    .height(92.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(paper),
                contentAlignment = Alignment.Center,
            ) {
                Text("正在绘制…", color = ink, fontSize = 12.sp)
            }

            bmp != null -> Image(
                bitmap = bmp!!.asImageBitmap(),
                contentDescription = "示意图",
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(paper)
                    .clickable { zoom = true }
                    .padding(8.dp),
            )

            else -> Text(
                "这段 SVG 没画出来，下面是源码",
                color = body.copy(alpha = 0.6f),
                fontSize = 12.sp,
            )
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (showCode) "收起源码" else "查看源码",
                color = accent,
                fontSize = 12.sp,
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .clickable { showCode = !showCode }
                    .padding(horizontal = 6.dp, vertical = 3.dp),
            )
            if (bmp != null) {
                Text(
                    "  点图可放大",
                    color = body.copy(alpha = 0.45f),
                    fontSize = 11.sp,
                )
            }
        }

        if (showCode) {
            Text(
                code,
                color = codeFg,
                fontSize = 12.sp,
                lineHeight = 18.sp,
                fontFamily = FontFamily.Monospace,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(codeBg)
                    .padding(10.dp)
                    .horizontalScroll(rememberScrollState()),
            )
        }
    }

    if (zoom && bmp != null) {
        BitmapViewerDialog(bmp!!) { zoom = false }
    }
}

/** 在后台线程把 SVG 画成位图。没写宽高的按 viewBox 推，再没有就给个默认值 */
internal fun renderSvgToBitmap(code: String, maxWidth: Int = 1400): Bitmap? = runCatching {
    val svg = SVG.getFromString(code)

    var w = svg.documentWidth
    var h = svg.documentHeight
    if (w <= 0f || h <= 0f) {
        svg.documentViewBox?.let {
            w = it.width()
            h = it.height()
        }
    }
    if (w <= 0f || h <= 0f) {
        w = 480f
        h = 320f
    }

    val scale = if (w > maxWidth) maxWidth / w else 1f
    val outW = (w * scale).roundToInt().coerceIn(1, maxWidth)
    val outH = (h * scale).roundToInt().coerceIn(1, 4000)

    svg.setDocumentWidth(outW.toFloat())
    svg.setDocumentHeight(outH.toFloat())

    val bmp = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
    svg.renderToCanvas(Canvas(bmp))
    bmp
}.getOrNull()
