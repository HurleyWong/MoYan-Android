package com.moyan.calligraphy.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.moyan.calligraphy.ui.theme.Open
import com.moyan.calligraphy.ui.theme.OpenMedium
import com.moyan.calligraphy.ui.theme.OpenNormal
import com.moyan.calligraphy.ui.theme.OpenSemiBold
import com.moyan.calligraphy.ui.theme.OpenTokens
import com.moyan.calligraphy.ui.theme.RadiusMd
import com.moyan.calligraphy.ui.theme.TnumStyle

sealed class MarkdownBlock {
    data class Heading(val level: Int, val text: String) : MarkdownBlock()
    data class BulletItem(val indentLevel: Int, val text: String) : MarkdownBlock()
    data class OrderedItem(val number: String, val indentLevel: Int, val text: String) : MarkdownBlock()
    data class Quote(val text: String) : MarkdownBlock()
    data object Divider : MarkdownBlock()
    data class Paragraph(val text: String) : MarkdownBlock()
}

/**
 * Pure Kotlin Markdown parser tailored for GitHub Release notes (headings, nested bullet &
 * numbered lists, blockquotes, horizontal rules, inline **bold**, *italic*, `code`, [links]).
 */
object SimpleMarkdownParser {
    private val headingRegex = Regex("^(#{1,4})\\s+(.+)$")
    private val bulletRegex = Regex("^(\\s*)[-*+]\\s+(.+)$")
    private val orderedRegex = Regex("^(\\s*)(\\d+)\\.\\s+(.+)$")
    private val quoteRegex = Regex("^>\\s?(.*)$")
    private val dividerRegex = Regex("^\\s*(?:[-*_]\\s*){3,}$")

    fun parseBlocks(markdown: String): List<MarkdownBlock> {
        val result = ArrayList<MarkdownBlock>()
        val paragraphBuf = StringBuilder()

        fun flushParagraph() {
            if (paragraphBuf.isNotEmpty()) {
                result.add(MarkdownBlock.Paragraph(paragraphBuf.toString().trim()))
                paragraphBuf.clear()
            }
        }

        val lines = markdown.replace("\r\n", "\n").lines()
        for (rawLine in lines) {
            val trimmed = rawLine.trim()
            if (trimmed.isEmpty()) {
                flushParagraph()
                continue
            }
            if (dividerRegex.matches(trimmed)) {
                flushParagraph()
                result.add(MarkdownBlock.Divider)
                continue
            }
            headingRegex.matchEntire(trimmed)?.let { m ->
                flushParagraph()
                result.add(MarkdownBlock.Heading(m.groupValues[1].length, m.groupValues[2].trim()))
                continue
            }
            bulletRegex.matchEntire(rawLine)?.let { m ->
                flushParagraph()
                val indent = (m.groupValues[1].length / 2).coerceIn(0, 2)
                result.add(MarkdownBlock.BulletItem(indent, m.groupValues[2].trim()))
                continue
            }
            orderedRegex.matchEntire(rawLine)?.let { m ->
                flushParagraph()
                val indent = (m.groupValues[1].length / 2).coerceIn(0, 2)
                result.add(MarkdownBlock.OrderedItem(m.groupValues[2], indent, m.groupValues[3].trim()))
                continue
            }
            quoteRegex.matchEntire(trimmed)?.let { m ->
                flushParagraph()
                result.add(MarkdownBlock.Quote(m.groupValues[1].trim()))
                continue
            }
            if (paragraphBuf.isNotEmpty()) paragraphBuf.append(' ')
            paragraphBuf.append(trimmed)
        }
        flushParagraph()
        return result
    }

    /**
     * Strips inline markdown tokens into clean readable text (also handy for unit testing).
     */
    fun stripInlineSyntax(text: String): String {
        return buildAnnotatedInline(
            text = text,
            inkColor = Color.Black,
            brandColor = Color.Blue,
            codeBgColor = Color.LightGray
        ).text
    }

    fun buildAnnotatedInline(
        text: String,
        inkColor: Color,
        brandColor: Color,
        codeBgColor: Color
    ): AnnotatedString = buildAnnotatedString {
        var i = 0
        val n = text.length
        while (i < n) {
            // 1. Inline code: `code`
            if (text[i] == '`') {
                val end = text.indexOf('`', i + 1)
                if (end > i + 1) {
                    val content = text.substring(i + 1, end)
                    val startIdx = length
                    append(content)
                    addStyle(
                        SpanStyle(
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                            color = inkColor,
                            background = codeBgColor
                        ),
                        startIdx,
                        length
                    )
                    i = end + 1
                    continue
                }
            }
            // 2. Bold: **text** or __text__
            if (i + 1 < n && ((text[i] == '*' && text[i + 1] == '*') || (text[i] == '_' && text[i + 1] == '_'))) {
                val delim = text.substring(i, i + 2)
                val end = text.indexOf(delim, i + 2)
                if (end > i + 2) {
                    val inner = text.substring(i + 2, end)
                    val startIdx = length
                    append(buildAnnotatedInline(inner, inkColor, brandColor, codeBgColor))
                    addStyle(SpanStyle(fontWeight = OpenSemiBold, color = inkColor), startIdx, length)
                    i = end + 2
                    continue
                }
            }
            // 3. Markdown link: [label](url)
            if (text[i] == '[') {
                val closeBracket = text.indexOf(']', i + 1)
                if (closeBracket > i + 1 && closeBracket + 1 < n && text[closeBracket + 1] == '(') {
                    val closeParen = text.indexOf(')', closeBracket + 2)
                    if (closeParen > closeBracket + 2) {
                        val label = text.substring(i + 1, closeBracket)
                        val startIdx = length
                        append(label)
                        addStyle(
                            SpanStyle(
                                color = brandColor,
                                fontWeight = OpenMedium,
                                textDecoration = TextDecoration.Underline
                            ),
                            startIdx,
                            length
                        )
                        i = closeParen + 1
                        continue
                    }
                }
            }
            // 4. Italic: *text*
            if (text[i] == '*' && (i + 1 < n && text[i + 1] != ' ')) {
                val end = text.indexOf('*', i + 1)
                if (end > i + 1 && text[end - 1] != ' ') {
                    val inner = text.substring(i + 1, end)
                    val startIdx = length
                    append(inner)
                    addStyle(SpanStyle(fontStyle = FontStyle.Italic), startIdx, length)
                    i = end + 1
                    continue
                }
            }
            append(text[i])
            i++
        }
    }
}

/**
 * OpenUI-styled Markdown renderer for GitHub Release notes inside [AppUpdateDialog].
 */
@Composable
fun OpenMarkdownView(
    markdown: String,
    modifier: Modifier = Modifier
) {
    val t: OpenTokens = Open
    val blocks = remember(markdown) { SimpleMarkdownParser.parseBlocks(markdown) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RadiusMd)
            .background(t.surface)
            .border(0.8.dp, t.border, RadiusMd)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        blocks.forEachIndexed { idx, block ->
            when (block) {
                is MarkdownBlock.Heading -> {
                    if (idx > 0) Spacer(Modifier.height(3.dp))
                    val size = when (block.level) {
                        1 -> 14.5.sp
                        2 -> 13.5.sp
                        else -> 12.5.sp
                    }
                    Text(
                        text = SimpleMarkdownParser.buildAnnotatedInline(block.text, t.ink, t.brand, t.surfaceStrong),
                        color = t.ink,
                        fontSize = size,
                        lineHeight = (size.value + 5f).sp,
                        fontWeight = OpenSemiBold,
                        letterSpacing = (-0.2).sp
                    )
                }

                is MarkdownBlock.BulletItem -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = (block.indentLevel * 12).dp),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .padding(top = 6.5.dp)
                                .size(if (block.indentLevel == 0) 4.5.dp else 4.dp)
                                .clip(CircleShape)
                                .background(if (block.indentLevel == 0) t.ink.copy(alpha = 0.72f) else Color.Transparent)
                                .border(
                                    width = if (block.indentLevel == 0) 0.dp else 1.dp,
                                    color = if (block.indentLevel == 0) Color.Transparent else t.muted,
                                    shape = CircleShape
                                )
                        )
                        Text(
                            text = SimpleMarkdownParser.buildAnnotatedInline(block.text, t.ink, t.brand, t.surfaceStrong),
                            color = t.muted,
                            fontSize = 11.5.sp,
                            lineHeight = 17.5.sp,
                            fontWeight = OpenNormal,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                is MarkdownBlock.OrderedItem -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = (block.indentLevel * 12).dp),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Text(
                            text = "${block.number}.",
                            color = t.ink,
                            fontSize = 11.5.sp,
                            lineHeight = 17.5.sp,
                            fontWeight = OpenSemiBold,
                            style = TnumStyle
                        )
                        Text(
                            text = SimpleMarkdownParser.buildAnnotatedInline(block.text, t.ink, t.brand, t.surfaceStrong),
                            color = t.muted,
                            fontSize = 11.5.sp,
                            lineHeight = 17.5.sp,
                            fontWeight = OpenNormal,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                is MarkdownBlock.Quote -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 2.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .width(2.5.dp)
                                .height(18.dp)
                                .background(t.borderStrong)
                        )
                        Text(
                            text = SimpleMarkdownParser.buildAnnotatedInline(block.text, t.ink, t.brand, t.surfaceStrong),
                            color = t.muted,
                            fontSize = 11.5.sp,
                            lineHeight = 17.sp,
                            fontWeight = OpenNormal,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                MarkdownBlock.Divider -> {
                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = 3.dp),
                        thickness = 0.8.dp,
                        color = t.border
                    )
                }

                is MarkdownBlock.Paragraph -> {
                    Text(
                        text = SimpleMarkdownParser.buildAnnotatedInline(block.text, t.ink, t.brand, t.surfaceStrong),
                        color = t.muted,
                        fontSize = 11.5.sp,
                        lineHeight = 17.5.sp,
                        fontWeight = OpenNormal
                    )
                }
            }
        }
    }
}
