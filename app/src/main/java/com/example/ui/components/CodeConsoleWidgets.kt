package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Terminal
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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.CyanElectric
import com.example.ui.theme.EmeraldOk
import com.example.ui.theme.GoldAmber
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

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
 * Zero-Trust syntax-highlighted Code block card (v10.6):
 * No embedded terminal or extra-keys clutter — code stays strictly plain text until the user
 * explicitly picks one of three compact buttons below the block:
 *  - "Копировать"
 *  - "В Termux" (Android RUN_COMMAND Intent with clipboard fallback)
 *  - "На ПК" (PC Agent dispatch with whitelist safety check)
 */
@Composable
fun CodeBlockCard(
    fileName: String,
    code: String,
    onCopy: () -> Unit,
    onRunInTermux: () -> Unit,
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
        // Minimal filename bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF0D1A2B))
                .padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = fileName,
                style = TextStyle(
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = TextSecondary
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "${lines.size} стр.",
                style = MaterialTheme.typography.labelSmall,
                color = TextMuted,
                fontSize = 10.sp
            )
        }

        // Read-only syntax-highlighted code body with line numbers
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

        // Compact 3-button Zero-Trust action bar below the code block
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF0A1422))
                .padding(horizontal = 6.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CodeActionPill(
                label = "Копировать",
                icon = Icons.Default.ContentCopy,
                accentColor = CyanElectric,
                onClick = onCopy,
                modifier = Modifier
                    .weight(1f)
                    .testTag("code_copy_button")
            )
            CodeActionPill(
                label = "В Termux",
                icon = Icons.Default.Terminal,
                accentColor = GoldAmber,
                onClick = onRunInTermux,
                modifier = Modifier
                    .weight(1f)
                    .testTag("code_send_termux_button")
            )
            CodeActionPill(
                label = "На ПК",
                icon = Icons.Default.PlayArrow,
                accentColor = EmeraldOk,
                onClick = onRunOnPc,
                modifier = Modifier
                    .weight(1f)
                    .testTag("code_send_pc_button")
            )
        }
    }
}

@Composable
private fun CodeActionPill(
    label: String,
    icon: ImageVector,
    accentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(7.dp),
        color = accentColor.copy(alpha = 0.12f),
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.42f)),
        modifier = modifier.minimumInteractiveComponentSize()
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = accentColor,
                modifier = Modifier.size(13.dp)
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = if (accentColor == EmeraldOk || accentColor == GoldAmber) accentColor else TextPrimary,
                fontWeight = FontWeight.SemiBold,
                fontSize = 10.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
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
