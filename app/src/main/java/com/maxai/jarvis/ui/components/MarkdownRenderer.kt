package com.maxai.jarvis.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.maxai.jarvis.ui.theme.MaxColors
import com.maxai.jarvis.ui.theme.MaxRadii
import com.maxai.jarvis.ui.theme.MaxSpacing
import com.maxai.jarvis.ui.theme.MaxTheme
import com.maxai.jarvis.ui.theme.MaxTypographyExtras
import kotlinx.coroutines.delay

/**
 * Structured block AST output produced by [parseStreamingMarkdown].
 */
sealed interface MarkdownBlock {
    data class Heading(val level: Int, val text: String) : MarkdownBlock
    data class Paragraph(val text: String) : MarkdownBlock
    data class BulletItem(val marker: String, val text: String) : MarkdownBlock
    data class BlockQuote(val text: String) : MarkdownBlock
    data class CodeBlock(
        val language: String,
        val code: String,
        val isClosed: Boolean
    ) : MarkdownBlock
    data object Divider : MarkdownBlock
}

private data class OpenFence(
    val fenceChar: Char,
    val fenceLength: Int,
    val language: String
)

private val HEADING_REGEX = Regex("^\\s{0,3}(#{1,6})\\s+(.*)$")
private val BULLET_REGEX = Regex("^\\s{0,3}([-*+]|\\d+[.)])\\s+(.*)$")
private val DIVIDER_REGEX = Regex("^\\s{0,3}([-*_])(?:\\s*\\1){2,}\\s*$")

/**
 * Streaming-tolerant Markdown block parser.
 * Any unclosed trailing code fence (```` ``` ```` or `~~~`) is emitted cleanly as an open
 * [MarkdownBlock.CodeBlock] with `isClosed = false` so live tokens render incrementally.
 */
fun parseStreamingMarkdown(markdown: String): List<MarkdownBlock> {
    if (markdown.isEmpty()) return emptyList()

    val normalized = markdown.replace("\r\n", "\n").replace('\r', '\n')
    val lines = normalized.split('\n')
    val blocks = mutableListOf<MarkdownBlock>()
    val paragraphLines = mutableListOf<String>()
    val quoteLines = mutableListOf<String>()
    val codeLines = mutableListOf<String>()
    var activeFence: OpenFence? = null

    fun flushParagraph() {
        if (paragraphLines.isNotEmpty()) {
            blocks.add(MarkdownBlock.Paragraph(paragraphLines.joinToString("\n")))
            paragraphLines.clear()
        }
    }

    fun flushQuote() {
        if (quoteLines.isNotEmpty()) {
            blocks.add(MarkdownBlock.BlockQuote(quoteLines.joinToString("\n")))
            quoteLines.clear()
        }
    }

    for (line in lines) {
        val currentFence = activeFence
        if (currentFence != null) {
            val closingMatch = parseFenceDelimiter(line)
            if (closingMatch != null &&
                closingMatch.first == currentFence.fenceChar &&
                closingMatch.second >= currentFence.fenceLength &&
                closingMatch.third.isEmpty()
            ) {
                blocks.add(
                    MarkdownBlock.CodeBlock(
                        language = currentFence.language,
                        code = codeLines.joinToString("\n"),
                        isClosed = true
                    )
                )
                codeLines.clear()
                activeFence = null
            } else {
                codeLines.add(line)
            }
            continue
        }

        val openingMatch = parseFenceDelimiter(line)
        if (openingMatch != null) {
            flushParagraph()
            flushQuote()
            activeFence = OpenFence(
                fenceChar = openingMatch.first,
                fenceLength = openingMatch.second,
                language = openingMatch.third
            )
            continue
        }

        if (line.isBlank()) {
            flushParagraph()
            flushQuote()
            continue
        }

        if (DIVIDER_REGEX.matches(line)) {
            flushParagraph()
            flushQuote()
            blocks.add(MarkdownBlock.Divider)
            continue
        }

        val headingMatch = HEADING_REGEX.matchEntire(line)
        if (headingMatch != null) {
            flushParagraph()
            flushQuote()
            blocks.add(
                MarkdownBlock.Heading(
                    level = headingMatch.groupValues[1].length.coerceIn(1, 6),
                    text = headingMatch.groupValues[2].trim()
                )
            )
            continue
        }

        val trimmedQuote = line.trimStart()
        if (trimmedQuote.startsWith(">")) {
            flushParagraph()
            quoteLines.add(trimmedQuote.removePrefix(">").trimStart())
            continue
        } else {
            flushQuote()
        }

        val bulletMatch = BULLET_REGEX.matchEntire(line)
        if (bulletMatch != null) {
            flushParagraph()
            blocks.add(
                MarkdownBlock.BulletItem(
                    marker = bulletMatch.groupValues[1],
                    text = bulletMatch.groupValues[2]
                )
            )
            continue
        }

        paragraphLines.add(line)
    }

    flushParagraph()
    flushQuote()

    activeFence?.let { openFence ->
        blocks.add(
            MarkdownBlock.CodeBlock(
                language = openFence.language,
                code = codeLines.joinToString("\n"),
                isClosed = false
            )
        )
    }

    return blocks
}

private fun parseFenceDelimiter(line: String): Triple<Char, Int, String>? {
    val trimmed = line.trimStart()
    if (line.length - trimmed.length > 3 || trimmed.length < 3) return null
    val marker = trimmed[0]
    if (marker != '`' && marker != '~') return null
    var count = 0
    while (count < trimmed.length && trimmed[count] == marker) {
        count++
    }
    if (count < 3) return null
    val info = trimmed.substring(count).trim()
    // CommonMark forbids backticks in info strings for backtick fences.
    if (marker == '`' && info.contains('`')) return null
    return Triple(marker, count, info)
}

/**
 * Renders parsed Markdown blocks cleanly within constrained typography weights (max 600)
 * and streaming-tolerant [EnhancedCodeBlock] panels.
 */
@Composable
fun MarkdownRenderer(
    markdown: String,
    modifier: Modifier = Modifier,
    isStreaming: Boolean = false
) {
    val colors = MaxTheme.colors
    val blocks = remember(markdown) { parseStreamingMarkdown(markdown) }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(MaxSpacing.sm)
    ) {
        blocks.forEach { block ->
            when (block) {
                is MarkdownBlock.Heading -> {
                    val headingStyle = when (block.level) {
                        1 -> MaterialTheme.typography.titleLarge
                        2 -> MaterialTheme.typography.titleMedium
                        else -> MaterialTheme.typography.titleSmall
                    }
                    Text(
                        text = buildInlineAnnotatedString(block.text, colors),
                        style = headingStyle,
                        color = colors.textPrimary,
                        modifier = Modifier
                            .padding(top = MaxSpacing.xs)
                            .semantics { heading() }
                    )
                }
                is MarkdownBlock.Paragraph -> {
                    Text(
                        text = buildInlineAnnotatedString(block.text, colors),
                        style = MaterialTheme.typography.bodyLarge,
                        color = colors.textPrimary
                    )
                }
                is MarkdownBlock.BulletItem -> {
                    val bulletPrefix = if (block.marker in listOf("-", "*", "+")) "•" else block.marker
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(MaxSpacing.sm)
                    ) {
                        Text(
                            text = bulletPrefix,
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.Medium,
                            color = colors.accentText
                        )
                        Text(
                            text = buildInlineAnnotatedString(block.text, colors),
                            style = MaterialTheme.typography.bodyLarge,
                            color = colors.textPrimary,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                is MarkdownBlock.BlockQuote -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(IntrinsicSize.Min)
                            .background(colors.surface, RoundedCornerShape(MaxRadii.control))
                            .padding(end = MaxSpacing.md, top = MaxSpacing.sm, bottom = MaxSpacing.sm),
                        horizontalArrangement = Arrangement.spacedBy(MaxSpacing.md)
                    ) {
                        Box(
                            modifier = Modifier
                                .width(3.dp)
                                .fillMaxHeight()
                                .background(colors.accentText, RoundedCornerShape(2.dp))
                        )
                        Text(
                            text = buildInlineAnnotatedString(block.text, colors),
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textSecondary,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                is MarkdownBlock.CodeBlock -> {
                    EnhancedCodeBlock(
                        language = block.language,
                        code = block.code,
                        isStreaming = isStreaming && !block.isClosed
                    )
                }
                MarkdownBlock.Divider -> {
                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = MaxSpacing.xs),
                        color = colors.borderHairline
                    )
                }
            }
        }
    }
}

/**
 * High-legibility fenced code card with horizontal scroll, restrained language header (`>= 12.sp`,
 * weight `<= 600`), hairline border, and `>= 48.dp` Copy button with visual and haptic feedback.
 */
@Composable
fun EnhancedCodeBlock(
    language: String,
    code: String,
    modifier: Modifier = Modifier,
    isStreaming: Boolean = false
) {
    val colors = MaxTheme.colors
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    var copied by remember { mutableStateOf(false) }

    LaunchedEffect(copied) {
        if (copied) {
            delay(1800)
            copied = false
        }
    }

    val shape = RoundedCornerShape(MaxRadii.card)
    val displayLang = language.trim().ifEmpty { "code" }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = shape,
        color = colors.codeBackground,
        border = BorderStroke(1.dp, colors.borderHairline)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(colors.surfaceRaised)
                    .padding(start = MaxSpacing.md, end = MaxSpacing.xs),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f, fill = false),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(MaxSpacing.sm)
                ) {
                    Text(
                        text = displayLang,
                        style = MaxTypographyExtras.CodeLanguageLabel,
                        color = colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (isStreaming) {
                        Text(
                            text = "Streaming",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.accentText,
                            maxLines = 1
                        )
                    }
                }

                TextButton(
                    onClick = {
                        copyPlainText(context, label = "MAX AI Code", text = code)
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        copied = true
                    },
                    modifier = Modifier.defaultMinSize(
                        minWidth = MaxSpacing.touchTargetMin,
                        minHeight = MaxSpacing.touchTargetMin
                    )
                ) {
                    Icon(
                        imageVector = if (copied) Icons.Rounded.Check else Icons.Rounded.ContentCopy,
                        contentDescription = if (copied) "Code copied" else "Copy code",
                        modifier = Modifier.size(16.dp),
                        tint = if (copied) colors.success else colors.textSecondary
                    )
                    Spacer(Modifier.width(MaxSpacing.xs))
                    Text(
                        text = if (copied) "Copied" else "Copy",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (copied) colors.success else colors.textSecondary
                    )
                }
            }

            HorizontalDivider(color = colors.borderHairline)

            SelectionContainer {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(MaxSpacing.md)
                ) {
                    Text(
                        text = code.ifEmpty { if (isStreaming) " " else "" },
                        style = MaxTypographyExtras.CodeBlock,
                        color = colors.textPrimary
                    )
                }
            }
        }
    }
}

internal fun copyPlainText(context: Context, label: String, text: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    clipboard.setPrimaryClip(ClipData.newPlainText(label, text))
}

/**
 * Single-pass streaming-tolerant inline Markdown builder supporting inline code, bold (`**`/`__`),
 * italic (`*`), strikethrough (`~~`), and safe `http`/`https` links without regex backtracking.
 */
@Composable
fun buildInlineAnnotatedString(
    text: String,
    colors: MaxColors = MaxTheme.colors
): AnnotatedString = remember(text, colors) {
    buildInlineMarkdownString(text, colors)
}

internal fun buildInlineMarkdownString(
    text: String,
    colors: MaxColors
): AnnotatedString = buildAnnotatedString {
    var i = 0
    val len = text.length
    while (i < len) {
        when {
            text.startsWith("***", i) -> {
                val end = text.indexOf("***", i + 3)
                if (end > i + 3) {
                    withStyle(
                        SpanStyle(
                            fontWeight = FontWeight.SemiBold,
                            fontStyle = FontStyle.Italic,
                            color = colors.textPrimary
                        )
                    ) {
                        append(text.substring(i + 3, end))
                    }
                    i = end + 3
                } else {
                    append("***")
                    i += 3
                }
            }
            text.startsWith("**", i) -> {
                val end = text.indexOf("**", i + 2)
                if (end > i + 2) {
                    withStyle(SpanStyle(fontWeight = FontWeight.SemiBold, color = colors.textPrimary)) {
                        append(text.substring(i + 2, end))
                    }
                    i = end + 2
                } else {
                    append("**")
                    i += 2
                }
            }
            text.startsWith("__", i) -> {
                val end = text.indexOf("__", i + 2)
                if (end > i + 2) {
                    withStyle(SpanStyle(fontWeight = FontWeight.SemiBold, color = colors.textPrimary)) {
                        append(text.substring(i + 2, end))
                    }
                    i = end + 2
                } else {
                    append("__")
                    i += 2
                }
            }
            text.startsWith("~~", i) -> {
                val end = text.indexOf("~~", i + 2)
                if (end > i + 2) {
                    withStyle(SpanStyle(textDecoration = TextDecoration.LineThrough, color = colors.textSecondary)) {
                        append(text.substring(i + 2, end))
                    }
                    i = end + 2
                } else {
                    append("~~")
                    i += 2
                }
            }
            text[i] == '`' -> {
                val end = text.indexOf('`', i + 1)
                if (end > i + 1) {
                    withStyle(
                        SpanStyle(
                            fontFamily = FontFamily.Monospace,
                            background = colors.codeBackground,
                            color = colors.accentText
                        )
                    ) {
                        append(text.substring(i + 1, end))
                    }
                    i = end + 1
                } else {
                    append('`')
                    i += 1
                }
            }
            text[i] == '*' -> {
                val end = text.indexOf('*', i + 1)
                if (end > i + 1) {
                    withStyle(SpanStyle(fontStyle = FontStyle.Italic)) {
                        append(text.substring(i + 1, end))
                    }
                    i = end + 1
                } else {
                    append('*')
                    i += 1
                }
            }
            text[i] == '[' -> {
                val closeBracket = text.indexOf(']', i + 1)
                val openParen = if (closeBracket != -1 && closeBracket + 1 < len && text[closeBracket + 1] == '(') closeBracket + 1 else -1
                val closeParen = if (openParen != -1) text.indexOf(')', openParen + 1) else -1
                if (closeBracket > i + 1 && openParen != -1 && closeParen > openParen + 1) {
                    val label = text.substring(i + 1, closeBracket)
                    val url = text.substring(openParen + 1, closeParen).trim()
                    if (url.startsWith("https://", ignoreCase = true) || url.startsWith("http://", ignoreCase = true)) {
                        withLink(
                            LinkAnnotation.Url(
                                url = url,
                                styles = TextLinkStyles(
                                    style = SpanStyle(
                                        color = colors.accentText,
                                        textDecoration = TextDecoration.Underline,
                                        fontWeight = FontWeight.Medium
                                    )
                                )
                            )
                        ) {
                            append(label)
                        }
                    } else {
                        append(label)
                    }
                    i = closeParen + 1
                } else {
                    append('[')
                    i += 1
                }
            }
            else -> {
                append(text[i])
                i += 1
            }
        }
    }
}
