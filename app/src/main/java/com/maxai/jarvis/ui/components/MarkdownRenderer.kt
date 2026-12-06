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
import androidx.compose.material.icons.automirrored.rounded.WrapText
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckBox
import androidx.compose.material.icons.rounded.CheckBoxOutlineBlank
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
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
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import com.maxai.jarvis.ui.theme.MaxColors
import com.maxai.jarvis.ui.theme.MaxRadii
import com.maxai.jarvis.ui.theme.MaxSpacing
import com.maxai.jarvis.ui.theme.MaxTheme
import com.maxai.jarvis.ui.theme.MaxTypographyExtras
import kotlinx.coroutines.delay

enum class CalloutKind(val label: String) {
    NOTE("Note"),
    TIP("Tip"),
    IMPORTANT("Important"),
    WARNING("Warning"),
    CAUTION("Caution")
}

/**
 * Structured block AST output produced by [parseStreamingMarkdown].
 */
sealed interface MarkdownBlock {
    data class Heading(val level: Int, val text: String) : MarkdownBlock
    data class Paragraph(val text: String) : MarkdownBlock
    data class BulletItem(
        val marker: String,
        val text: String,
        val indentLevel: Int = 0
    ) : MarkdownBlock
    data class TaskItem(
        val checked: Boolean,
        val text: String,
        val indentLevel: Int = 0
    ) : MarkdownBlock
    data class BlockQuote(val text: String) : MarkdownBlock
    data class Callout(
        val kind: CalloutKind,
        val title: String,
        val text: String
    ) : MarkdownBlock
    data class Table(
        val headers: List<String>,
        val rows: List<List<String>>
    ) : MarkdownBlock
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
private val TASK_REGEX = Regex("^(\\s*)[-*+]\\s+\\[([ xX])]\\s+(.*)$")
private val BULLET_REGEX = Regex("^(\\s*)([-*+]|\\d+[.)])\\s+(.*)$")
private val DIVIDER_REGEX = Regex("^\\s{0,3}([-*_])(?:\\s*\\1){2,}\\s*$")
private val CALLOUT_TAG_REGEX = Regex("^\\[!(NOTE|TIP|IMPORTANT|WARNING|CAUTION)]\\s*(.*)$", RegexOption.IGNORE_CASE)
private val TABLE_DIVIDER_CELL_REGEX = Regex("^:?-{1,}:?$")

private val CODE_KEYWORDS = setOf(
    "abstract", "actual", "as", "async", "await", "break", "by", "case", "catch", "class",
    "companion", "const", "constructor", "continue", "coroutineScope", "data", "default", "defer",
    "def", "del", "do", "elif", "else", "enum", "expect", "export", "extends", "false", "final",
    "finally", "for", "from", "fun", "function", "global", "if", "implements", "import", "in",
    "infix", "init", "inline", "interface", "internal", "is", "lambda", "lateinit", "let", "new",
    "null", "None", "object", "open", "operator", "override", "package", "pass", "private",
    "protected", "public", "raise", "reified", "return", "sealed", "super", "suspend", "switch",
    "this", "throw", "true", "True", "False", "try", "typealias", "typeof", "val", "var",
    "vararg", "void", "when", "while", "with", "yield"
)

private val SQL_KEYWORDS = setOf(
    "SELECT", "FROM", "WHERE", "INSERT", "INTO", "VALUES", "UPDATE", "SET", "DELETE", "CREATE",
    "TABLE", "IF", "NOT", "EXISTS", "PRIMARY", "KEY", "INDEX", "ON", "JOIN", "LEFT", "INNER",
    "GROUP", "ORDER", "BY", "ASC", "DESC", "LIMIT", "COALESCE", "NULL", "INTEGER", "TEXT",
    "DISTINCT", "OR", "AND", "AS"
)

/**
 * Streaming-tolerant GFM Markdown block parser supporting headings, nested lists, task checklists,
 * GFM pipe tables, `[!NOTE]`/`[!TIP]`/`[!WARNING]` callouts, blockquotes, horizontal dividers,
 * and open or closed fenced code blocks.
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
        if (quoteLines.isEmpty()) return
        val firstLine = quoteLines.first().trim()
        val calloutMatch = CALLOUT_TAG_REGEX.matchEntire(firstLine)
        if (calloutMatch != null) {
            val kind = runCatching {
                CalloutKind.valueOf(calloutMatch.groupValues[1].uppercase())
            }.getOrDefault(CalloutKind.NOTE)
            val customTitle = calloutMatch.groupValues[2].trim()
            val body = quoteLines.drop(1).joinToString("\n").trim()
            blocks.add(
                MarkdownBlock.Callout(
                    kind = kind,
                    title = customTitle.ifEmpty { kind.label },
                    text = body
                )
            )
        } else {
            blocks.add(MarkdownBlock.BlockQuote(quoteLines.joinToString("\n")))
        }
        quoteLines.clear()
    }

    var idx = 0
    while (idx < lines.size) {
        val line = lines[idx]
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
            idx++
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
            idx++
            continue
        }

        if (line.isBlank()) {
            flushParagraph()
            flushQuote()
            idx++
            continue
        }

        if (DIVIDER_REGEX.matches(line)) {
            flushParagraph()
            flushQuote()
            blocks.add(MarkdownBlock.Divider)
            idx++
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
            idx++
            continue
        }

        // GFM table detection: header line + delimiter line with `| --- |` / `| - |` cells
        if (idx + 1 < lines.size && isPotentialTableRow(line) && isTableSeparatorRow(lines[idx + 1])) {
            flushParagraph()
            flushQuote()
            val headers = splitTableCells(line)
            val rows = mutableListOf<List<String>>()
            var tableCursor = idx + 2
            while (tableCursor < lines.size && isPotentialTableRow(lines[tableCursor]) && lines[tableCursor].isNotBlank()) {
                val parsedRow = splitTableCells(lines[tableCursor])
                val padded = List(headers.size) { col -> parsedRow.getOrElse(col) { "" } }
                rows.add(padded)
                tableCursor++
            }
            blocks.add(MarkdownBlock.Table(headers = headers, rows = rows))
            idx = tableCursor
            continue
        }

        val trimmedQuote = line.trimStart()
        if (trimmedQuote.startsWith(">")) {
            flushParagraph()
            quoteLines.add(trimmedQuote.removePrefix(">").trimStart())
            idx++
            continue
        } else {
            flushQuote()
        }

        val taskMatch = TASK_REGEX.matchEntire(line)
        if (taskMatch != null) {
            flushParagraph()
            val indent = computeIndentLevel(taskMatch.groupValues[1])
            val checked = taskMatch.groupValues[2].equals("x", ignoreCase = true)
            blocks.add(
                MarkdownBlock.TaskItem(
                    checked = checked,
                    text = taskMatch.groupValues[3],
                    indentLevel = indent
                )
            )
            idx++
            continue
        }

        val bulletMatch = BULLET_REGEX.matchEntire(line)
        if (bulletMatch != null) {
            flushParagraph()
            val indent = computeIndentLevel(bulletMatch.groupValues[1])
            blocks.add(
                MarkdownBlock.BulletItem(
                    marker = bulletMatch.groupValues[2],
                    text = bulletMatch.groupValues[3],
                    indentLevel = indent
                )
            )
            idx++
            continue
        }

        paragraphLines.add(line)
        idx++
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

private fun computeIndentLevel(rawIndent: String): Int {
    val spaces = rawIndent.sumOf { if (it == '\t') 4 else 1 }
    return (spaces / 2).coerceIn(0, 4)
}

private fun isPotentialTableRow(line: String): Boolean {
    val trimmed = line.trim()
    return trimmed.contains('|') && trimmed.replace("|", "").isNotBlank()
}

private fun isTableSeparatorRow(line: String): Boolean {
    val trimmed = line.trim()
    if (!trimmed.contains('|')) return false
    val cells = splitTableCells(trimmed)
    return cells.isNotEmpty() && cells.all { cell -> TABLE_DIVIDER_CELL_REGEX.matches(cell.trim()) }
}

private fun splitTableCells(line: String): List<String> {
    var trimmed = line.trim()
    if (trimmed.startsWith("|")) trimmed = trimmed.drop(1)
    if (trimmed.endsWith("|")) trimmed = trimmed.dropLast(1)
    val cells = mutableListOf<String>()
    val current = StringBuilder()
    var i = 0
    while (i < trimmed.length) {
        val ch = trimmed[i]
        if (ch == '\\' && i + 1 < trimmed.length && trimmed[i + 1] == '|') {
            current.append('|')
            i += 2
        } else if (ch == '|') {
            cells.add(current.toString().trim())
            current.clear()
            i += 1
        } else {
            current.append(ch)
            i += 1
        }
    }
    cells.add(current.toString().trim())
    return cells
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
 * Renders parsed Markdown blocks with per-block text selection on prose leaves, column-aligned GFM
 * tables, task checklists, callouts, and syntax-highlighted [EnhancedCodeBlock] cards.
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
        blocks.forEachIndexed { idx, block ->
            key(idx) {
                when (block) {
                is MarkdownBlock.Heading -> {
                    val headingStyle = when (block.level) {
                        1 -> MaterialTheme.typography.titleLarge
                        2 -> MaterialTheme.typography.titleMedium
                        else -> MaterialTheme.typography.titleSmall
                    }
                    SelectionContainer {
                        Text(
                            text = buildInlineAnnotatedString(block.text, colors),
                            style = headingStyle,
                            color = colors.textPrimary,
                            modifier = Modifier
                                .padding(top = MaxSpacing.xs)
                                .semantics { heading() }
                        )
                    }
                }
                is MarkdownBlock.Paragraph -> {
                    SelectionContainer {
                        Text(
                            text = buildInlineAnnotatedString(block.text, colors),
                            style = MaterialTheme.typography.bodyLarge,
                            color = colors.textPrimary
                        )
                    }
                }
                is MarkdownBlock.BulletItem -> {
                    val bulletPrefix = when {
                        block.marker !in listOf("-", "*", "+") -> block.marker
                        block.indentLevel == 0 -> "•"
                        block.indentLevel == 1 -> "◦"
                        else -> "▪"
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = (block.indentLevel * 16).dp),
                        horizontalArrangement = Arrangement.spacedBy(MaxSpacing.sm)
                    ) {
                        Text(
                            text = bulletPrefix,
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.Medium,
                            color = colors.accentText
                        )
                        SelectionContainer(modifier = Modifier.weight(1f)) {
                            Text(
                                text = buildInlineAnnotatedString(block.text, colors),
                                style = MaterialTheme.typography.bodyLarge,
                                color = colors.textPrimary
                            )
                        }
                    }
                }
                is MarkdownBlock.TaskItem -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = (block.indentLevel * 16).dp),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(MaxSpacing.sm)
                    ) {
                        Icon(
                            imageVector = if (block.checked) {
                                Icons.Rounded.CheckBox
                            } else {
                                Icons.Rounded.CheckBoxOutlineBlank
                            },
                            contentDescription = if (block.checked) "Completed" else "Pending",
                            tint = if (block.checked) colors.success else colors.textMuted,
                            modifier = Modifier
                                .padding(top = 2.dp)
                                .size(18.dp)
                        )
                        SelectionContainer(modifier = Modifier.weight(1f)) {
                            Text(
                                text = buildInlineAnnotatedString(block.text, colors),
                                style = MaterialTheme.typography.bodyLarge,
                                color = if (block.checked) colors.textSecondary else colors.textPrimary
                            )
                        }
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
                        SelectionContainer(modifier = Modifier.weight(1f)) {
                            Text(
                                text = buildInlineAnnotatedString(block.text, colors),
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.textSecondary
                            )
                        }
                    }
                }
                is MarkdownBlock.Callout -> {
                    val (bg, fg, icon) = when (block.kind) {
                        CalloutKind.WARNING, CalloutKind.CAUTION -> Triple(
                            colors.warningContainer,
                            colors.onWarningContainer,
                            Icons.Rounded.Warning
                        )
                        CalloutKind.TIP -> Triple(
                            colors.successContainer,
                            colors.onSuccessContainer,
                            Icons.Rounded.Lightbulb
                        )
                        CalloutKind.NOTE, CalloutKind.IMPORTANT -> Triple(
                            colors.accentSubtle,
                            colors.onAccentSubtle,
                            Icons.Rounded.Info
                        )
                    }
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(MaxRadii.control),
                        color = bg,
                        border = BorderStroke(1.dp, fg.copy(alpha = 0.25f))
                    ) {
                        SelectionContainer {
                            Column(
                                modifier = Modifier.padding(MaxSpacing.md),
                                verticalArrangement = Arrangement.spacedBy(MaxSpacing.xs)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(MaxSpacing.xs)
                                ) {
                                    Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(16.dp))
                                    Text(
                                        text = buildInlineAnnotatedString(block.title, colors),
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        color = fg
                                    )
                                }
                                if (block.text.isNotBlank()) {
                                    Text(
                                        text = buildInlineAnnotatedString(block.text, colors),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = fg
                                    )
                                }
                            }
                        }
                    }
                }
                is MarkdownBlock.Table -> {
                    MarkdownTable(table = block, colors = colors)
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
}

@Composable
private fun MarkdownTable(
    table: MarkdownBlock.Table,
    colors: MaxColors
) {
    val colCount = table.headers.size.coerceAtLeast(1)
    val allRows = remember(table) { listOf(table.headers) + table.rows }
    val density = LocalDensity.current
    val minCellPx = with(density) { 104.dp.roundToPx() }
    val maxCellPx = with(density) { 240.dp.roundToPx() }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(MaxRadii.control),
        color = colors.surface,
        border = BorderStroke(1.dp, colors.borderHairline)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
        ) {
            Layout(
                content = {
                    // Emit background plates (one per row) first, followed by row*col cells
                    allRows.indices.forEach { rowIdx ->
                        val bg = when {
                            rowIdx == 0 -> colors.surfaceRaised
                            rowIdx % 2 == 0 -> colors.surfaceRaised.copy(alpha = 0.45f)
                            else -> Color.Transparent
                        }
                        Box(modifier = Modifier.background(bg)) {
                            if (rowIdx < allRows.lastIndex) {
                                HorizontalDivider(
                                    modifier = Modifier.align(Alignment.BottomStart),
                                    color = if (rowIdx == 0) colors.borderHairline else colors.borderHairline.copy(alpha = 0.55f)
                                )
                            }
                        }
                    }
                    allRows.forEachIndexed { rowIdx, cells ->
                        for (colIdx in 0 until colCount) {
                            val cellText = cells.getOrElse(colIdx) { "" }
                            Box(
                                modifier = Modifier.padding(horizontal = MaxSpacing.md, vertical = MaxSpacing.sm),
                                contentAlignment = Alignment.CenterStart
                            ) {
                                SelectionContainer {
                                    Text(
                                        text = buildInlineAnnotatedString(cellText, colors),
                                        style = if (rowIdx == 0) MaterialTheme.typography.labelLarge else MaterialTheme.typography.bodySmall,
                                        fontWeight = if (rowIdx == 0) FontWeight.SemiBold else FontWeight.Normal,
                                        color = if (rowIdx == 0) colors.textPrimary else colors.textSecondary
                                    )
                                }
                            }
                        }
                    }
                }
            ) { measurables, constraints ->
                val rowCount = allRows.size
                val bgMeasurables = measurables.subList(0, rowCount)
                val cellMeasurables = measurables.subList(rowCount, measurables.size)

                // Step 1: compute unified width per column using intrinsic widths clamped [104.dp, 240.dp]
                val colWidths = IntArray(colCount) { minCellPx }
                for (r in 0 until rowCount) {
                    for (c in 0 until colCount) {
                        val m = cellMeasurables[r * colCount + c]
                        val intrinsic = m.maxIntrinsicWidth(Int.MAX_VALUE).coerceIn(minCellPx, maxCellPx)
                        if (intrinsic > colWidths[c]) {
                            colWidths[c] = intrinsic
                        }
                    }
                }

                // Step 2: measure every cell once with its column's exact width
                val measuredCells = ArrayList<androidx.compose.ui.layout.Placeable>(rowCount * colCount)
                val rowHeights = IntArray(rowCount)
                for (r in 0 until rowCount) {
                    var maxH = 0
                    for (c in 0 until colCount) {
                        val placeable = cellMeasurables[r * colCount + c].measure(
                            Constraints(minWidth = colWidths[c], maxWidth = colWidths[c])
                        )
                        measuredCells.add(placeable)
                        if (placeable.height > maxH) {
                            maxH = placeable.height
                        }
                    }
                    rowHeights[r] = maxH
                }

                val tableContentWidth = colWidths.sum()
                val totalWidth = tableContentWidth.coerceAtLeast(constraints.minWidth)
                val totalHeight = rowHeights.sum()

                // Step 3: measure full-width row background/divider bands cleanly
                val measuredBgs = bgMeasurables.mapIndexed { r, bg ->
                    bg.measure(Constraints.fixed(totalWidth, rowHeights[r]))
                }

                layout(totalWidth, totalHeight) {
                    var y = 0
                    for (r in 0 until rowCount) {
                        measuredBgs[r].placeRelative(0, y)
                        var x = 0
                        for (c in 0 until colCount) {
                            measuredCells[r * colCount + c].placeRelative(x, y)
                            x += colWidths[c]
                        }
                        y += rowHeights[r]
                    }
                }
            }
        }
    }
}

/**
 * High-legibility syntax-highlighted fenced code card with wrap/scroll toggle,
 * restrained language header (`>= 12.sp`, weight `<= 600`), hairline border, and
 * `>= 48.dp` Copy button with visual and haptic feedback.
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
    var wrapLines by remember { mutableStateOf(false) }

    LaunchedEffect(copied) {
        if (copied) {
            delay(1800)
            copied = false
        }
    }

    val shape = RoundedCornerShape(MaxRadii.card)
    val displayLang = language.trim().ifEmpty { "code" }
    val highlighted = remember(code, displayLang, colors, isStreaming) {
        if (isStreaming) {
            AnnotatedString(code)
        } else {
            highlightCodeSyntax(code = code, language = displayLang, colors = colors)
        }
    }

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

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = { wrapLines = !wrapLines },
                        modifier = Modifier.size(MaxSpacing.touchTargetMin)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.WrapText,
                            contentDescription = if (wrapLines) "Switch to horizontal scroll" else "Wrap long code lines",
                            modifier = Modifier.size(16.dp),
                            tint = if (wrapLines) colors.accentText else colors.textSecondary
                        )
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
            }

            HorizontalDivider(color = colors.borderHairline)

            SelectionContainer {
                Box(
                    modifier = if (wrapLines) {
                        Modifier
                            .fillMaxWidth()
                            .padding(MaxSpacing.md)
                    } else {
                        Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(MaxSpacing.md)
                    }
                ) {
                    if (code.isEmpty()) {
                        Text(
                            text = if (isStreaming) " " else "",
                            style = MaxTypographyExtras.CodeBlock,
                            color = colors.textPrimary
                        )
                    } else {
                        Text(
                            text = highlighted,
                            style = MaxTypographyExtras.CodeBlock,
                            color = colors.textPrimary
                        )
                    }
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
 * Single-pass syntax highlighter tokenizing comments, strings, numbers, keywords (including case-insensitive SQL),
 * and PascalCase types using `MaxColors.code*` semantic tokens.
 */
internal fun highlightCodeSyntax(
    code: String,
    language: String,
    colors: MaxColors
): AnnotatedString = buildAnnotatedString {
    val len = code.length
    val langLower = language.lowercase()
    val hashCommentLang = langLower in setOf("python", "py", "bash", "sh", "zsh", "yaml", "yml", "toml", "ruby")
    val sqlLang = langLower in setOf("sql", "sqlite", "postgres", "mysql")
    var i = 0
    while (i < len) {
        val ch = code[i]
        when {
            // Line comments // or # or --
            (ch == '/' && i + 1 < len && code[i + 1] == '/') ||
                (hashCommentLang && ch == '#') ||
                (sqlLang && ch == '-' && i + 1 < len && code[i + 1] == '-') -> {
                val end = code.indexOf('\n', i).let { if (it == -1) len else it }
                withStyle(SpanStyle(color = colors.codeComment, fontStyle = FontStyle.Italic)) {
                    append(code.substring(i, end))
                }
                i = end
            }
            // Block comments /* ... */
            ch == '/' && i + 1 < len && code[i + 1] == '*' -> {
                val end = code.indexOf("*/", i + 2).let { if (it == -1) len else it + 2 }
                withStyle(SpanStyle(color = colors.codeComment, fontStyle = FontStyle.Italic)) {
                    append(code.substring(i, end))
                }
                i = end
            }
            // Strings "...", '...', `...`
            ch == '"' || ch == '\'' || ch == '`' -> {
                var end = i + 1
                while (end < len) {
                    if (code[end] == '\\' && end + 1 < len) {
                        end += 2
                        continue
                    }
                    if (code[end] == ch) {
                        end++
                        break
                    }
                    end++
                }
                withStyle(SpanStyle(color = colors.codeString)) {
                    append(code.substring(i, end))
                }
                i = end
            }
            // Numbers
            ch.isDigit() -> {
                var end = i
                while (end < len && (code[end].isLetterOrDigit() || code[end] == '.' || code[end] == '_')) {
                    end++
                }
                withStyle(SpanStyle(color = colors.codeNumber)) {
                    append(code.substring(i, end))
                }
                i = end
            }
            // Identifiers / keywords / PascalCase types
            ch.isLetter() || ch == '_' || ch == '@' -> {
                var end = i + 1
                while (end < len && (code[end].isLetterOrDigit() || code[end] == '_')) {
                    end++
                }
                val token = code.substring(i, end)
                val styleColor = when {
                    token.startsWith("@") -> colors.codeKeyword
                    sqlLang && token.uppercase() in SQL_KEYWORDS -> colors.codeKeyword
                    token in CODE_KEYWORDS -> colors.codeKeyword
                    token.firstOrNull()?.isUpperCase() == true -> colors.codeType
                    else -> Color.Unspecified
                }
                if (styleColor != Color.Unspecified) {
                    withStyle(SpanStyle(color = styleColor)) {
                        append(token)
                    }
                } else {
                    append(token)
                }
                i = end
            }
            else -> {
                append(ch)
                i++
            }
        }
    }
}

/**
 * Recursive streaming-tolerant inline Markdown builder supporting backslash escapes,
 * inline code preservation inside spans, nested bold/italic (`**bold *italic***`), boundary-checked `_italic_`
 * & `__bold__` (safe on `my_var_name` and `__init__`), strikethrough (`~~`), and URLs with parentheses.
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
    appendInlineMarkdown(this, text, colors)
}

private fun findClosingDelimiter(
    text: String,
    fromIndex: Int,
    delimiter: String,
    requireTrailingBoundary: Boolean = false
): Int {
    val len = text.length
    val dLen = delimiter.length
    var i = fromIndex
    while (i + dLen <= len) {
        if (text[i] == '\\' && i + 1 < len) {
            i += 2
            continue
        }
        // Do not match emphasis delimiters inside an inline `code` span.
        if (delimiter != "`" && text[i] == '`') {
            val codeEnd = findInlineCodeEnd(text, i + 1)
            if (codeEnd != -1) {
                i = codeEnd + 1
                continue
            }
        }
        if (text.startsWith(delimiter, i)) {
            if (delimiter == "**") {
                var run = 0
                while (i + run < len && text[i + run] == '*') run++
                if (run == 2) {
                    return i
                }
                if (run >= 3) {
                    // Check if inner segment has an unclosed single `*` so `**bold *italic***` matches cleanly
                    if (hasOddSingleAsterisks(text, fromIndex, i)) {
                        return i + (run - 2)
                    }
                    i += run
                    continue
                }
            }
            if (requireTrailingBoundary) {
                val prevBeforeClose = text.getOrNull(i - 1)
                val afterIdx = i + dLen
                val nextAfterClose = text.getOrNull(afterIdx)
                if (prevBeforeClose == '_' ||
                    (nextAfterClose != null && (nextAfterClose.isLetterOrDigit() || nextAfterClose == '_'))
                ) {
                    i++
                    continue
                }
            }
            return i
        }
        i++
    }
    return -1
}

private fun findInlineCodeEnd(text: String, fromIndex: Int): Int {
    var i = fromIndex
    while (i < text.length) {
        if (text[i] == '\\' && i + 1 < text.length) {
            i += 2
            continue
        }
        if (text[i] == '`') return i
        i++
    }
    return -1
}

private fun hasOddSingleAsterisks(text: String, start: Int, endExclusive: Int): Boolean {
    var singles = 0
    var i = start
    while (i < endExclusive) {
        if (text[i] == '\\' && i + 1 < endExclusive) {
            i += 2
            continue
        }
        if (text[i] == '`') {
            val codeEnd = findInlineCodeEnd(text, i + 1)
            if (codeEnd != -1 && codeEnd < endExclusive) {
                i = codeEnd + 1
                continue
            }
        }
        if (text[i] == '*') {
            var run = 0
            while (i + run < endExclusive && text[i + run] == '*') run++
            if (run == 1) singles++
            i += run
            continue
        }
        i++
    }
    return singles % 2 == 1
}

private fun findClosingLinkBracket(text: String, fromIndex: Int): Int {
    var i = fromIndex
    while (i < text.length) {
        if (text[i] == '\\' && i + 1 < text.length) {
            i += 2
            continue
        }
        if (text[i] == '`') {
            val codeEnd = findInlineCodeEnd(text, i + 1)
            if (codeEnd != -1) {
                i = codeEnd + 1
                continue
            }
        }
        if (text[i] == ']') return i
        i++
    }
    return -1
}

private fun findBalancedClosingParen(text: String, fromIndex: Int): Int {
    var depth = 1
    var i = fromIndex
    while (i < text.length) {
        if (text[i] == '\\' && i + 1 < text.length) {
            i += 2
            continue
        }
        when (text[i]) {
            '(' -> depth++
            ')' -> {
                depth--
                if (depth == 0) return i
            }
        }
        i++
    }
    return -1
}

private fun appendInlineMarkdown(
    builder: AnnotatedString.Builder,
    text: String,
    colors: MaxColors,
    depth: Int = 0
) {
    if (depth > 4) {
        builder.append(text)
        return
    }
    var i = 0
    val len = text.length
    while (i < len) {
        when {
            text[i] == '\\' && i + 1 < len && text[i + 1] in charArrayOf('*', '_', '`', '[', ']', '~', '\\', '(', ')') -> {
                builder.append(text[i + 1])
                i += 2
            }
            text.startsWith("***", i) -> {
                val end = findClosingDelimiter(text, i + 3, "***")
                if (end > i + 3) {
                    builder.withStyle(
                        SpanStyle(
                            fontWeight = FontWeight.SemiBold,
                            fontStyle = FontStyle.Italic,
                            color = colors.textPrimary
                        )
                    ) {
                        appendInlineMarkdown(builder, text.substring(i + 3, end), colors, depth + 1)
                    }
                    i = end + 3
                } else {
                    // Fall back to `**` opening when closed with asymmetric `**...*...***`
                    val boldEnd = findClosingDelimiter(text, i + 2, "**")
                    if (boldEnd > i + 2) {
                        builder.withStyle(SpanStyle(fontWeight = FontWeight.SemiBold, color = colors.textPrimary)) {
                            appendInlineMarkdown(builder, text.substring(i + 2, boldEnd), colors, depth + 1)
                        }
                        i = boldEnd + 2
                    } else {
                        builder.append("***")
                        i += 3
                    }
                }
            }
            text.startsWith("**", i) -> {
                val end = findClosingDelimiter(text, i + 2, "**")
                if (end > i + 2) {
                    builder.withStyle(SpanStyle(fontWeight = FontWeight.SemiBold, color = colors.textPrimary)) {
                        appendInlineMarkdown(builder, text.substring(i + 2, end), colors, depth + 1)
                    }
                    i = end + 2
                } else {
                    builder.append("**")
                    i += 2
                }
            }
            text.startsWith("__", i) &&
                (i == 0 || (!text[i - 1].isLetterOrDigit() && text[i - 1] != '_')) &&
                text.getOrNull(i + 2) != '_' -> {
                val end = findClosingDelimiter(text, i + 2, "__", requireTrailingBoundary = true)
                if (end > i + 2) {
                    builder.withStyle(SpanStyle(fontWeight = FontWeight.SemiBold, color = colors.textPrimary)) {
                        appendInlineMarkdown(builder, text.substring(i + 2, end), colors, depth + 1)
                    }
                    i = end + 2
                } else {
                    builder.append("__")
                    i += 2
                }
            }
            text.startsWith("~~", i) -> {
                val end = findClosingDelimiter(text, i + 2, "~~")
                if (end > i + 2) {
                    builder.withStyle(SpanStyle(textDecoration = TextDecoration.LineThrough, color = colors.textSecondary)) {
                        appendInlineMarkdown(builder, text.substring(i + 2, end), colors, depth + 1)
                    }
                    i = end + 2
                } else {
                    builder.append("~~")
                    i += 2
                }
            }
            text[i] == '`' -> {
                val end = findInlineCodeEnd(text, i + 1)
                if (end > i + 1) {
                    builder.withStyle(
                        SpanStyle(
                            fontFamily = FontFamily.Monospace,
                            background = colors.codeBackground,
                            color = colors.accentText
                        )
                    ) {
                        builder.append(text.substring(i + 1, end))
                    }
                    i = end + 1
                } else {
                    builder.append('`')
                    i += 1
                }
            }
            text[i] == '*' -> {
                val end = findClosingDelimiter(text, i + 1, "*")
                if (end > i + 1) {
                    builder.withStyle(SpanStyle(fontStyle = FontStyle.Italic)) {
                        appendInlineMarkdown(builder, text.substring(i + 1, end), colors, depth + 1)
                    }
                    i = end + 1
                } else {
                    builder.append('*')
                    i += 1
                }
            }
            text[i] == '_' &&
                (i == 0 || (!text[i - 1].isLetterOrDigit() && text[i - 1] != '_')) &&
                text.getOrNull(i + 1) != '_' -> {
                val end = findClosingDelimiter(text, i + 1, "_", requireTrailingBoundary = true)
                if (end > i + 1) {
                    builder.withStyle(SpanStyle(fontStyle = FontStyle.Italic)) {
                        appendInlineMarkdown(builder, text.substring(i + 1, end), colors, depth + 1)
                    }
                    i = end + 1
                } else {
                    builder.append('_')
                    i += 1
                }
            }
            text[i] == '[' -> {
                val closeBracket = findClosingLinkBracket(text, i + 1)
                val openParen = if (closeBracket != -1 && closeBracket + 1 < len && text[closeBracket + 1] == '(') closeBracket + 1 else -1
                val closeParen = if (openParen != -1) findBalancedClosingParen(text, openParen + 1) else -1
                if (closeBracket > i + 1 && openParen != -1 && closeParen > openParen + 1) {
                    val label = text.substring(i + 1, closeBracket)
                    val url = text.substring(openParen + 1, closeParen).trim()
                    if (url.startsWith("https://", ignoreCase = true) || url.startsWith("http://", ignoreCase = true)) {
                        builder.withLink(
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
                            appendInlineMarkdown(builder, label, colors, depth + 1)
                        }
                    } else {
                        appendInlineMarkdown(builder, label, colors, depth + 1)
                    }
                    i = closeParen + 1
                } else {
                    builder.append('[')
                    i += 1
                }
            }
            else -> {
                builder.append(text[i])
                i += 1
            }
        }
    }
}
