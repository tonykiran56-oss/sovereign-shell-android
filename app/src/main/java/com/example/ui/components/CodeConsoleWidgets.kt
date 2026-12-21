package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.CyanElectric
import com.example.ui.theme.EmeraldOk
import com.example.ui.theme.GoldAmber
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.hudPressScale

sealed class MessageSegment {
    data class PlainText(val text: String) : MessageSegment()
    data class CodeBlock(val language: String, val fileName: String, val code: String) : MessageSegment()
}

private val FENCED_CODE_REGEX = Regex("```([a-zA-Z0-9_+.-]*)[^\\n]*\\n([\\s\\S]*?)```")

fun parseMessageSegments(content: String): List<MessageSegment> {
    if (!content.contains("```")) return listOf(MessageSegment.PlainText(content))
    val segments = mutableListOf<MessageSegment>()
    var cursor = 0
    for (match in FENCED_CODE_REGEX.findAll(content)) {
        if (match.range.first > cursor) {
            val before = content.substring(cursor, match.range.first).trim()
            if (before.isNotEmpty()) segments.add(MessageSegment.PlainText(before))
        }
        val lang = match.groupValues[1].trim().lowercase()
        val code = match.groupValues[2].trimEnd('\n')
        val fileName = defaultFileNameForLang(lang)
        if (code.isNotEmpty()) {
            segments.add(MessageSegment.CodeBlock(language = lang, fileName = fileName, code = code))
        }
        cursor = match.range.last + 1
    }
    if (cursor < content.length) {
        val after = content.substring(cursor).trim()
        if (after.isNotEmpty()) segments.add(MessageSegment.PlainText(after))
    }
    return segments.ifEmpty { listOf(MessageSegment.PlainText(content)) }
}

private fun defaultFileNameForLang(lang: String): String = when (lang) {
    "py", "python" -> "main.py"
    "kt", "kotlin" -> "Main.kt"
    "java" -> "Main.java"
    "js", "javascript" -> "index.js"
    "ts", "typescript" -> "index.ts"
    "sh", "bash", "shell" -> "run.sh"
    "json" -> "data.json"
    "sql" -> "query.sql"
    "xml" -> "layout.xml"
    "md", "markdown" -> "README.md"
    "cpp", "c++", "cc" -> "main.cpp"
    "c" -> "main.c"
    "" -> "code.txt"
    else -> "snippet.$lang"
}

/**
 * Finds the most recent fenced code block in chat history (used by the compact dock Copy button in Code mode).
 */
fun findLatestCodeBlock(contents: List<String>): String? {
    for (idx in contents.indices.reversed()) {
        val code = parseMessageSegments(contents[idx])
            .filterIsInstance<MessageSegment.CodeBlock>()
            .lastOrNull()
            ?.code
        if (!code.isNullOrBlank()) return code
    }
    return null
}

/**
 * Compact Code block card with filename + Copy / Run-on-PC toolbar aligned on a single header row
 * (no extra empty line next to filename).
 */
@Composable
fun CodeBlockCard(
    fileName: String,
    code: String,
    onCopy: () -> Unit,
    onRunOnPc: () -> Unit,
    modifier: Modifier = Modifier
) {
    val lines = remember(code) { code.lines() }
    val highlighted = remember(code) { highlightCodeSimple(code) }
    val scrollState = rememberScrollState()

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(Color(0xFF070E18))
            .border(1.dp, CyanElectric.copy(alpha = 0.28f), RoundedCornerShape(10.dp))
    ) {
        // Single-line compact header: filename on left, Copy & Run on PC on right top corner
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF0D1A2B))
                .padding(start = 10.dp, end = 6.dp, top = 2.dp, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = fileName,
                style = TextStyle(
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = TextSecondary
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 6.dp)
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Surface(
                    onClick = onCopy,
                    shape = RoundedCornerShape(6.dp),
                    color = Color(0xFF162436),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("code_copy_button")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.ContentCopy,
                            contentDescription = "Копировать код",
                            tint = TextPrimary,
                            modifier = Modifier.size(12.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "Копия",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextPrimary,
                            fontSize = 10.5.sp
                        )
                    }
                }
                Surface(
                    onClick = onRunOnPc,
                    shape = RoundedCornerShape(6.dp),
                    color = EmeraldOk.copy(alpha = 0.18f),
                    border = BorderStroke(1.dp, EmeraldOk.copy(alpha = 0.62f)),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("code_send_pc_button")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.PlayArrow,
                            contentDescription = "Отправить код на ПК",
                            tint = EmeraldOk,
                            modifier = Modifier.size(13.dp)
                        )
                        Spacer(modifier = Modifier.width(2.dp))
                        Text(
                            text = "На ПК",
                            style = MaterialTheme.typography.labelSmall,
                            color = EmeraldOk,
                            fontWeight = FontWeight.Bold,
                            fontSize = 10.5.sp
                        )
                    }
                }
            }
        }

        // Code body with line numbers
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(scrollState)
                .padding(horizontal = 8.dp, vertical = 8.dp)
        ) {
            Column(
                horizontalAlignment = Alignment.End,
                modifier = Modifier.padding(end = 8.dp)
            ) {
                for (i in lines.indices) {
                    Text(
                        text = "${i + 1}",
                        style = TextStyle(
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 11.sp,
                            lineHeight = 16.sp,
                            color = TextMuted.copy(alpha = 0.72f)
                        )
                    )
                }
            }
            SelectionContainer {
                Text(
                    text = highlighted,
                    style = TextStyle(
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 11.5.sp,
                        lineHeight = 16.sp,
                        color = TextPrimary
                    )
                )
            }
        }
    }
}

private val CODE_TOKEN_REGEX = Regex(
    "(#[^\\n]*|//[^\\n]*|\"(?:\\\\.|[^\"\\\\])*\"|'(?:\\\\.|[^'\\\\])*'|\\b(?:def|class|return|import|from|as|if|elif|else|for|while|in|try|except|finally|with|async|await|fun|val|var|object|when|true|false|null|None|True|False|print|const|let|function)\\b|\\b\\d+(?:\\.\\d+)?\\b)"
)

private fun highlightCodeSimple(code: String): AnnotatedString = buildAnnotatedString {
    var cursor = 0
    for (match in CODE_TOKEN_REGEX.findAll(code)) {
        if (match.range.first > cursor) {
            append(code.substring(cursor, match.range.first))
        }
        val token = match.value
        val color = when {
            token.startsWith("#") || token.startsWith("//") -> TextMuted
            token.startsWith("\"") || token.startsWith("'") -> EmeraldOk.copy(alpha = 0.92f)
            token[0].isDigit() -> GoldAmber
            else -> CyanElectric
        }
        withStyle(SpanStyle(color = color)) {
            append(token)
        }
        cursor = match.range.last + 1
    }
    if (cursor < code.length) {
        append(code.substring(cursor))
    }
}

data class CodeQuickPrompt(
    val label: String,
    val prompt: String,
    val icon: ImageVector,
    val tint: Color
)

private val CODE_QUICK_PROMPTS = listOf(
    CodeQuickPrompt("Объясни", "Объясни этот код кратко и по шагам.", Icons.Default.Lightbulb, GoldAmber),
    CodeQuickPrompt("Найди баг", "Найди возможные баги и крайние случаи в этом коде.", Icons.Default.BugReport, EmeraldOk),
    CodeQuickPrompt("Оптимизируй", "Оптимизируй этот код по скорости и читаемости.", Icons.Default.Speed, CyanElectric),
    CodeQuickPrompt("Тесты", "Напиши компактные unit-тесты для этого кода.", Icons.Default.Science, EmeraldOk)
)

@Composable
fun CodeQuickActionsRow(
    onPromptSelected: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    LazyRow(
        modifier = modifier
            .fillMaxWidth()
            .testTag("code_quick_actions_row"),
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        items(CODE_QUICK_PROMPTS, key = { it.label }) { item ->
            val interaction = remember { MutableInteractionSource() }
            Surface(
                onClick = { onPromptSelected(item.prompt) },
                interactionSource = interaction,
                shape = RoundedCornerShape(8.dp),
                color = Color(0xFF0E1A2A).copy(alpha = 0.85f),
                border = BorderStroke(1.dp, CyanElectric.copy(alpha = 0.24f)),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .hudPressScale(interaction)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                ) {
                    Icon(
                        imageVector = item.icon,
                        contentDescription = null,
                        tint = item.tint,
                        modifier = Modifier.size(13.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = item.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = TextPrimary,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

private enum class ExtraKeyKind {
    ESC, BRACES, PARENS, SLASH, EQUALS, UP, END,
    TAB, CTRL, PIPE, TILDE, LEFT, DOWN, RIGHT
}

private data class ExtraKeySpec(
    val label: String,
    val kind: ExtraKeyKind,
    val emphasized: Boolean = false
)

private val TERMUX_ROW_1 = listOf(
    ExtraKeySpec("ESC", ExtraKeyKind.ESC),
    ExtraKeySpec("{}", ExtraKeyKind.BRACES),
    ExtraKeySpec("()", ExtraKeyKind.PARENS),
    ExtraKeySpec("/", ExtraKeyKind.SLASH),
    ExtraKeySpec("=", ExtraKeyKind.EQUALS),
    ExtraKeySpec("↑", ExtraKeyKind.UP, emphasized = true),
    ExtraKeySpec("END", ExtraKeyKind.END)
)

private val TERMUX_ROW_2 = listOf(
    ExtraKeySpec("TAB", ExtraKeyKind.TAB, emphasized = true),
    ExtraKeySpec("CTRL", ExtraKeyKind.CTRL),
    ExtraKeySpec("|", ExtraKeyKind.PIPE),
    ExtraKeySpec("~", ExtraKeyKind.TILDE),
    ExtraKeySpec("←", ExtraKeyKind.LEFT, emphasized = true),
    ExtraKeySpec("↓", ExtraKeyKind.DOWN, emphasized = true),
    ExtraKeySpec("→", ExtraKeyKind.RIGHT, emphasized = true)
)

/**
 * Compact 2-row Termux extra-keys keyboard for Code mode.
 * TAB and arrow keys (↑ ← ↓ →) are visually emphasized with subtle contrast so users don't miss them.
 */
@Composable
fun TermuxExtraKeysBar(
    inputValue: TextFieldValue,
    ctrlArmed: Boolean,
    onToggleCtrl: () -> Unit,
    onEscape: () -> Unit,
    onValueChange: (TextFieldValue) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 2.dp)
            .testTag("termux_extra_keys_bar"),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        listOf(TERMUX_ROW_1, TERMUX_ROW_2).forEach { row ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                row.forEach { key ->
                    val isCtrlActive = key.kind == ExtraKeyKind.CTRL && ctrlArmed
                    val bgColor = when {
                        isCtrlActive -> GoldAmber.copy(alpha = 0.28f)
                        key.emphasized -> CyanElectric.copy(alpha = 0.16f)
                        else -> Color(0xFF0E1826).copy(alpha = 0.88f)
                    }
                    val borderColor = when {
                        isCtrlActive -> GoldAmber.copy(alpha = 0.85f)
                        key.emphasized -> CyanElectric.copy(alpha = 0.45f)
                        else -> Color.White.copy(alpha = 0.14f)
                    }
                    val textColor = when {
                        isCtrlActive -> GoldAmber
                        key.emphasized -> Color(0xFFEAFBFF)
                        else -> TextSecondary
                    }
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(6.dp))
                            .background(bgColor)
                            .border(1.dp, borderColor, RoundedCornerShape(6.dp))
                            .clickable {
                                if (key.kind == ExtraKeyKind.CTRL) {
                                    onToggleCtrl()
                                } else if (key.kind == ExtraKeyKind.ESC) {
                                    onEscape()
                                } else {
                                    onValueChange(applyTermuxKey(inputValue, key.kind, ctrlArmed))
                                    if (ctrlArmed) onToggleCtrl()
                                }
                            }
                            .padding(vertical = 7.dp)
                            .testTag("termux_key_${key.kind.name.lowercase()}")
                    ) {
                        Text(
                            text = key.label,
                            style = TextStyle(
                                fontFamily = JetBrainsMonoFamily,
                                fontSize = 11.sp,
                                fontWeight = if (key.emphasized || isCtrlActive) FontWeight.Bold else FontWeight.Medium,
                                color = textColor
                            ),
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

private fun applyTermuxKey(
    value: TextFieldValue,
    kind: ExtraKeyKind,
    ctrlArmed: Boolean
): TextFieldValue {
    val text = value.text
    val selStart = value.selection.start.coerceIn(0, text.length)
    val selEnd = value.selection.end.coerceIn(0, text.length)
    val start = minOf(selStart, selEnd)
    val end = maxOf(selStart, selEnd)

    fun insertPair(pair: String, cursorOffset: Int = 1): TextFieldValue {
        val next = text.substring(0, start) + pair + text.substring(end)
        return TextFieldValue(text = next, selection = TextRange(start + cursorOffset))
    }

    if (ctrlArmed) {
        return when (kind) {
            ExtraKeyKind.LEFT -> TextFieldValue(text, TextRange(0))
            ExtraKeyKind.RIGHT, ExtraKeyKind.END -> TextFieldValue(text, TextRange(text.length))
            else -> value
        }
    }

    return when (kind) {
        ExtraKeyKind.ESC, ExtraKeyKind.CTRL -> value
        ExtraKeyKind.BRACES -> insertPair("{}", 1)
        ExtraKeyKind.PARENS -> insertPair("()", 1)
        ExtraKeyKind.SLASH -> insertPair("/", 1)
        ExtraKeyKind.EQUALS -> insertPair("=", 1)
        ExtraKeyKind.PIPE -> insertPair("|", 1)
        ExtraKeyKind.TILDE -> insertPair("~", 1)
        ExtraKeyKind.TAB -> insertPair("    ", 4)
        ExtraKeyKind.LEFT -> TextFieldValue(text, TextRange((start - 1).coerceAtLeast(0)))
        ExtraKeyKind.RIGHT -> TextFieldValue(text, TextRange((end + 1).coerceAtMost(text.length)))
        ExtraKeyKind.END -> {
            val lineEnd = text.indexOf('\n', start).let { if (it == -1) text.length else it }
            TextFieldValue(text, TextRange(lineEnd))
        }
        ExtraKeyKind.UP -> {
            val curLineStart = text.lastIndexOf('\n', (start - 1).coerceAtLeast(0)).let { if (it == -1) 0 else it + 1 }
            if (curLineStart == 0) {
                TextFieldValue(text, TextRange(0))
            } else {
                val col = start - curLineStart
                val prevLineEnd = curLineStart - 1
                val prevLineStart = text.lastIndexOf('\n', (prevLineEnd - 1).coerceAtLeast(0))
                    .let { if (it == -1 || it >= prevLineEnd) 0 else it + 1 }
                val target = (prevLineStart + col).coerceAtMost(prevLineEnd)
                TextFieldValue(text, TextRange(target))
            }
        }
        ExtraKeyKind.DOWN -> {
            val curLineStart = text.lastIndexOf('\n', (start - 1).coerceAtLeast(0)).let { if (it == -1) 0 else it + 1 }
            val nextNl = text.indexOf('\n', start)
            if (nextNl == -1) {
                TextFieldValue(text, TextRange(text.length))
            } else {
                val col = start - curLineStart
                val nextLineStart = nextNl + 1
                val nextLineEnd = text.indexOf('\n', nextLineStart).let { if (it == -1) text.length else it }
                val target = (nextLineStart + col).coerceAtMost(nextLineEnd)
                TextFieldValue(text, TextRange(target))
            }
        }
    }
}
