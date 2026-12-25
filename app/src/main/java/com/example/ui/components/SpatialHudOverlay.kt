package com.example.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BatteryAlert
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.NightsStay
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Thermostat
import androidx.compose.material.icons.filled.WavingHand
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ambient.AmbientActionType
import com.example.ambient.AmbientNotice
import com.example.ambient.AmbientNoticeKind
import com.example.ui.theme.CoralError
import com.example.ui.theme.CyanElectric
import com.example.ui.theme.EmeraldOk
import com.example.ui.theme.GoldAmber
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlinx.coroutines.delay

/**
 * Determines whether a reply is long or contains fenced code and should
 * automatically expand the console for comfortable reading/action.
 */
fun shouldAutoExpandConsole(content: String): Boolean {
    if (content.contains("```")) return true
    if (content.length >= 420) return true
    if (content.count { it == '\n' } >= 9) return true
    return false
}

/**
 * Hardware-accelerated floating request capsule rising from the input bar
 * up into the central holographic orb, then dissolving on handoff.
 * Strictly zero relayout: all motion/scale/alpha read inside graphicsLayer.
 */
@Composable
fun EphemeralRequestCard(
    text: String,
    requestKey: String,
    onFinished: () -> Unit,
    modifier: Modifier = Modifier
) {
    val progress = remember(requestKey) { Animatable(0f) }
    val density = LocalDensity.current
    val travelPx = remember(density) { with(density) { 108.dp.toPx() } }

    LaunchedEffect(requestKey) {
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 920, easing = FastOutSlowInEasing)
        )
        onFinished()
    }

    val shape = remember { RoundedCornerShape(14.dp) }
    val glassBrush = remember {
        Brush.verticalGradient(
            colors = listOf(
                Color(0xFF14273A).copy(alpha = 0.88f),
                Color(0xFF0A1624).copy(alpha = 0.82f)
            )
        )
    }

    Box(
        modifier = modifier
            .fillMaxWidth(0.84f)
            .graphicsLayer {
                val p = progress.value
                translationY = (1f - p) * travelPx
                val s = 1f - (p * 0.24f)
                scaleX = s
                scaleY = s
                alpha = when {
                    p < 0.14f -> p / 0.14f
                    p > 0.66f -> ((1f - p) / 0.34f).coerceIn(0f, 1f)
                    else -> 0.95f
                }
            }
            .clip(shape)
            .background(glassBrush)
            .border(1.dp, GoldAmber.copy(alpha = 0.56f), shape)
            .padding(horizontal = 14.dp, vertical = 9.dp)
            .testTag("ephemeral_request_card")
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(GoldAmber)
            )
            Text(
                text = text.ifBlank { "Вложение отправлено ядру…" },
                style = MaterialTheme.typography.bodySmall,
                color = TextPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Lightweight single floating response card spawned directly under the orb.
 * Optimized glassmorphism (layered translucent gradients + vector stroke, no heavy blur).
 * Tap toggles reading hold; otherwise auto-archives smoothly into the console history.
 */
@Composable
fun EphemeralResponseCard(
    text: String,
    responseKey: String,
    isStreaming: Boolean,
    isError: Boolean,
    onOpenConsole: () -> Unit,
    onArchived: () -> Unit,
    modifier: Modifier = Modifier,
    sourceBadge: String? = null
) {
    val enterProgress = remember(responseKey) { Animatable(0f) }
    val exitProgress = remember(responseKey) { Animatable(0f) }
    val countdownProgress = remember(responseKey) { Animatable(1f) }
    var isHeld by remember(responseKey) { mutableStateOf(false) }

    val density = LocalDensity.current
    val dropDistancePx = remember(density) { with(density) { 36.dp.toPx() } }
    val archiveDriftPx = remember(density) { with(density) { 16.dp.toPx() } }

    LaunchedEffect(responseKey) {
        enterProgress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 380, easing = FastOutSlowInEasing)
        )
    }

    LaunchedEffect(responseKey, isStreaming, isHeld) {
        if (isStreaming) {
            countdownProgress.snapTo(1f)
            return@LaunchedEffect
        }
        if (isHeld) {
            return@LaunchedEffect
        }
        val remainingMs = (countdownProgress.value * 6500f).toLong().coerceAtLeast(1800L)
        countdownProgress.animateTo(
            targetValue = 0f,
            animationSpec = tween(durationMillis = remainingMs.toInt(), easing = LinearEasing)
        )
        delay(80L)
        exitProgress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 300, easing = FastOutSlowInEasing)
        )
        onArchived()
    }

    val accentColor = when {
        isError -> CoralError
        isHeld -> GoldAmber
        else -> CyanElectric
    }
    val shape = remember { RoundedCornerShape(16.dp) }
    val glassBrush = remember(isError) {
        Brush.verticalGradient(
            colors = if (isError) {
                listOf(
                    Color(0xFF2B1419).copy(alpha = 0.88f),
                    Color(0xFF170B0E).copy(alpha = 0.84f)
                )
            } else {
                listOf(
                    Color(0xFF102438).copy(alpha = 0.86f),
                    Color(0xFF071320).copy(alpha = 0.82f)
                )
            }
        )
    }

    val interactionSource = remember { MutableInteractionSource() }

    Column(
        modifier = modifier
            .fillMaxWidth(0.94f)
            .graphicsLayer {
                val e = enterProgress.value
                val x = exitProgress.value
                translationY = -(1f - e) * dropDistancePx + x * archiveDriftPx
                val s = 0.94f + 0.06f * e - 0.03f * x
                scaleX = s
                scaleY = s
                alpha = (e * (1f - x)).coerceIn(0f, 1f)
            }
            .clip(shape)
            .background(glassBrush)
            .border(
                width = if (isHeld) 1.2.dp else 1.dp,
                color = accentColor.copy(alpha = if (isHeld) 0.72f else 0.42f),
                shape = shape
            )
            .clickable(
                interactionSource = interactionSource,
                indication = null
            ) {
                if (!isStreaming) {
                    isHeld = !isHeld
                    if (!isHeld) {
                        // Brief pause will continue in LaunchedEffect
                    }
                }
            }
            .padding(horizontal = 14.dp, vertical = 10.dp)
            .testTag("ephemeral_response_card")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                val badgeColor = when {
                    isError -> CoralError
                    sourceBadge?.contains("27B", ignoreCase = true) == true -> GoldAmber
                    sourceBadge?.contains("STDOUT", ignoreCase = true) == true -> EmeraldOk
                    else -> CyanElectric
                }
                if (isStreaming) {
                    CircularProgressIndicator(
                        color = badgeColor,
                        strokeWidth = 1.6.dp,
                        modifier = Modifier.size(11.dp)
                    )
                    Text(
                        text = if (!sourceBadge.isNullOrBlank()) "$sourceBadge • ПОТОК" else "ПОТОК",
                        style = MaterialTheme.typography.labelSmall,
                        color = badgeColor,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                } else if (isHeld) {
                    Icon(
                        imageVector = Icons.Default.Pause,
                        contentDescription = "Удержание фокуса",
                        tint = GoldAmber,
                        modifier = Modifier.size(12.dp)
                    )
                    Text(
                        text = if (!sourceBadge.isNullOrBlank()) {
                            "УДЕРЖАНО • $sourceBadge"
                        } else {
                            "УДЕРЖАНО • тап — отпустить"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = GoldAmber,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(badgeColor.copy(alpha = 0.85f))
                    )
                    Text(
                        text = when {
                            isError -> "ОШИБКА"
                            !sourceBadge.isNullOrBlank() -> "[$sourceBadge]"
                            else -> "SOVEREIGN"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = badgeColor.copy(alpha = 0.92f),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = onOpenConsole)
                    .padding(horizontal = 6.dp, vertical = 2.dp)
                    .testTag("ephemeral_open_console_button")
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "Консоль",
                        color = TextSecondary,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Icon(
                        imageVector = Icons.Default.KeyboardArrowUp,
                        contentDescription = "Открыть консоль",
                        tint = CyanElectric,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(4.dp))

        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontFamily = JetBrainsMonoFamily,
                fontSize = 12.5.sp,
                lineHeight = 18.sp
            ),
            color = if (isError) CoralError.copy(alpha = 0.94f) else TextPrimary.copy(alpha = 0.94f),
            maxLines = 8,
            overflow = TextOverflow.Ellipsis
        )

        if (!isStreaming) {
            Spacer(modifier = Modifier.height(8.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.08f))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(2.dp)
                        .graphicsLayer {
                            scaleX = countdownProgress.value.coerceIn(0f, 1f)
                            transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 0.5f)
                        }
                        .background(accentColor.copy(alpha = if (isHeld) 0.85f else 0.55f))
                )
            }
        }
    }
}

/**
 * Compact swipe-up & tap handle directly above the collapsed input bar.
 * Opens the full console history/code view with a gentle upward swipe or tap.
 */
@Composable
fun ConsoleCollapseIndicator(
    messageCount: Int,
    onExpand: () -> Unit,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val swipeThresholdPx = remember(density) { with(density) { 36.dp.toPx() } }
    var dragAccum by remember { mutableFloatStateOf(0f) }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(12.dp))
            .pointerInput(Unit) {
                detectVerticalDragGestures(
                    onDragStart = { dragAccum = 0f },
                    onDragEnd = { dragAccum = 0f },
                    onDragCancel = { dragAccum = 0f },
                    onVerticalDrag = { _, dragAmount ->
                        dragAccum += dragAmount
                        if (dragAccum <= -swipeThresholdPx) {
                            dragAccum = 0f
                            onExpand()
                        }
                    }
                )
            }
            .clickable(onClick = onExpand)
            .padding(vertical = 4.dp)
            .testTag("console_swipe_indicator")
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Box(
                modifier = Modifier
                    .width(42.dp)
                    .height(3.dp)
                    .clip(CircleShape)
                    .background(CyanElectric.copy(alpha = 0.62f))
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.KeyboardArrowUp,
                    contentDescription = "Раскрыть консоль",
                    tint = CyanElectric.copy(alpha = 0.85f),
                    modifier = Modifier.size(13.dp)
                )
                Text(
                    text = if (messageCount > 0) "Консоль • $messageCount" else "Консоль",
                    color = TextMuted,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }
    }
}

/**
 * Compact floating translucent card for deterministic zero-LLM ProactiveMonitor notices
 * (battery/thermal gates, welcome-back reminder, PC bridge state, CTX > 85% hygiene).
 * Never pollutes chat history; supports silent night/dark mode indicator and one-tap actions.
 */
@Composable
fun AmbientNoticeCard(
    notice: AmbientNotice,
    onAction: (AmbientNotice) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val autoDismissMs = if (notice.actionType != AmbientActionType.NONE) 12_000L else 9_000L
    val enterAnim = remember(notice.id) { Animatable(0f) }

    LaunchedEffect(notice.id) {
        enterAnim.animateTo(1f, tween(durationMillis = 280, easing = FastOutSlowInEasing))
        delay(autoDismissMs)
        onDismiss()
    }

    val (accentColor, icon) = when (notice.kind) {
        AmbientNoticeKind.BATTERY_LOW_35,
        AmbientNoticeKind.BATTERY_ECO_20 -> GoldAmber to Icons.Default.BatteryAlert
        AmbientNoticeKind.BATTERY_BLOCK_15 -> CoralError to Icons.Default.BatteryAlert
        AmbientNoticeKind.BATTERY_OPT_80,
        AmbientNoticeKind.BATTERY_FULL_100 -> EmeraldOk to Icons.Default.BatteryChargingFull
        AmbientNoticeKind.THERMAL_WARN -> GoldAmber to Icons.Default.Thermostat
        AmbientNoticeKind.THERMAL_CRITICAL -> CoralError to Icons.Default.Thermostat
        AmbientNoticeKind.WELCOME_BACK -> CyanElectric to Icons.Default.WavingHand
        AmbientNoticeKind.PC_AVAILABLE -> EmeraldOk to Icons.Default.Computer
        AmbientNoticeKind.PC_LOST -> CoralError to Icons.Default.WifiOff
        AmbientNoticeKind.CTX_HYGIENE_85 -> GoldAmber to Icons.Default.Layers
    }

    val shape = remember { RoundedCornerShape(14.dp) }
    val bgBrush = remember {
        Brush.verticalGradient(
            colors = listOf(
                Color(0xFF102234).copy(alpha = 0.90f),
                Color(0xFF07121E).copy(alpha = 0.88f)
            )
        )
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer {
                val p = enterAnim.value
                alpha = p
                translationY = (1f - p) * 18f
            }
            .clip(shape)
            .background(bgBrush)
            .border(1.dp, accentColor.copy(alpha = 0.56f), shape)
            .padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 8.dp)
            .testTag("ambient_notice_card")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = notice.title,
                tint = accentColor,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = notice.title,
                style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.sp),
                color = accentColor,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (notice.isSilent) {
                Icon(
                    imageVector = Icons.Default.NightsStay,
                    contentDescription = "Тихий режим",
                    tint = TextMuted,
                    modifier = Modifier
                        .padding(horizontal = 4.dp)
                        .size(13.dp)
                )
            }
            IconButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("ambient_notice_dismiss")
            ) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = "Закрыть уведомление",
                    tint = TextMuted,
                    modifier = Modifier.size(16.dp)
                )
            }
        }

        Text(
            text = notice.message,
            style = MaterialTheme.typography.bodySmall.copy(
                fontSize = 11.5.sp,
                lineHeight = 16.sp
            ),
            color = TextPrimary.copy(alpha = 0.90f),
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(end = 8.dp)
        )

        val label = notice.actionLabel
        if (!label.isNullOrBlank() && notice.actionType != AmbientActionType.NONE) {
            Spacer(modifier = Modifier.height(4.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(end = 8.dp),
                horizontalArrangement = Arrangement.End
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(10.dp))
                        .background(accentColor.copy(alpha = 0.18f))
                        .border(0.9.dp, accentColor.copy(alpha = 0.72f), RoundedCornerShape(10.dp))
                        .clickable { onAction(notice) }
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                        .testTag("ambient_notice_action")
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelMedium.copy(fontSize = 11.5.sp),
                        color = accentColor,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

