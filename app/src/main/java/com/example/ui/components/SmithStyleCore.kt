package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

private val CoreCenterWhiteCyan = Color(0xFFE0FBFC)
private val CoreBrightCyan = Color(0xFF00E5FF)
private val CoreWarmGold = Color(0xFFFFB300)

/**
 * Сверхлёгкий голографический компонент ядра для тёмного интерфейса (#090E14).
 * Не использует RuntimeShader и BlurMaskFilter — вся мягкость построена через
 * кэшированные через remember Brush.radialGradient с альфа-каналами.
 */
@Composable
fun SmithStyleCore(
    isSpeaking: Boolean,
    modifier: Modifier = Modifier,
    voiceLevel: Float = 0f,
    isThinking: Boolean = false,
    size: Dp = 136.dp
) {
    val infiniteTransition = rememberInfiniteTransition(label = "smith_core_transition")

    val breathPhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = when {
                    isSpeaking -> 520
                    isThinking -> 900
                    else -> 2600
                },
                easing = FastOutSlowInEasing
            ),
            repeatMode = RepeatMode.Reverse
        ),
        label = "breath_phase"
    )

    val voiceBoost by animateFloatAsState(
        targetValue = if (isSpeaking) voiceLevel.coerceIn(0f, 1f) else 0f,
        animationSpec = spring(stiffness = 280f, dampingRatio = 0.72f),
        label = "voice_boost"
    )

    val activeEnergy by animateFloatAsState(
        targetValue = when {
            isSpeaking -> 1f
            isThinking -> 0.55f
            else -> 0f
        },
        animationSpec = tween(durationMillis = 280),
        label = "active_energy"
    )

    // Противофаза: когда ядро сжимается/расширяется, внешнее гало идёт в противофазе
    val coreScale = if (isSpeaking) {
        0.92f + 0.16f * breathPhase + 0.12f * voiceBoost
    } else if (isThinking) {
        0.95f + 0.08f * breathPhase
    } else {
        0.97f + 0.05f * breathPhase
    }

    val innerHaloScale = if (isSpeaking) {
        1.06f - 0.09f * breathPhase + 0.06f * voiceBoost
    } else {
        1.02f - 0.03f * breathPhase
    }

    val outerHaloScale = if (isSpeaking) {
        1.10f - 0.13f * breathPhase + 0.09f * voiceBoost
    } else {
        1.03f - 0.04f * breathPhase
    }

    BoxWithConstraints(modifier = modifier.size(size)) {
        val density = LocalDensity.current
        val minDimPx = with(density) { minWidth.coerceAtMost(minHeight).toPx() }
        val innerHaloStrokePx = with(density) { 13.dp.toPx() }
        val outerHaloStrokePx = with(density) { 17.dp.toPx() }

        // Кэшированные радиальные кисти — 0 аллокаций при каждом кадре анимации
        val brushes = remember(minDimPx) {
            val center = Offset(minDimPx / 2f, minDimPx / 2f)
            val radius = minDimPx / 2f

            val goldRimBrush = Brush.radialGradient(
                colorStops = arrayOf(
                    0.0f to Color.Transparent,
                    0.26f to CoreBrightCyan.copy(alpha = 0.24f),
                    0.40f to CoreWarmGold.copy(alpha = 0.42f),
                    0.56f to CoreWarmGold.copy(alpha = 0.12f),
                    0.78f to Color.Transparent
                ),
                center = center,
                radius = radius
            )

            val cyanBodyBrush = Brush.radialGradient(
                colorStops = arrayOf(
                    0.0f to CoreBrightCyan.copy(alpha = 0.95f),
                    0.25f to CoreBrightCyan.copy(alpha = 0.72f),
                    0.44f to CoreBrightCyan.copy(alpha = 0.24f),
                    0.70f to CoreBrightCyan.copy(alpha = 0.05f),
                    1.0f to Color.Transparent
                ),
                center = center,
                radius = radius
            )

            val whiteCyanCoreBrush = Brush.radialGradient(
                colorStops = arrayOf(
                    0.0f to CoreCenterWhiteCyan.copy(alpha = 0.98f),
                    0.16f to CoreCenterWhiteCyan.copy(alpha = 0.78f),
                    0.30f to CoreBrightCyan.copy(alpha = 0.30f),
                    0.48f to Color.Transparent
                ),
                center = center,
                radius = radius
            )

            val innerHaloBrush = Brush.radialGradient(
                colorStops = arrayOf(
                    0.38f to Color.Transparent,
                    0.56f to CoreBrightCyan.copy(alpha = 0.24f),
                    0.68f to CoreWarmGold.copy(alpha = 0.15f),
                    0.82f to Color.Transparent
                ),
                center = center,
                radius = radius
            )

            val outerHaloBrush = Brush.radialGradient(
                colorStops = arrayOf(
                    0.56f to Color.Transparent,
                    0.74f to CoreBrightCyan.copy(alpha = 0.18f),
                    0.88f to CoreCenterWhiteCyan.copy(alpha = 0.08f),
                    1.0f to Color.Transparent
                ),
                center = center,
                radius = radius
            )

            SmithCoreBrushes(
                goldRimBrush = goldRimBrush,
                cyanBodyBrush = cyanBodyBrush,
                whiteCyanCoreBrush = whiteCyanCoreBrush,
                innerHaloBrush = innerHaloBrush,
                outerHaloBrush = outerHaloBrush
            )
        }

        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(this.size.width / 2f, this.size.height / 2f)
            val radius = this.size.minDimension / 2f

            // Внешнее широкое рассеянное кольцо-гало (в противофазе при речи)
            withTransform({
                scale(outerHaloScale, outerHaloScale, pivot = center)
            }) {
                drawCircle(
                    brush = brushes.outerHaloBrush,
                    radius = radius * 0.84f,
                    center = center,
                    alpha = 0.85f + 0.15f * activeEnergy,
                    style = Stroke(width = outerHaloStrokePx)
                )
            }

            // Внутреннее широкое полупрозрачное кольцо-гало
            withTransform({
                scale(innerHaloScale, innerHaloScale, pivot = center)
            }) {
                drawCircle(
                    brush = brushes.innerHaloBrush,
                    radius = radius * 0.62f,
                    center = center,
                    alpha = 0.85f + 0.15f * activeEnergy,
                    style = Stroke(width = innerHaloStrokePx)
                )
            }

            // Компактное пульсирующее ядро: 3 наложенных радиальных градиента
            withTransform({
                scale(coreScale, coreScale, pivot = center)
            }) {
                // Слой 1: Тёплый золотистый отблеск #FFB300 по краю ядра
                drawCircle(
                    brush = brushes.goldRimBrush,
                    radius = radius * 0.68f,
                    center = center
                )
                // Слой 2: Яркий циан #00E5FF
                drawCircle(
                    brush = brushes.cyanBodyBrush,
                    radius = radius * 0.62f,
                    center = center
                )
                // Слой 3: Плотный бело-бирюзовый центр #E0FBFC
                drawCircle(
                    brush = brushes.whiteCyanCoreBrush,
                    radius = radius * 0.44f,
                    center = center
                )
            }
        }
    }
}

private data class SmithCoreBrushes(
    val goldRimBrush: Brush,
    val cyanBodyBrush: Brush,
    val whiteCyanCoreBrush: Brush,
    val innerHaloBrush: Brush,
    val outerHaloBrush: Brush
)
