package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.BatteryStd
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Thermostat
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextSecondary
import java.util.Locale

/**
 * Compact top-bar telemetry strip displaying battery/temperature (BatteryManager / ThermalStatus)
 * and RAM / CPU (ActivityManager.MemoryInfo + Runtime).
 */
@Composable
fun TelemetryStatusStrip(
    telemetry: DeviceTelemetry,
    modifier: Modifier = Modifier
) {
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
            .background(
                color = ObsidianSurface.copy(alpha = 0.78f),
                shape = RoundedCornerShape(10.dp)
            )
            .border(
                width = 1.dp,
                color = ObsidianCardBorder.copy(alpha = 0.65f),
                shape = RoundedCornerShape(10.dp)
            )
            .padding(horizontal = 10.dp, vertical = 4.dp)
            .testTag("telemetry_status_strip"),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Temperature + Battery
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
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                color = thermalColor,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1
            )
            telemetry.batteryPercent?.let { pct ->
                Spacer(modifier = Modifier.width(3.dp))
                Icon(
                    imageVector = if (telemetry.isCharging) {
                        Icons.Default.BatteryChargingFull
                    } else {
                        Icons.Default.BatteryStd
                    },
                    contentDescription = "Заряд батареи",
                    tint = if (pct <= 15) CoralError else TextSecondary,
                    modifier = Modifier.size(13.dp)
                )
                Text(
                    text = "$pct%",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                    color = if (pct <= 15) CoralError else TextSecondary,
                    maxLines = 1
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
                color = TextMuted,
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
