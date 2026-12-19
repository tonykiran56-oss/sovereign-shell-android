package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

private val CoreCenterWhiteCyan = Color(0xFFE0FBFC)
private val CoreBrightCyan = Color(0xFF00E5FF)
private val CoreWarmGold = Color(0xFFFFB300)

private val CoreListenGreen = Color(0xFF34D399)
private val CoreListenMint = Color(0xFFD1FAE5)
private val CoreThinkLightGold = Color(0xFFFEF3C7)

/**
 * Сверхлёгкий голографический компонент ядра для тёмного интерфейса (#090E14).
 * Не использует RuntimeShader и BlurMaskFilter — мягкость построена через
 * Brush.radialGradient, а скорость вращения, цвет и звуковые волны реагируют на состояние:
 * - LISTENING: зелёный цвет, ускоренное вращение от RMS и 3 расходящиеся волны
 * - THINKING: золотой цвет и ускоренное орбитальное вращение
 * - SPEAKING: яркий циан с золотым отблеском и пульсация по RMS
 */
@Composable
fun SmithStyleCore(
    isSpeaking: Boolean,
    modifier: Modifier = Modifier,
    isListening: Boolean = false,
    voiceLevel: Float = 0f,
    isThinking: Boolean = false,
    size: Dp = 136.dp
) {
    val activeAudio = isSpeaking || isListening
    val infiniteTransition = rememberInfiniteTransition(label = "smith_core_transition")

    val breathPhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = when {
                    isListening -> 460
                    isSpeaking -> 520
                    isThinking -> 860
                    else -> 2600
                },
                easing = FastOutSlowInEasing
            ),
            repeatMode = RepeatMode.Reverse
        ),
        label = "breath_phase"
    )

    // Непрерывный фазовый цикл для 3 концентрических звуковых волн при LISTENING
    val waveCycle by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1500, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "listen_wave_cycle"
    )

    val voiceBoost by animateFloatAsState(
        targetValue = if (activeAudio) voiceLevel.coerceIn(0f, 1f) else 0f,
        animationSpec = spring(stiffness = 280f, dampingRatio = 0.72f),
        label = "voice_boost"
    )

    val listenWaveAlpha by animateFloatAsState(
        targetValue = if (isListening) 1f else 0f,
        animationSpec = tween(durationMillis = 240),
        label = "listen_wave_alpha"
    )

    val activeEnergy by animateFloatAsState(
        targetValue = when {
            isListening -> 1f
            isSpeaking -> 0.95f
            isThinking -> 0.65f
            else -> 0f
        },
        animationSpec = tween(durationMillis = 280),
        label = "active_energy"
    )

    // Цвет ядра по состоянию: зелёный (слушает), золото (думает), циан (обычный/речь)
    val targetCoreColor = when {
        isListening -> CoreListenGreen
        isThinking -> CoreWarmGold
        else -> CoreBrightCyan
    }
    val targetCenterColor = when {
        isListening -> CoreListenMint
        isThinking -> CoreThinkLightGold
        else -> CoreCenterWhiteCyan
    }
    val targetRimColor = when {
        isListening -> CoreBrightCyan
        isThinking -> CoreWarmGold
        else -> CoreWarmGold
    }

    val coreColor by animateColorAsState(
        targetValue = targetCoreColor,
        animationSpec = tween(durationMillis = 320),
        label = "core_color"
    )
    val centerColor by animateColorAsState(
        targetValue = targetCenterColor,
        animationSpec = tween(durationMillis = 320),
        label = "center_color"
    )
    val rimColor by animateColorAsState(
        targetValue = targetRimColor,
        animationSpec = tween(durationMillis = 320),
        label = "rim_color"
    )

    // Непрерывное плавное вращение с динамической скоростью (без скачков при смене состояния)
    val targetRotationSpeed = when {
        isListening -> 60f + voiceBoost * 135f
        isSpeaking -> 44f + voiceBoost * 100f
        isThinking -> 74f
        else -> 12f
    }
    val latestSpeed by rememberUpdatedState(targetRotationSpeed)
    var rotationDeg by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(Unit) {
        var lastNanos = 0L
        while (true) {
            withFrameNanos { frameNanos ->
                if (lastNanos != 0L) {
                    val dtSec = ((frameNanos - lastNanos) / 1_000_000_000f).coerceIn(0f, 0.05f)
                    rotationDeg = (rotationDeg + latestSpeed * dtSec) % 360f
                }
                lastNanos = frameNanos
            }
        }
    }

    // Противофаза: когда ядро расширяется, внешнее гало сжимается
    val coreScale = when {
        activeAudio -> 0.92f + 0.14f * breathPhase + 0.14f * voiceBoost
        isThinking -> 0.95f + 0.09f * breathPhase
        else -> 0.97f + 0.05f * breathPhase
    }

    val innerHaloScale = if (activeAudio) {
        1.05f - 0.08f * breathPhase + 0.07f * voiceBoost
    } else if (isThinking) {
        1.04f - 0.05f * breathPhase
    } else {
        1.02f - 0.03f * breathPhase
    }

    val outerHaloScale = if (activeAudio) {
        1.09f - 0.11f * breathPhase + 0.09f * voiceBoost
    } else if (isThinking) {
        1.06f - 0.06f * breathPhase
    } else {
        1.03f - 0.04f * breathPhase
    }

    BoxWithConstraints(modifier = modifier.size(size)) {
        val density = LocalDensity.current
        val innerHaloStrokePx = with(density) { 12.dp.toPx() }
        val outerHaloStrokePx = with(density) { 16.dp.toPx() }
        val arcStrokePx = with(density) { 2.2.dp.toPx() }
        val waveStrokePx = with(density) { 1.6.dp.toPx() }

        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(this.size.width / 2f, this.size.height / 2f)
            val radius = this.size.minDimension / 2f

            // Анимация 3 концентрических звуковых «волн» при LISTENING
            if (listenWaveAlpha > 0.01f) {
                for (i in 0 until 3) {
                    val phase = (waveCycle + i / 3f) % 1f
                    val waveRadius = radius * (0.44f + phase * (0.50f + 0.08f * voiceBoost))
                    val alpha = (1f - phase) * (0.42f + 0.36f * voiceBoost) * listenWaveAlpha
                    drawCircle(
                        color = CoreListenGreen.copy(alpha = alpha.coerceIn(0f, 0.85f)),
                        radius = waveRadius,
                        center = center,
                        style = Stroke(width = waveStrokePx * (1.25f - phase * 0.45f))
                    )
                }
            }

            val rimBrush = Brush.radialGradient(
                colorStops = arrayOf(
                    0.0f to Color.Transparent,
                    0.26f to coreColor.copy(alpha = 0.24f),
                    0.40f to rimColor.copy(alpha = 0.44f),
                    0.56f to rimColor.copy(alpha = 0.14f),
                    0.78f to Color.Transparent
                ),
                center = center,
                radius = radius
            )

            val bodyBrush = Brush.radialGradient(
                colorStops = arrayOf(
                    0.0f to coreColor.copy(alpha = 0.96f),
                    0.25f to coreColor.copy(alpha = 0.72f),
                    0.44f to coreColor.copy(alpha = 0.24f),
                    0.70f to coreColor.copy(alpha = 0.05f),
                    1.0f to Color.Transparent
                ),
                center = center,
                radius = radius
            )

            val whiteCoreBrush = Brush.radialGradient(
                colorStops = arrayOf(
                    0.0f to centerColor.copy(alpha = 0.98f),
                    0.16f to centerColor.copy(alpha = 0.80f),
                    0.30f to coreColor.copy(alpha = 0.32f),
                    0.48f to Color.Transparent
                ),
                center = center,
                radius = radius
            )

            val innerHaloBrush = Brush.radialGradient(
                colorStops = arrayOf(
                    0.38f to Color.Transparent,
                    0.56f to coreColor.copy(alpha = 0.25f),
                    0.68f to rimColor.copy(alpha = 0.16f),
                    0.82f to Color.Transparent
                ),
                center = center,
                radius = radius
            )

            val outerHaloBrush = Brush.radialGradient(
                colorStops = arrayOf(
                    0.56f to Color.Transparent,
                    0.74f to coreColor.copy(alpha = 0.20f),
                    0.88f to centerColor.copy(alpha = 0.08f),
                    1.0f to Color.Transparent
                ),
                center = center,
                radius = radius
            )

            // Внешнее широкое рассеянное кольцо-гало
            withTransform({
                scale(outerHaloScale, outerHaloScale, pivot = center)
            }) {
                drawCircle(
                    brush = outerHaloBrush,
                    radius = radius * 0.84f,
                    center = center,
                    alpha = 0.85f + 0.15f * activeEnergy,
                    style = Stroke(width = outerHaloStrokePx)
                )
            }

            // Вращающиеся орбитальные дуги (делают скорость вращения хорошо заметной)
            val outerArcRadius = radius * 0.84f
            withTransform({
                rotate(degrees = rotationDeg, pivot = center)
            }) {
                val topLeft = Offset(center.x - outerArcRadius, center.y - outerArcRadius)
                val arcSize = Size(outerArcRadius * 2f, outerArcRadius * 2f)
                val arcAlpha = 0.34f + 0.42f * activeEnergy
                drawArc(
                    color = coreColor.copy(alpha = arcAlpha),
                    startAngle = 0f,
                    sweepAngle = 72f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = arcStrokePx, cap = StrokeCap.Round)
                )
                drawArc(
                    color = rimColor.copy(alpha = arcAlpha * 0.82f),
                    startAngle = 180f,
                    sweepAngle = 58f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = arcStrokePx, cap = StrokeCap.Round)
                )
            }

            // Внутреннее широкое полупрозрачное кольцо-гало + обратное вращение тонкой дуги
            withTransform({
                scale(innerHaloScale, innerHaloScale, pivot = center)
            }) {
                drawCircle(
                    brush = innerHaloBrush,
                    radius = radius * 0.62f,
                    center = center,
                    alpha = 0.85f + 0.15f * activeEnergy,
                    style = Stroke(width = innerHaloStrokePx)
                )
            }

            val innerArcRadius = radius * 0.62f
            withTransform({
                rotate(degrees = -rotationDeg * 1.35f, pivot = center)
            }) {
                val topLeft = Offset(center.x - innerArcRadius, center.y - innerArcRadius)
                val arcSize = Size(innerArcRadius * 2f, innerArcRadius * 2f)
                drawArc(
                    color = centerColor.copy(alpha = 0.28f + 0.42f * activeEnergy),
                    startAngle = 40f,
                    sweepAngle = 92f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = arcStrokePx * 0.85f, cap = StrokeCap.Round)
                )
                drawArc(
                    color = coreColor.copy(alpha = 0.24f + 0.36f * activeEnergy),
                    startAngle = 225f,
                    sweepAngle = 64f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = arcStrokePx * 0.85f, cap = StrokeCap.Round)
                )
            }

            // Компактное пульсирующее ядро: 3 наложенных радиальных градиента
            withTransform({
                scale(coreScale, coreScale, pivot = center)
            }) {
                drawCircle(
                    brush = rimBrush,
                    radius = radius * 0.68f,
                    center = center
                )
                drawCircle(
                    brush = bodyBrush,
                    radius = radius * 0.62f,
                    center = center
                )
                drawCircle(
                    brush = whiteCoreBrush,
                    radius = radius * 0.44f,
                    center = center
                )
            }
        }
    }
}
