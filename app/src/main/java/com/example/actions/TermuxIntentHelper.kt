package com.example.actions

import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent

enum class CommandSafetyLevel {
    SAFE_WHITELISTED,
    NEEDS_CONFIRMATION,
    BLOCKED_DANGEROUS
}

data class CommandSafetyResult(
    val level: CommandSafetyLevel,
    val reason: String
)

sealed class TermuxDispatchResult {
    data object SentViaRunCommand : TermuxDispatchResult()
    data object CopiedAndOpenedTermux : TermuxDispatchResult()
    data class CopiedOnly(val message: String) : TermuxDispatchResult()
}

/**
 * Zero-Trust command validation and Android Intent handoff to Termux (v10.6).
 * Code blocks stay strictly plain text until the user explicitly chooses
 * "Копировать", "В Termux" (RUN_COMMAND Intent), or "На ПК" (whitelist check).
 */
object TermuxIntentHelper {

    private const val TERMUX_PACKAGE = "com.termux"
    private const val TERMUX_SERVICE_CLASS = "com.termux.app.RunCommandService"
    private const val ACTION_RUN_COMMAND = "com.termux.RUN_COMMAND"
    private const val EXTRA_COMMAND_PATH = "com.termux.RUN_COMMAND_PATH"
    private const val EXTRA_ARGUMENTS = "com.termux.RUN_COMMAND_ARGUMENTS"
    private const val EXTRA_WORKDIR = "com.termux.RUN_COMMAND_WORKDIR"
    private const val EXTRA_BACKGROUND = "com.termux.RUN_COMMAND_BACKGROUND"
    private const val EXTRA_SESSION_ACTION = "com.termux.RUN_COMMAND_SESSION_ACTION"
    private const val TERMUX_BASH_PATH = "/data/data/com.termux/files/usr/bin/bash"
    private const val TERMUX_HOME_PATH = "/data/data/com.termux/files/home"

    private val DANGEROUS_PATTERNS = listOf(
        Regex("\\brm\\s+-[a-zA-Z]*r[a-zA-Z]*f[a-zA-Z]*\\s+/(?:\\s|$|\\*)"),
        Regex("\\bmkfs(?:\\.[a-z0-9]+)?\\b", RegexOption.IGNORE_CASE),
        Regex("\\bdd\\s+if=", RegexOption.IGNORE_CASE),
        Regex(":\\(\\)\\s*\\{\\s*:\\|:\\s*&\\s*\\};:"),
        Regex("\\b(?:shutdown|reboot|poweroff|halt)\\b", RegexOption.IGNORE_CASE),
        Regex("\\bformat\\s+[a-z]:", RegexOption.IGNORE_CASE),
        Regex("\\bdel\\s+/[fsq]", RegexOption.IGNORE_CASE)
    )

    private val WHITELIST_PREFIXES = listOf(
        "ls", "dir", "pwd", "echo", "cat", "head", "tail", "grep", "find",
        "wc", "stat", "du", "df", "free", "uptime", "whoami", "date", "uname",
        "python", "python3", "pytest", "pip list", "pip show",
        "git status", "git diff", "git log", "git branch",
        "nvidia-smi", "node -v", "npm -v", "java -version", "kotlin -version"
    )

    fun evaluateCommandSafety(rawCode: String): CommandSafetyResult {
        val trimmed = rawCode.trim()
        if (trimmed.isEmpty()) {
            return CommandSafetyResult(CommandSafetyLevel.NEEDS_CONFIRMATION, "Пустая команда")
        }
        for (pattern in DANGEROUS_PATTERNS) {
            if (pattern.containsMatchIn(trimmed)) {
                return CommandSafetyResult(
                    level = CommandSafetyLevel.BLOCKED_DANGEROUS,
                    reason = "Обнаружена потенциально опасная системная команда (${pattern.pattern.take(28)}…)"
                )
            }
        }
        val lines = trimmed.lines().map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("#") }
        val allWhitelisted = lines.isNotEmpty() && lines.all { line ->
            val lower = line.lowercase()
            WHITELIST_PREFIXES.any { prefix ->
                lower == prefix || lower.startsWith("$prefix ") || lower.startsWith("$prefix\t")
            }
        }
        return if (allWhitelisted) {
            CommandSafetyResult(CommandSafetyLevel.SAFE_WHITELISTED, "Команда в белом списке (whitelist)")
        } else {
            CommandSafetyResult(
                level = CommandSafetyLevel.NEEDS_CONFIRMATION,
                reason = "Команда/скрипт не входит в базовый белый список — подтвердите отправку вручную."
            )
        }
    }

    /**
     * Dispatches a command string to Termux using RUN_COMMAND Intent.
     * Always copies to clipboard first as a safe backup; if Termux RUN_COMMAND permission
     * isn't granted yet, opens Termux directly with the command ready to paste.
     */
    fun sendToTermux(
        context: Context,
        command: String,
        openInForeground: Boolean = true
    ): TermuxDispatchResult {
        val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        cb?.setPrimaryClip(ClipData.newPlainText("Sovereign Shell → Termux", command))

        val runIntent = Intent(ACTION_RUN_COMMAND).apply {
            component = ComponentName(TERMUX_PACKAGE, TERMUX_SERVICE_CLASS)
            putExtra(EXTRA_COMMAND_PATH, TERMUX_BASH_PATH)
            putExtra(EXTRA_ARGUMENTS, arrayOf("-lc", command))
            putExtra(EXTRA_WORKDIR, TERMUX_HOME_PATH)
            putExtra(EXTRA_BACKGROUND, !openInForeground)
            putExtra(EXTRA_SESSION_ACTION, "0") // switch to new session & bring Termux to front
        }

        val sent = runCatching {
            context.startService(runIntent)
        }.isSuccess
        if (sent) {
            return TermuxDispatchResult.SentViaRunCommand
        }

        val launchIntent = context.packageManager.getLaunchIntentForPackage(TERMUX_PACKAGE)?.apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (launchIntent != null) {
            val opened = runCatching { context.startActivity(launchIntent) }.isSuccess
            if (opened) {
                return TermuxDispatchResult.CopiedAndOpenedTermux
            }
        }

        return TermuxDispatchResult.CopiedOnly(
            "Команда скопирована. Установите Termux (и разрешите allow-external-apps = true для RUN_COMMAND)."
        )
    }
}
