package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.NightsStay
import androidx.compose.material.icons.filled.Thermostat
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.telemetry.DeviceTelemetry
import com.example.telemetry.ThermalLevel
import com.example.ui.theme.CoralError
import com.example.ui.theme.CyanElectric
import com.example.ui.theme.EmeraldOk
import com.example.ui.theme.GoldAmber
import com.example.ui.theme.ObsidianCardBorder
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.hudGlassPanel
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Compact top-bar telemetry strip displaying temperature, interactive context window fill
 * indicator (`CTX 42%` / `CTX: PC`, tap shows exact `1720/4096t` for 3s), and RAM / CPU.
 */
@Composable
fun TelemetryStatusStrip(
    telemetry: DeviceTelemetry,
    contextUsedTokens: Int = 0,
    contextMaxTokens: Int = 2048,
    isPcBackend: Boolean = false,
    isEcoModeActive: Boolean = false,
    isQuietMode: Boolean = false,
    onClearHistory: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    var showTokenDetails by remember { mutableStateOf(false) }

    LaunchedEffect(showTokenDetails) {
        if (showTokenDetails) {
            delay(3000L)
            showTokenDetails = false
        }
    }

    val safeMaxCtx = contextMaxTokens.coerceAtLeast(1)
    val ctxPercent = ((contextUsedTokens * 100f) / safeMaxCtx).roundToInt().coerceIn(0, 100)
    val ctxColor = when {
        isPcBackend -> TextSecondary
        ctxPercent >= 90 -> CoralError
        ctxPercent >= 70 -> GoldAmber
        else -> CyanElectric.copy(alpha = 0.88f)
    }

    val thermalColor = when (telemetry.thermalLevel) {
        ThermalLevel.CRITICAL -> CoralError
        ThermalLevel.ELEVATED -> GoldAmber
        ThermalLevel.NORMAL -> EmeraldOk
    }

    val ramColor = when {
        telemetry.ramFraction >= 0.85f -> CoralError
        telemetry.ramFraction >= 0.68f -> GoldAmber
        else -> CyanElectric
    }

    val tempText = telemetry.batteryTempC?.let {
        String.format(Locale.US, "%.1f°C", it)
    } ?: "--°C"

    val ctxLabel = when {
        isPcBackend -> "CTX: PC"
        showTokenDetails -> "${contextUsedTokens}/${safeMaxCtx}t"
        else -> "CTX $ctxPercent%"
    }

    val ramText = if (telemetry.ramTotalGb > 0f) {
        String.format(Locale.US, "%.1f/%.1fG", telemetry.ramUsedGb, telemetry.ramTotalGb)
    } else {
        "--G"
    }

    val cpuText = telemetry.cpuLoadPercent?.let { "CPU $it%" }
        ?: "${telemetry.cpuCores}C • ${telemetry.jvmHeapUsedMb}M"

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 2.dp)
            .hudGlassPanel(
                cornerRadius = 10.dp,
                fillAlpha = 0.78f,
                borderTopAlpha = 0.34f,
                borderBottomAlpha = 0.14f,
                topHighlightAlpha = 0.12f
            )
            .padding(horizontal = 10.dp, vertical = 5.dp)
            .testTag("telemetry_status_strip"),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Temperature + Interactive Context Window indicator (replaces redundant battery %)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Thermostat,
                contentDescription = "Температура устройства",
                tint = thermalColor,
                modifier = Modifier.size(13.dp)
            )
            Text(
                text = if (telemetry.thermalTag.isNotEmpty()) {
                    "$tempText ${telemetry.thermalTag}"
                } else {
                    tempText
                },
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 10.sp,
                    fontFeatureSettings = "tnum"
                ),
                color = thermalColor,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1
            )
            Spacer(modifier = Modifier.width(3.dp))
            val ctxInteraction = remember { MutableInteractionSource() }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp),
                modifier = Modifier
                    .clickable(
                        interactionSource = ctxInteraction,
                        indication = null,
                        enabled = !isPcBackend
                    ) { showTokenDetails = !showTokenDetails }
                    .testTag("telemetry_ctx_indicator")
            ) {
                Icon(
                    imageVector = Icons.Default.Layers,
                    contentDescription = if (isPcBackend) {
                        "Контекст обрабатывается на ПК"
                    } else {
                        "Заполнение контекста $ctxPercent% ($contextUsedTokens из $safeMaxCtx токенов)"
                    },
                    tint = ctxColor,
                    modifier = Modifier.size(12.dp)
                )
                Text(
                    text = ctxLabel,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 10.sp,
                        fontFeatureSettings = "tnum"
                    ),
                    color = if (isPcBackend) TextSecondary else ctxColor,
                    fontWeight = if (!isPcBackend && ctxPercent >= 70) FontWeight.SemiBold else FontWeight.Medium,
                    maxLines = 1
                )
            }
            if (showTokenDetails && !isPcBackend && ctxPercent >= 90 && onClearHistory != null) {
                Text(
                    text = "[Очистить]",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                    color = CoralError,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    modifier = Modifier
                        .clip(RoundedCornerShape(5.dp))
                        .background(CoralError.copy(alpha = 0.16f))
                        .border(0.6.dp, CoralError.copy(alpha = 0.65f), RoundedCornerShape(5.dp))
                        .clickable {
                            onClearHistory()
                            showTokenDetails = false
                        }
                        .padding(horizontal = 4.dp, vertical = 1.dp)
                        .testTag("telemetry_ctx_clear_button")
                )
            }
            if (isEcoModeActive) {
                Text(
                    text = "ECO",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                    color = GoldAmber,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(GoldAmber.copy(alpha = 0.16f))
                        .border(0.6.dp, GoldAmber.copy(alpha = 0.60f), RoundedCornerShape(4.dp))
                        .padding(horizontal = 4.dp, vertical = 1.dp)
                        .testTag("telemetry_eco_badge")
                )
            }
            if (isQuietMode) {
                Icon(
                    imageVector = Icons.Default.NightsStay,
                    contentDescription = "Тихий режим (ночь или темнота)",
                    tint = CyanElectric.copy(alpha = 0.72f),
                    modifier = Modifier
                        .size(11.dp)
                        .testTag("telemetry_quiet_badge")
                )
            }
        }

        // RAM bar + CPU / Runtime heap
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Memory,
                contentDescription = "ОЗУ и CPU",
                tint = ramColor,
                modifier = Modifier.size(12.dp)
            )
            Text(
                text = ramText,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                color = ramColor,
                fontWeight = FontWeight.Medium,
                maxLines = 1
            )
            MiniUsageBar(
                fraction = telemetry.ramFraction,
                fillColor = ramColor,
                modifier = Modifier
                    .width(34.dp)
                    .height(4.dp)
            )
            Text(
                text = cpuText,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                color = TextPrimary.copy(alpha = 0.85f),
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun MiniUsageBar(
    fraction: Float,
    fillColor: Color,
    modifier: Modifier = Modifier
) {
    val clamped = fraction.coerceIn(0f, 1f)
    Canvas(modifier = modifier) {
        val radius = CornerRadius(size.height / 2f, size.height / 2f)
        drawRoundRect(
            color = ObsidianCardBorder.copy(alpha = 0.85f),
            size = size,
            cornerRadius = radius
        )
        if (clamped > 0f) {
            drawRoundRect(
                color = fillColor,
                size = Size(width = size.width * clamped, height = size.height),
                cornerRadius = radius
            )
        }
    }
}
