package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeMute
import androidx.compose.material.icons.automirrored.filled.VolumeDown
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.BrightnessMedium
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.FlashlightOff
import androidx.compose.material.icons.filled.FlashlightOn
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.actions.QuickActionType
import com.example.ui.theme.CoralError
import com.example.ui.theme.CyanElectric
import com.example.ui.theme.CyanTealDark
import com.example.ui.theme.EmeraldOk
import com.example.ui.theme.GoldAmber
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianCardBorder
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.hudPressScale
import com.example.ui.theme.hudTactileGradient

@Composable
fun QuickActionsBar(
    isFlashlightOn: Boolean,
    onActionClick: (QuickActionType) -> Unit,
    modifier: Modifier = Modifier
) {
    LazyRow(
        modifier = modifier
            .fillMaxWidth()
            .testTag("quick_actions_row"),
        contentPadding = PaddingValues(start = 10.dp, end = 28.dp, top = 2.dp, bottom = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        items(QuickActionType.entries, key = { it.name }) { action ->
            val icon: ImageVector
            val tint: Color
            val active = action == QuickActionType.FLASHLIGHT && isFlashlightOn

            when (action) {
                QuickActionType.TIME -> {
                    icon = Icons.Default.Schedule
                    tint = CyanElectric
                }
                QuickActionType.NOTE -> {
                    icon = Icons.Default.EditNote
                    tint = EmeraldOk
                }
                QuickActionType.TIMER -> {
                    icon = Icons.Default.Timer
                    tint = GoldAmber
                }
                QuickActionType.FLASHLIGHT -> {
                    icon = if (isFlashlightOn) Icons.Default.FlashlightOn else Icons.Default.FlashlightOff
                    tint = if (isFlashlightOn) GoldAmber else TextSecondary
                }
                QuickActionType.BRIGHTNESS -> {
                    icon = Icons.Default.BrightnessMedium
                    tint = CyanElectric
                }
                QuickActionType.SOUND -> {
                    icon = Icons.AutoMirrored.Filled.VolumeUp
                    tint = CyanElectric
                }
                QuickActionType.CALCULATOR -> {
                    icon = Icons.Default.Calculate
                    tint = TextPrimary
                }
                QuickActionType.ALARM -> {
                    icon = Icons.Default.Alarm
                    tint = GoldAmber
                }
                QuickActionType.RETRY -> {
                    icon = Icons.Default.Refresh
                    tint = EmeraldOk
                }
            }

            val chipInteraction = remember { MutableInteractionSource() }
            Surface(
                onClick = { onActionClick(action) },
                interactionSource = chipInteraction,
                shape = RoundedCornerShape(9.dp),
                color = Color.Transparent,
                border = BorderStroke(
                    width = 1.dp,
                    color = if (active) GoldAmber.copy(alpha = 0.85f) else CyanElectric.copy(alpha = 0.2f)
                ),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .hudPressScale(chipInteraction)
                    .testTag("quick_action_${action.name.lowercase()}")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .hudTactileGradient(
                            topColor = if (active) Color(0xFF3E3012) else Color(0xFF162436),
                            bottomColor = if (active) Color(0xFF1E1708) else Color(0xFF0A111C),
                            topHighlightAlpha = if (active) 0.18f else 0.12f
                        )
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = action.label,
                        tint = tint,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = action.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (active) GoldAmber else TextPrimary,
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
fun QuickNoteDialog(
    clipboardPreview: String?,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit
) {
    var noteText by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ObsidianSurface,
        title = {
            Text("Быстрая заметка (memory.db)", color = TextPrimary, style = MaterialTheme.typography.titleMedium)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (!clipboardPreview.isNullOrBlank()) {
                    OutlinedButton(
                        onClick = {
                            onSave(clipboardPreview)
                            onDismiss()
                        },
                        border = BorderStroke(1.dp, EmeraldOk.copy(alpha = 0.65f)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = EmeraldOk),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(
                            imageVector = Icons.Default.ContentPaste,
                            contentDescription = "Вставить из буфера",
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Сохранить из буфера (${clipboardPreview.take(24)}…)",
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1
                        )
                    }
                }
                OutlinedTextField(
                    value = noteText,
                    onValueChange = { noteText = it },
                    label = { Text("Текст заметки") },
                    minLines = 2,
                    maxLines = 5,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = CyanElectric,
                        unfocusedBorderColor = ObsidianCardBorder,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary,
                        focusedLabelColor = CyanElectric,
                        unfocusedLabelColor = TextSecondary
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (noteText.isNotBlank()) {
                        onSave(noteText)
                        onDismiss()
                    }
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = CyanElectric,
                    contentColor = ObsidianBg
                )
            ) {
                Text("Сохранить")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Отмена", color = TextSecondary)
            }
        }
    )
}

@Composable
fun QuickTimerDialog(
    onDismiss: () -> Unit,
    onStartTimer: (Int) -> Unit
) {
    var customMinutes by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ObsidianSurface,
        title = {
            Text("Таймер", color = TextPrimary, style = MaterialTheme.typography.titleMedium)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(5, 15, 30).forEach { mins ->
                        Button(
                            onClick = {
                                onStartTimer(mins)
                                onDismiss()
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = CyanTealDark,
                                contentColor = CyanElectric
                            ),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("$mins м")
                        }
                    }
                }
                OutlinedTextField(
                    value = customMinutes,
                    onValueChange = { customMinutes = it.filter(Char::isDigit).take(3) },
                    label = { Text("Свои минуты (1–720)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = GoldAmber,
                        unfocusedBorderColor = ObsidianCardBorder,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary,
                        focusedLabelColor = GoldAmber,
                        unfocusedLabelColor = TextSecondary
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val mins = customMinutes.toIntOrNull()
                    if (mins != null && mins > 0) {
                        onStartTimer(mins)
                        onDismiss()
                    }
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = GoldAmber,
                    contentColor = ObsidianBg
                )
            ) {
                Text("Старт")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Отмена", color = TextSecondary)
            }
        }
    )
}

@Composable
fun QuickBrightnessDialog(
    initialBrightness: Float,
    onDismiss: () -> Unit,
    onApplyBrightness: (Float) -> Unit
) {
    var value by remember { mutableFloatStateOf(if (initialBrightness < 0f) 0.5f else initialBrightness) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ObsidianSurface,
        title = {
            Text("Яркость экрана", color = TextPrimary, style = MaterialTheme.typography.titleMedium)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "${(value * 100).toInt()}%",
                    style = MaterialTheme.typography.labelMedium,
                    color = CyanElectric,
                    fontWeight = FontWeight.Bold
                )
                Slider(
                    value = value,
                    onValueChange = {
                        value = it
                        onApplyBrightness(it)
                    },
                    valueRange = 0.05f..1f,
                    colors = SliderDefaults.colors(
                        thumbColor = CyanElectric,
                        activeTrackColor = CyanElectric,
                        inactiveTrackColor = ObsidianBg
                    )
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf("15%" to 0.15f, "50%" to 0.5f, "100%" to 1f).forEach { (label, level) ->
                        OutlinedButton(
                            onClick = {
                                value = level
                                onApplyBrightness(level)
                            },
                            border = BorderStroke(1.dp, ObsidianCardBorder),
                            shape = RoundedCornerShape(8.dp),
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 6.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(label, style = MaterialTheme.typography.labelSmall, color = TextPrimary)
                        }
                    }
                }
                TextButton(
                    onClick = {
                        onApplyBrightness(-1f)
                        onDismiss()
                    },
                    modifier = Modifier.align(Alignment.End)
                ) {
                    Text("Автояркость системы", color = TextMuted, style = MaterialTheme.typography.labelSmall)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                colors = ButtonDefaults.buttonColors(
                    containerColor = CyanElectric,
                    contentColor = ObsidianBg
                )
            ) {
                Text("Готово")
            }
        }
    )
}

@Composable
fun QuickSoundDialog(
    onDismiss: () -> Unit,
    onVolumeUp: () -> Unit,
    onVolumeDown: () -> Unit,
    onVolumeMute: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ObsidianSurface,
        title = {
            Text("Громкость мультимедиа", color = TextPrimary, style = MaterialTheme.typography.titleMedium)
        },
        text = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onVolumeDown,
                    border = BorderStroke(1.dp, CyanElectric.copy(alpha = 0.6f)),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = CyanElectric),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.AutoMirrored.Filled.VolumeDown, contentDescription = "Тише")
                        Text("Тише", style = MaterialTheme.typography.labelSmall)
                    }
                }
                OutlinedButton(
                    onClick = onVolumeMute,
                    border = BorderStroke(1.dp, CoralError.copy(alpha = 0.6f)),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = CoralError),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.AutoMirrored.Filled.VolumeMute, contentDescription = "Mute")
                        Text("Mute", style = MaterialTheme.typography.labelSmall)
                    }
                }
                Button(
                    onClick = onVolumeUp,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = CyanTealDark,
                        contentColor = CyanElectric
                    ),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = "Громче")
                        Text("Громче", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Закрыть", color = TextSecondary)
            }
        }
    )
}

@Composable
fun QuickAlarmDialog(
    onDismiss: () -> Unit,
    onSetAlarm: (hour: Int, minute: Int) -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ObsidianSurface,
        title = {
            Text("Будильник (пресеты)", color = TextPrimary, style = MaterialTheme.typography.titleMedium)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Выберите время утреннего будильника:",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(7 to 0, 7 to 30).forEach { (h, m) ->
                        Button(
                            onClick = {
                                onSetAlarm(h, m)
                                onDismiss()
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = GoldAmber,
                                contentColor = ObsidianBg
                            ),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(String.format("%02d:%02d", h, m), fontWeight = FontWeight.Bold)
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(8 to 0, 9 to 0).forEach { (h, m) ->
                        OutlinedButton(
                            onClick = {
                                onSetAlarm(h, m)
                                onDismiss()
                            },
                            border = BorderStroke(1.dp, GoldAmber.copy(alpha = 0.65f)),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = GoldAmber),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(String.format("%02d:%02d", h, m), fontWeight = FontWeight.Bold)
                        }
                    }
                }
                Spacer(modifier = Modifier.height(2.dp))
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Отмена", color = TextSecondary)
            }
        }
    )
}
