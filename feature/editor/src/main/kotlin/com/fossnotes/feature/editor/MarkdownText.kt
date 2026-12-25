package com.fossnotes.feature.editor

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fossnotes.core.designsystem.LucideIcons
import com.fossnotes.core.designsystem.NoteinTheme
import com.fossnotes.core.designsystem.tr
import kotlinx.coroutines.delay

sealed interface MarkdownBlock {
    data class Heading(val level: Int, val text: String) : MarkdownBlock
    data class Paragraph(val text: String) : MarkdownBlock
    data class CodeBlock(val language: String, val code: String) : MarkdownBlock
    data class BulletList(val items: List<String>) : MarkdownBlock
    data class OrderedList(val items: List<Pair<Int, String>>) : MarkdownBlock
    data class Blockquote(val lines: List<String>) : MarkdownBlock
    data class Table(val headers: List<String>, val rows: List<List<String>>) : MarkdownBlock
    data object HorizontalRule : MarkdownBlock
}

sealed interface MarkdownInline {
    data class Plain(val text: String) : MarkdownInline
    data class Bold(val text: String) : MarkdownInline
    data class Italic(val text: String) : MarkdownInline
    data class BoldItalic(val text: String) : MarkdownInline
    data class Strikethrough(val text: String) : MarkdownInline
    data class InlineCode(val code: String) : MarkdownInline
    data class Link(val label: String, val url: String) : MarkdownInline
}

/**
 * Pure-Kotlin Markdown block & inline parser for AI chat responses.
 * Supports ATX headings, paragraphs, fenced code blocks, bullet/numbered lists,
 * blockquotes, horizontal rules, pipe tables, bold/italic/strikethrough, inline code, and links.
 */
object MarkdownParser {
    private val headingRegex = Regex("^(#{1,6})\\s+(.+)$")
    private val hrRegex = Regex("^\\s*([-*_])(\\s*\\1){2,}\\s*$")
    private val bulletRegex = Regex("^\\s*[-*•+]\\s+(.+)$")
    private val orderedRegex = Regex("^\\s*(\\d+)[.)]\\s+(.+)$")
    private val tableSepRegex = Regex("^\\s*\\|?\\s*:?-{3,}:?\\s*(\\|\\s*:?-{3,}:?\\s*)+\\|?\\s*$")

    fun parseBlocks(markdown: String): List<MarkdownBlock> {
        val lines = markdown.replace("\r\n", "\n").replace("\r", "\n").lines()
        val blocks = mutableListOf<MarkdownBlock>()
        var i = 0
        while (i < lines.size) {
            val raw = lines[i]
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) {
                i++
                continue
            }

            // 1. Fenced code block (``` or ~~~)
            if (trimmed.startsWith("```") || trimmed.startsWith("~~~")) {
                val fence = trimmed.take(3)
                val lang = trimmed.removePrefix(fence).trim()
                val codeLines = mutableListOf<String>()
                i++
                while (i < lines.size && !lines[i].trim().startsWith(fence)) {
                    codeLines.add(lines[i])
                    i++
                }
                if (i < lines.size) i++ // consume closing fence
                blocks.add(MarkdownBlock.CodeBlock(lang, codeLines.joinToString("\n")))
                continue
            }

            // 2. Horizontal rule
            if (hrRegex.matches(trimmed)) {
                blocks.add(MarkdownBlock.HorizontalRule)
                i++
                continue
            }

            // 3. Heading
            val headingMatch = headingRegex.matchEntire(trimmed)
            if (headingMatch != null) {
                val level = headingMatch.groupValues[1].length.coerceIn(1, 6)
                val text = headingMatch.groupValues[2].trimEnd('#').trim()
                blocks.add(MarkdownBlock.Heading(level, text))
                i++
                continue
            }

            // 4. Markdown Table (header line + |---|---| separator)
            if (raw.contains('|') && i + 1 < lines.size && tableSepRegex.matches(lines[i + 1])) {
                val headers = splitTableRow(raw)
                i += 2
                val rows = mutableListOf<List<String>>()
                while (i < lines.size && lines[i].contains('|') && lines[i].trim().isNotEmpty()) {
                    rows.add(splitTableRow(lines[i]))
                    i++
                }
                blocks.add(MarkdownBlock.Table(headers, rows))
                continue
            }

            // 5. Blockquote
            if (trimmed.startsWith(">")) {
                val quoteLines = mutableListOf<String>()
                while (i < lines.size && lines[i].trim().startsWith(">")) {
                    quoteLines.add(lines[i].trim().removePrefix(">").trimStart())
                    i++
                }
                blocks.add(MarkdownBlock.Blockquote(quoteLines))
                continue
            }

            // 6. Bullet list
            if (bulletRegex.matches(raw)) {
                val items = mutableListOf<String>()
                while (i < lines.size) {
                    val m = bulletRegex.matchEntire(lines[i]) ?: break
                    items.add(m.groupValues[1].trim())
                    i++
                }
                blocks.add(MarkdownBlock.BulletList(items))
                continue
            }

            // 7. Ordered list
            if (orderedRegex.matches(raw)) {
                val items = mutableListOf<Pair<Int, String>>()
                while (i < lines.size) {
                    val m = orderedRegex.matchEntire(lines[i]) ?: break
                    val num = m.groupValues[1].toIntOrNull() ?: (items.size + 1)
                    items.add(num to m.groupValues[2].trim())
                    i++
                }
                blocks.add(MarkdownBlock.OrderedList(items))
                continue
            }

            // 8. Paragraph (accumulate until next blank line or structural marker)
            val paraLines = mutableListOf<String>()
            while (i < lines.size) {
                val cur = lines[i]
                val t = cur.trim()
                if (t.isEmpty()) break
                if (paraLines.isNotEmpty() && isStructuralStart(cur, lines.getOrNull(i + 1))) break
                paraLines.add(t)
                i++
            }
            if (paraLines.isNotEmpty()) {
                blocks.add(MarkdownBlock.Paragraph(paraLines.joinToString(" ")))
            }
        }
        return blocks
    }

    private fun isStructuralStart(line: String, nextLine: String?): Boolean {
        val t = line.trim()
        if (t.startsWith("```") || t.startsWith("~~~")) return true
        if (hrRegex.matches(t)) return true
        if (headingRegex.matches(t)) return true
        if (t.startsWith(">")) return true
        if (bulletRegex.matches(line)) return true
        if (orderedRegex.matches(line)) return true
        if (line.contains('|') && nextLine != null && tableSepRegex.matches(nextLine)) return true
        return false
    }

    private fun splitTableRow(row: String): List<String> {
        var s = row.trim()
        if (s.startsWith("|")) s = s.substring(1)
        if (s.endsWith("|")) s = s.dropLast(1)
        return s.split('|').map { it.trim() }
    }

    fun parseInline(text: String): List<MarkdownInline> {
        val result = mutableListOf<MarkdownInline>()
        val plainBuf = StringBuilder()
        var idx = 0
        val n = text.length

        fun flushPlain() {
            if (plainBuf.isNotEmpty()) {
                result.add(MarkdownInline.Plain(plainBuf.toString()))
                plainBuf.setLength(0)
            }
        }

        while (idx < n) {
            // Inline code: `code`
            if (text[idx] == '`') {
                val end = text.indexOf('`', idx + 1)
                if (end > idx + 1) {
                    flushPlain()
                    result.add(MarkdownInline.InlineCode(text.substring(idx + 1, end)))
                    idx = end + 1
                    continue
                }
            }

            // Link: [label](url)
            if (text[idx] == '[') {
                val closeBracket = text.indexOf(']', idx + 1)
                if (closeBracket > idx + 1 && closeBracket + 1 < n && text[closeBracket + 1] == '(') {
                    val closeParen = text.indexOf(')', closeBracket + 2)
                    if (closeParen > closeBracket + 2) {
                        flushPlain()
                        result.add(
                            MarkdownInline.Link(
                                label = text.substring(idx + 1, closeBracket),
                                url = text.substring(closeBracket + 2, closeParen),
                            ),
                        )
                        idx = closeParen + 1
                        continue
                    }
                }
            }

            // Bold+Italic: ***text***
            if (idx + 2 < n && text.startsWith("***", idx)) {
                val end = text.indexOf("***", idx + 3)
                if (end > idx + 3) {
                    flushPlain()
                    result.add(MarkdownInline.BoldItalic(text.substring(idx + 3, end)))
                    idx = end + 3
                    continue
                }
            }

            // Bold: **text** or __text__
            if (idx + 1 < n && (text.startsWith("**", idx) || text.startsWith("__", idx))) {
                val marker = text.substring(idx, idx + 2)
                val end = text.indexOf(marker, idx + 2)
                if (end > idx + 2) {
                    flushPlain()
                    result.add(MarkdownInline.Bold(text.substring(idx + 2, end)))
                    idx = end + 2
                    continue
                }
            }

            // Strikethrough: ~~text~~
            if (idx + 1 < n && text.startsWith("~~", idx)) {
                val end = text.indexOf("~~", idx + 2)
                if (end > idx + 2) {
                    flushPlain()
                    result.add(MarkdownInline.Strikethrough(text.substring(idx + 2, end)))
                    idx = end + 2
                    continue
                }
            }

            // Italic: *text* or _text_ (avoid splitting snake_case words for '_')
            if (text[idx] == '*' || (text[idx] == '_' && (idx == 0 || !text[idx - 1].isLetterOrDigit()))) {
                val ch = text[idx]
                val end = text.indexOf(ch, idx + 1)
                val validEnd = end > idx + 1 &&
                    text[idx + 1] != ' ' &&
                    (ch == '*' || end + 1 >= n || !text[end + 1].isLetterOrDigit())
                if (validEnd) {
                    flushPlain()
                    result.add(MarkdownInline.Italic(text.substring(idx + 1, end)))
                    idx = end + 1
                    continue
                }
            }

            plainBuf.append(text[idx])
            idx++
        }
        flushPlain()
        return result
    }
}

@Composable
fun MarkdownText(
    markdown: String,
    textColor: Color = NoteinTheme.colors.textPrimary,
    fontSize: TextUnit = 14.sp,
    modifier: Modifier = Modifier,
) {
    val colors = NoteinTheme.colors
    val blocks = remember(markdown) { MarkdownParser.parseBlocks(markdown) }
    val codeBg = if (colors.isDark) Color(0xFF14161B) else Color(0xFFECEFF4)
    val inlineCodeBg = if (colors.isDark) Color(0xFF2B2F3A) else Color(0xFFE3E8F0)

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        blocks.forEach { block ->
            when (block) {
                is MarkdownBlock.Heading -> {
                    val hSize = when (block.level) {
                        1 -> 18.sp
                        2 -> 16.sp
                        3 -> 15.sp
                        else -> 14.sp
                    }
                    Text(
                        text = buildInlineAnnotated(block.text, colors.accentBlue, inlineCodeBg),
                        fontSize = hSize,
                        fontWeight = FontWeight.Bold,
                        color = textColor,
                        lineHeight = hSize * 1.35f,
                    )
                }

                is MarkdownBlock.Paragraph -> {
                    Text(
                        text = buildInlineAnnotated(block.text, colors.accentBlue, inlineCodeBg),
                        fontSize = fontSize,
                        color = textColor,
                        lineHeight = fontSize * 1.45f,
                    )
                }

                is MarkdownBlock.BulletList -> {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        block.items.forEach { item ->
                            Row(
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.padding(start = 4.dp),
                            ) {
                                Text(
                                    text = "•",
                                    fontSize = fontSize,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.accentBlue,
                                )
                                Text(
                                    text = buildInlineAnnotated(item, colors.accentBlue, inlineCodeBg),
                                    fontSize = fontSize,
                                    color = textColor,
                                    lineHeight = fontSize * 1.42f,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                }

                is MarkdownBlock.OrderedList -> {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        block.items.forEach { (num, item) ->
                            Row(
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.spacedBy(7.dp),
                                modifier = Modifier.padding(start = 2.dp),
                            ) {
                                Text(
                                    text = "$num.",
                                    fontSize = fontSize,
                                    fontWeight = FontWeight.SemiBold,
                                    color = colors.accentBlue,
                                )
                                Text(
                                    text = buildInlineAnnotated(item, colors.accentBlue, inlineCodeBg),
                                    fontSize = fontSize,
                                    color = textColor,
                                    lineHeight = fontSize * 1.42f,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                }

                is MarkdownBlock.Blockquote -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(IntrinsicSize.Min)
                            .clip(RoundedCornerShape(8.dp))
                            .background(colors.accentBlue.copy(alpha = 0.08f)),
                    ) {
                        Box(
                            modifier = Modifier
                                .width(3.dp)
                                .fillMaxHeight()
                                .background(colors.accentBlue),
                        )
                        Column(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            block.lines.forEach { line ->
                                Text(
                                    text = buildInlineAnnotated(line, colors.accentBlue, inlineCodeBg),
                                    fontSize = (fontSize.value - 0.5f).sp,
                                    fontStyle = FontStyle.Italic,
                                    color = colors.textSecondary,
                                    lineHeight = fontSize * 1.4f,
                                )
                            }
                        }
                    }
                }

                is MarkdownBlock.CodeBlock -> {
                    MarkdownCodeBlockCard(
                        language = block.language,
                        code = block.code,
                        backgroundColor = codeBg,
                    )
                }

                is MarkdownBlock.Table -> {
                    MarkdownTableCard(
                        headers = block.headers,
                        rows = block.rows,
                        textColor = textColor,
                        inlineCodeBg = inlineCodeBg,
                    )
                }

                MarkdownBlock.HorizontalRule -> {
                    HorizontalDivider(
                        color = colors.popoverDivider,
                        modifier = Modifier.padding(vertical = 2.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun MarkdownCodeBlockCard(
    language: String,
    code: String,
    backgroundColor: Color,
) {
    val colors = NoteinTheme.colors
    val context = LocalContext.current
    var copied by remember(code) { mutableStateOf(false) }

    LaunchedEffect(copied) {
        if (copied) {
            delay(1600L)
            copied = false
        }
    }

    Surface(
        shape = RoundedCornerShape(10.dp),
        color = backgroundColor,
        border = BorderStroke(1.dp, colors.pillBorder),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(colors.surfaceBar.copy(alpha = 0.7f))
                    .padding(horizontal = 10.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = language.ifBlank { "code" },
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace,
                    color = colors.textSecondary,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            cm?.setPrimaryClip(ClipData.newPlainText("Code", code))
                            copied = true
                        }
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                ) {
                    Icon(
                        imageVector = if (copied) LucideIcons.Check else LucideIcons.Copy,
                        contentDescription = tr("Copy"),
                        tint = if (copied) colors.accentBlue else colors.textSecondary,
                        modifier = Modifier.size(13.dp),
                    )
                    Text(
                        text = if (copied) tr("Copied") else tr("Copy"),
                        fontSize = 11.sp,
                        color = if (copied) colors.accentBlue else colors.textSecondary,
                    )
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(10.dp),
            ) {
                Text(
                    text = code,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 12.sp,
                    lineHeight = 18.sp,
                    color = colors.textPrimary,
                )
            }
        }
    }
}

@Composable
private fun MarkdownTableCard(
    headers: List<String>,
    rows: List<List<String>>,
    textColor: Color,
    inlineCodeBg: Color,
) {
    val colors = NoteinTheme.colors
    val colCount = maxOf(headers.size, rows.maxOfOrNull { it.size } ?: 0).coerceAtLeast(1)

    Surface(
        shape = RoundedCornerShape(8.dp),
        color = colors.surfaceBar.copy(alpha = 0.55f),
        border = BorderStroke(1.dp, colors.pillBorder),
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
    ) {
        Column {
            // Header row
            Row(modifier = Modifier.background(colors.drawerSelectedItemBg)) {
                for (c in 0 until colCount) {
                    Box(
                        modifier = Modifier
                            .widthIn(min = 84.dp, max = 180.dp)
                            .border(0.5.dp, colors.popoverDivider)
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                    ) {
                        Text(
                            text = buildInlineAnnotated(headers.getOrNull(c).orEmpty(), colors.accentBlue, inlineCodeBg),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = textColor,
                        )
                    }
                }
            }
            // Data rows
            rows.forEach { row ->
                Row {
                    for (c in 0 until colCount) {
                        Box(
                            modifier = Modifier
                                .widthIn(min = 84.dp, max = 180.dp)
                                .border(0.5.dp, colors.popoverDivider)
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                        ) {
                            Text(
                                text = buildInlineAnnotated(row.getOrNull(c).orEmpty(), colors.accentBlue, inlineCodeBg),
                                fontSize = 12.sp,
                                color = textColor,
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun buildInlineAnnotated(
    text: String,
    accentColor: Color,
    codeBg: Color,
): AnnotatedString {
    val tokens = MarkdownParser.parseInline(text)
    return buildAnnotatedString {
        for (tok in tokens) {
            when (tok) {
                is MarkdownInline.Plain -> append(tok.text)
                is MarkdownInline.Bold -> withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(tok.text) }
                is MarkdownInline.Italic -> withStyle(SpanStyle(fontStyle = FontStyle.Italic)) { append(tok.text) }
                is MarkdownInline.BoldItalic -> withStyle(SpanStyle(fontWeight = FontWeight.Bold, fontStyle = FontStyle.Italic)) {
                    append(tok.text)
                }
                is MarkdownInline.Strikethrough -> withStyle(SpanStyle(textDecoration = TextDecoration.LineThrough)) {
                    append(tok.text)
                }
                is MarkdownInline.InlineCode -> withStyle(
                    SpanStyle(
                        fontFamily = FontFamily.Monospace,
                        background = codeBg,
                        fontSize = 12.5.sp,
                    ),
                ) {
                    append(" ${tok.code} ")
                }
                is MarkdownInline.Link -> withStyle(
                    SpanStyle(
                        color = accentColor,
                        textDecoration = TextDecoration.Underline,
                    ),
                ) {
                    append(tok.label)
                }
            }
        }
    }
}
