package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Visual states of the local Sovereign Shell AI orb.
 */
enum class OrbState {
    IDLE,
    LISTENING,
    THINKING,
    SPEAKING
}

private val OrbCyan = Color(0xFF00E5FF)
private val OrbCyanLight = Color(0xFF6EF5FF)
private val OrbCyanDeep = Color(0xFF054B5E)
private val OrbWhiteCyan = Color(0xFFEAFBFF)
private val OrbIceBlue = Color(0xFF9ADCF2)
private val OrbGold = Color(0xFFFFB300)
private val OrbGoldLight = Color(0xFFFFE599)
private val OrbPink = Color(0xFFFF4081)
private val OrbDeepSpace = Color(0xFF06131E)

private const val TWO_PI = (PI * 2.0).toFloat()
private const val MEMBRANE_SEGMENTS = 72
private const val WAVE_SEGMENTS = 56
private const val SPIRAL_SEGMENTS = 28
private const val SPIRAL_ARMS = 4
private const val PARTICLE_COUNT = 15

/**
 * Pre-allocated draw cache guaranteeing ZERO heap allocations per frame inside Canvas.
 * All Paths, Stroke configs, and particle arrays are allocated once; Brushes refresh only on resize.
 */
private class OrbDrawCache {
    val membraneOuter = Path()
    val membraneMid = Path()
    val membraneInner = Path()

    val waveFillPrimary = Path()
    val waveFillSecondary = Path()
    val waveFillTertiary = Path()
    val waveCrestPrimary = Path()
    val waveCrestSecondary = Path()

    val spiralPaths = Array(SPIRAL_ARMS) { Path() }

    // Pre-allocated Stroke styles (updated only on size change)
    var rimGlowWide = Stroke(width = 6f, cap = StrokeCap.Round)
    var membraneStroke = Stroke(width = 2.4f, cap = StrokeCap.Round)
    var membraneThin = Stroke(width = 1.4f, cap = StrokeCap.Round)
    var sheenStroke = Stroke(width = 3.2f, cap = StrokeCap.Round)
    var waveStrokeMain = Stroke(width = 2.6f, cap = StrokeCap.Round)
    var waveStrokeSec = Stroke(width = 1.7f, cap = StrokeCap.Round)
    var spiralGlowStroke = Stroke(width = 4.2f, cap = StrokeCap.Round)
    var spiralCoreStroke = Stroke(width = 1.7f, cap = StrokeCap.Round)
    var rippleStroke = Stroke(width = 2.4f, cap = StrokeCap.Round)
    var rippleThinStroke = Stroke(width = 1.2f, cap = StrokeCap.Round)

    // Pre-allocated arrays for 15 micro-particles
    val particleAngle = FloatArray(PARTICLE_COUNT) { i ->
        (i.toFloat() / PARTICLE_COUNT) * TWO_PI + ((i * 37) % 10) * 0.08f
    }
    val particleDist = FloatArray(PARTICLE_COUNT) { i ->
        0.18f + ((i * 53) % 100) / 100f * 0.62f
    }
    val particleSpeed = FloatArray(PARTICLE_COUNT) { i ->
        0.24f + ((i * 29) % 100) / 100f * 0.44f
    }
    val particlePhase = FloatArray(PARTICLE_COUNT) { i ->
        ((i * 71) % 628) / 100f
    }
    val particleRadiusFactor = FloatArray(PARTICLE_COUNT) { i ->
        0.013f + ((i * 19) % 10) * 0.0022f
    }

    private var cachedWidth = -1f
    private var cachedHeight = -1f

    lateinit var idleAmbient: Brush
    lateinit var idleGlassFill: Brush
    lateinit var idleInnerCore: Brush

    lateinit var listenAmbient: Brush
    lateinit var listenFillBrushA: Brush
    lateinit var listenFillBrushB: Brush
    lateinit var listenAxisBrush: Brush

    lateinit var thinkAmbient: Brush
    lateinit var thinkGlassFill: Brush
    lateinit var thinkCoreBrush: Brush

    lateinit var speakAmbient: Brush
    lateinit var speakGlassFill: Brush
    lateinit var speakCoreBrush: Brush
    lateinit var speakGoldRimBrush: Brush

    fun ensureSize(width: Float, height: Float) {
        if (width == cachedWidth && height == cachedHeight) return
        cachedWidth = width
        cachedHeight = height

        val cx = width * 0.5f
        val cy = height * 0.5f
        val center = Offset(cx, cy)
        val r = minOf(width, height) * 0.5f
        val unit = (r / 66f).coerceAtLeast(0.55f)

        rimGlowWide = Stroke(width = 5.6f * unit, cap = StrokeCap.Round)
        membraneStroke = Stroke(width = 1.9f * unit, cap = StrokeCap.Round)
        membraneThin = Stroke(width = 1.15f * unit, cap = StrokeCap.Round)
        sheenStroke = Stroke(width = 2.8f * unit, cap = StrokeCap.Round)
        waveStrokeMain = Stroke(width = 2.1f * unit, cap = StrokeCap.Round)
        waveStrokeSec = Stroke(width = 1.35f * unit, cap = StrokeCap.Round)
        spiralGlowStroke = Stroke(width = 4.6f * unit, cap = StrokeCap.Round)
        spiralCoreStroke = Stroke(width = 1.6f * unit, cap = StrokeCap.Round)
        rippleStroke = Stroke(width = 2.0f * unit, cap = StrokeCap.Round)
        rippleThinStroke = Stroke(width = 1.0f * unit, cap = StrokeCap.Round)

        // IDLE: glassy deep cyan bubble with bright Fresnel rim
        idleAmbient = Brush.radialGradient(
            colorStops = arrayOf(
                0.0f to OrbCyan.copy(alpha = 0.22f),
                0.42f to OrbCyan.copy(alpha = 0.14f),
                0.76f to OrbCyanDeep.copy(alpha = 0.08f),
                1.0f to Color.Transparent
            ),
            center = center,
            radius = r
        )
        idleGlassFill = Brush.radialGradient(
            colorStops = arrayOf(
                0.0f to OrbDeepSpace.copy(alpha = 0.36f),
                0.48f to OrbCyanDeep.copy(alpha = 0.30f),
                0.76f to OrbCyan.copy(alpha = 0.34f),
                0.92f to OrbCyanLight.copy(alpha = 0.22f),
                1.0f to Color.Transparent
            ),
            center = center,
            radius = r * 0.72f
        )
        idleInnerCore = Brush.radialGradient(
            colorStops = arrayOf(
                0.0f to OrbCyanLight.copy(alpha = 0.32f),
                0.55f to OrbCyan.copy(alpha = 0.12f),
                1.0f to Color.Transparent
            ),
            center = center,
            radius = r * 0.44f
        )

        // LISTENING: translucent cyan filled 3D sinusoidal ribbons (no ring!)
        listenAmbient = Brush.radialGradient(
            colorStops = arrayOf(
                0.0f to OrbCyan.copy(alpha = 0.26f),
                0.48f to OrbCyanDeep.copy(alpha = 0.14f),
                1.0f to Color.Transparent
            ),
            center = center,
            radius = r * 0.96f
        )
        listenFillBrushA = Brush.verticalGradient(
            colorStops = arrayOf(
                0.0f to OrbCyanLight.copy(alpha = 0.56f),
                0.50f to OrbCyan.copy(alpha = 0.16f),
                1.0f to OrbCyanLight.copy(alpha = 0.52f)
            ),
            startY = cy - r * 0.48f,
            endY = cy + r * 0.48f
        )
        listenFillBrushB = Brush.verticalGradient(
            colorStops = arrayOf(
                0.0f to OrbWhiteCyan.copy(alpha = 0.38f),
                0.50f to OrbCyanDeep.copy(alpha = 0.10f),
                1.0f to OrbCyan.copy(alpha = 0.36f)
            ),
            startY = cy - r * 0.42f,
            endY = cy + r * 0.42f
        )
        listenAxisBrush = Brush.horizontalGradient(
            colors = listOf(
                Color.Transparent,
                OrbCyan.copy(alpha = 0.55f),
                OrbWhiteCyan.copy(alpha = 0.85f),
                OrbCyan.copy(alpha = 0.55f),
                Color.Transparent
            ),
            startX = cx - r * 0.96f,
            endX = cx + r * 0.96f
        )

        // THINKING: amber-gold & magenta-rose swirling galaxy vortex
        thinkAmbient = Brush.radialGradient(
            colorStops = arrayOf(
                0.0f to OrbGold.copy(alpha = 0.28f),
                0.46f to OrbPink.copy(alpha = 0.18f),
                0.78f to OrbPink.copy(alpha = 0.06f),
                1.0f to Color.Transparent
            ),
            center = center,
            radius = r
        )
        thinkGlassFill = Brush.radialGradient(
            colorStops = arrayOf(
                0.0f to OrbGoldLight.copy(alpha = 0.38f),
                0.36f to OrbGold.copy(alpha = 0.26f),
                0.68f to OrbPink.copy(alpha = 0.30f),
                0.94f to OrbGold.copy(alpha = 0.18f),
                1.0f to Color.Transparent
            ),
            center = center,
            radius = r * 0.72f
        )
        thinkCoreBrush = Brush.radialGradient(
            colorStops = arrayOf(
                0.0f to Color(0xFFFFF6D6).copy(alpha = 0.90f),
                0.38f to OrbGold.copy(alpha = 0.50f),
                0.76f to OrbPink.copy(alpha = 0.22f),
                1.0f to Color.Transparent
            ),
            center = center,
            radius = r * 0.34f
        )

        // SPEAKING: pearl white-cyan layered glass with champagne gold sheen & ripples
        speakAmbient = Brush.radialGradient(
            colorStops = arrayOf(
                0.0f to OrbWhiteCyan.copy(alpha = 0.32f),
                0.38f to OrbIceBlue.copy(alpha = 0.18f),
                0.68f to OrbGold.copy(alpha = 0.11f),
                1.0f to Color.Transparent
            ),
            center = center,
            radius = r
        )
        speakGlassFill = Brush.radialGradient(
            colorStops = arrayOf(
                0.0f to Color.White.copy(alpha = 0.65f),
                0.32f to OrbWhiteCyan.copy(alpha = 0.44f),
                0.62f to OrbIceBlue.copy(alpha = 0.36f),
                0.86f to OrbCyan.copy(alpha = 0.22f),
                1.0f to Color.Transparent
            ),
            center = center,
            radius = r * 0.74f
        )
        speakCoreBrush = Brush.radialGradient(
            colorStops = arrayOf(
                0.0f to Color.White.copy(alpha = 0.98f),
                0.36f to OrbWhiteCyan.copy(alpha = 0.76f),
                0.72f to OrbCyanLight.copy(alpha = 0.30f),
                1.0f to Color.Transparent
            ),
            center = center,
            radius = r * 0.36f
        )
        speakGoldRimBrush = Brush.linearGradient(
            colors = listOf(
                OrbGoldLight.copy(alpha = 0.70f),
                OrbWhiteCyan.copy(alpha = 0.52f),
                OrbCyanLight.copy(alpha = 0.62f),
                OrbGold.copy(alpha = 0.48f)
            ),
            start = Offset(cx - r * 0.65f, cy - r * 0.55f),
            end = Offset(cx + r * 0.65f, cy + r * 0.55f)
        )
    }
}

private fun fillMembranePath(
    path: Path,
    cx: Float,
    cy: Float,
    baseR: Float,
    amp: Float,
    time: Float,
    phaseOffset: Float,
    freqA: Float,
    freqB: Float,
    freqC: Float,
    speedScale: Float
) {
    path.reset()
    for (i in 0..MEMBRANE_SEGMENTS) {
        val angle = (i.toFloat() / MEMBRANE_SEGMENTS) * TWO_PI
        val w1 = sin(angle * freqA + time * 1.35f * speedScale + phaseOffset)
        val w2 = sin(angle * freqB - time * 1.05f * speedScale - phaseOffset * 0.7f) * 0.52f
        val w3 = cos(angle * freqC + time * 0.80f * speedScale + phaseOffset * 1.3f) * 0.34f
        val rr = baseR + amp * (w1 + w2 + w3) * 0.50f
        val px = cx + cos(angle) * rr
        val py = cy + sin(angle) * rr
        if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
    }
    path.close()
}

private fun fillWaveRibbonPath(
    fillPath: Path,
    crestPath: Path?,
    cx: Float,
    cy: Float,
    halfSpan: Float,
    maxWaveH: Float,
    freq: Float,
    speed: Float,
    phase: Float,
    time: Float,
    mirrorSign: Float
) {
    fillPath.reset()
    crestPath?.reset()
    val startX = cx - halfSpan
    fillPath.moveTo(startX, cy)
    for (i in 0..WAVE_SEGMENTS) {
        val u = i.toFloat() / WAVE_SEGMENTS
        val x = startX + u * (halfSpan * 2f)
        val env = sin(u * PI.toFloat())
        val envPow = env * env
        val y = cy + mirrorSign * sin(u * TWO_PI * freq + time * speed + phase) * maxWaveH * envPow
        fillPath.lineTo(x, y)
        if (crestPath != null) {
            if (i == 0) crestPath.moveTo(x, y) else crestPath.lineTo(x, y)
        }
    }
    fillPath.lineTo(cx + halfSpan, cy)
    fillPath.close()
}

/**
 * High-performance, battery-conscious AI Orb for Sovereign Shell v10.0.
 *
 * Resource & Lifecycle guarantees:
 *  - Tracks both [isVisible] and [LocalLifecycleOwner] (auto-pauses on ON_PAUSE / ON_STOP).
 *  - When invisible or paused, NO frame loop runs and NO Canvas is drawn (0% CPU/GPU).
 *  - Zero heap allocations per frame: Paths, Strokes, Brushes, and 15 micro-particle arrays cached via remember.
 *  - Zero BlurMaskFilter, zero RuntimeShader, and NO external rings or frames.
 */
@Composable
fun SovereignMobileOrb(
    state: OrbState,
    isVisible: Boolean,
    micAmplitude: Float = 0f,
    ttsAmplitude: Float = 0f,
    size: Dp = 132.dp,
    modifier: Modifier = Modifier
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    var isResumed by remember(lifecycleOwner) {
        mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> isResumed = true
                Lifecycle.Event.ON_PAUSE,
                Lifecycle.Event.ON_STOP,
                Lifecycle.Event.ON_DESTROY -> isResumed = false
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    val isActive = isVisible && isResumed
    if (!isActive) {
        // Hard 0% CPU/GPU load when hidden, fullscreen chat, other tab, or app paused
        Box(modifier = modifier.size(size))
        return
    }

    val latestState by rememberUpdatedState(state)
    val latestMic by rememberUpdatedState(micAmplitude.coerceIn(0f, 1f))
    val latestTts by rememberUpdatedState(ttsAmplitude.coerceIn(0f, 1f))

    val cache = remember { OrbDrawCache() }
    var timeSec by remember { mutableFloatStateOf(0f) }
    var smoothMic by remember { mutableFloatStateOf(0f) }
    var smoothTts by remember { mutableFloatStateOf(0f) }
    var listenMorph by remember { mutableFloatStateOf(if (state == OrbState.LISTENING) 1f else 0f) }

    LaunchedEffect(isActive) {
        var lastNanos = 0L
        while (true) {
            withFrameNanos { frameNanos ->
                if (lastNanos != 0L) {
                    val dt = ((frameNanos - lastNanos) / 1_000_000_000f).coerceIn(0f, 0.05f)
                    val speed = when (latestState) {
                        OrbState.IDLE -> 1.0f
                        OrbState.LISTENING -> 1.9f
                        OrbState.THINKING -> 2.4f
                        OrbState.SPEAKING -> 1.95f
                    }
                    timeSec = (timeSec + dt * speed) % 1000f
                    smoothMic += (latestMic - smoothMic) * (dt * 12f).coerceIn(0f, 1f)
                    smoothTts += (latestTts - smoothTts) * (dt * 10f).coerceIn(0f, 1f)
                    val targetMorph = if (latestState == OrbState.LISTENING) 1f else 0f
                    listenMorph += (targetMorph - listenMorph) * (dt * 6.5f).coerceIn(0f, 1f)
                }
                lastNanos = frameNanos
            }
        }
    }

    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val cx = w * 0.5f
        val cy = h * 0.5f
        val radius = minOf(w, h) * 0.5f
        if (radius <= 1f) return@Canvas

        cache.ensureSize(w, h)

        val t = timeSec
        val currentState = latestState
        val m = listenMorph

        // 1. Soft seamless ambient glow (no external rings/bezels)
        val ambientBrush = when (currentState) {
            OrbState.IDLE -> cache.idleAmbient
            OrbState.LISTENING -> cache.listenAmbient
            OrbState.THINKING -> cache.thinkAmbient
            OrbState.SPEAKING -> cache.speakAmbient
        }
        drawCircle(brush = ambientBrush, radius = radius, center = Offset(cx, cy))

        // 2. Layered Organic Membrane Sphere (IDLE / THINKING / SPEAKING)
        val sphereAlpha = (1f - m).coerceIn(0f, 1f)
        if (sphereAlpha > 0.02f) {
            val isThinking = currentState == OrbState.THINKING
            val isSpeaking = currentState == OrbState.SPEAKING

            val breath = sin(t * 1.15f) * 0.036f + sin(t * 0.52f) * 0.015f
            val ttsBoost = if (isSpeaking) {
                smoothTts * 0.095f + sin(t * 4.0f) * (0.028f + smoothTts * 0.045f)
            } else {
                0f
            }
            val baseR = radius * (0.58f + breath + ttsBoost)
            val amp = when {
                isThinking -> radius * 0.052f
                isSpeaking -> radius * (0.044f + smoothTts * 0.032f)
                else -> radius * 0.038f
            }
            val freqA = if (isThinking) 5f else if (isSpeaking) 6f else 5f
            val freqB = if (isThinking) 7f else if (isSpeaking) 8f else 7f
            val freqC = 3f
            val speedScale = if (isThinking) 1.55f else if (isSpeaking) 1.30f else 0.85f

            fillMembranePath(cache.membraneOuter, cx, cy, baseR, amp, t, 0f, freqA, freqB, freqC, speedScale)
            fillMembranePath(cache.membraneMid, cx, cy, baseR * 0.94f, amp * 0.95f, t, 2.05f, freqA, freqB, freqC, -speedScale * 0.8f)
            fillMembranePath(cache.membraneInner, cx, cy, baseR * 0.87f, amp * 0.82f, t, 4.10f, freqB, freqC, freqA, speedScale * 0.65f)

            val glassFill = when {
                isThinking -> cache.thinkGlassFill
                isSpeaking -> cache.speakGlassFill
                else -> cache.idleGlassFill
            }
            drawPath(path = cache.membraneOuter, brush = glassFill, alpha = sphereAlpha)

            if (isThinking) {
                // Swirling golden-rose vortex arms inside sphere (matches THINKING concept)
                for (arm in 0 until SPIRAL_ARMS) {
                    val path = cache.spiralPaths[arm]
                    path.reset()
                    val armOffset = (arm.toFloat() / SPIRAL_ARMS) * TWO_PI
                    for (s in 0..SPIRAL_SEGMENTS) {
                        val u = s.toFloat() / SPIRAL_SEGMENTS
                        val dist = radius * (0.06f + u * 0.54f)
                        val theta = armOffset + u * 4.4f - t * 1.45f
                        val px = cx + cos(theta) * dist
                        val py = cy + sin(theta) * dist
                        if (s == 0) path.moveTo(px, py) else path.lineTo(px, py)
                    }
                    val armColor = if (arm % 2 == 0) OrbGold else OrbPink
                    drawPath(
                        path = path,
                        color = armColor.copy(alpha = 0.24f * sphereAlpha),
                        style = cache.spiralGlowStroke
                    )
                    drawPath(
                        path = path,
                        color = (if (arm % 2 == 0) OrbGoldLight else OrbPink).copy(alpha = 0.72f * sphereAlpha),
                        style = cache.spiralCoreStroke
                    )
                }
                drawCircle(brush = cache.thinkCoreBrush, radius = radius * 0.30f, center = Offset(cx, cy), alpha = sphereAlpha)

                // Layered golden-rose translucent wavy membranes
                drawPath(cache.membraneOuter, color = OrbGold.copy(alpha = 0.20f * sphereAlpha), style = cache.rimGlowWide)
                drawPath(cache.membraneInner, color = OrbPink.copy(alpha = 0.44f * sphereAlpha), style = cache.membraneThin)
                drawPath(cache.membraneMid, color = OrbPink.copy(alpha = 0.56f * sphereAlpha), style = cache.membraneStroke)
                drawPath(cache.membraneOuter, color = OrbGoldLight.copy(alpha = 0.74f * sphereAlpha), style = cache.membraneStroke)
            } else if (isSpeaking) {
                // Bright pulsing pearl-white/cyan core + inner concentric glass ripples + gold sheen
                val energy = (0.35f + smoothTts * 0.65f).coerceIn(0f, 1f)
                for (wIdx in 0 until 4) {
                    val phase = ((t * 0.55f) + wIdx / 4f) % 1f
                    val waveR = radius * (0.14f + phase * (0.43f + 0.08f * energy))
                    val waveAlpha = (1f - phase) * (0.28f + 0.38f * energy) * sphereAlpha
                    drawCircle(
                        color = (if (wIdx == 2) OrbGoldLight else OrbWhiteCyan).copy(alpha = waveAlpha),
                        radius = waveR,
                        center = Offset(cx, cy),
                        style = if (wIdx % 2 == 0) cache.rippleStroke else cache.rippleThinStroke
                    )
                }
                drawCircle(brush = cache.speakCoreBrush, radius = radius * (0.34f + smoothTts * 0.08f), center = Offset(cx, cy), alpha = sphereAlpha)

                // Layered pearl-cyan membranes with champagne-gold specular rim
                drawPath(cache.membraneOuter, color = OrbIceBlue.copy(alpha = 0.20f * sphereAlpha), style = cache.rimGlowWide)
                drawPath(cache.membraneInner, color = OrbGoldLight.copy(alpha = 0.42f * sphereAlpha), style = cache.membraneThin)
                drawPath(cache.membraneMid, brush = cache.speakGoldRimBrush, alpha = 0.65f * sphereAlpha, style = cache.membraneThin)
                drawPath(cache.membraneOuter, brush = cache.speakGoldRimBrush, alpha = 0.90f * sphereAlpha, style = cache.membraneStroke)
            } else {
                // IDLE: translucent cyan glass bubble with layered soap-bubble sheen & soft center glow
                drawCircle(brush = cache.idleInnerCore, radius = radius * 0.44f, center = Offset(cx, cy), alpha = sphereAlpha)
                drawPath(cache.membraneOuter, color = OrbCyan.copy(alpha = 0.22f * sphereAlpha), style = cache.rimGlowWide)
                drawPath(cache.membraneInner, color = OrbCyanLight.copy(alpha = 0.26f * sphereAlpha), style = cache.membraneThin)
                drawPath(cache.membraneMid, color = OrbCyan.copy(alpha = 0.48f * sphereAlpha), style = cache.membraneThin)
                drawPath(cache.membraneOuter, color = OrbCyanLight.copy(alpha = 0.72f * sphereAlpha), style = cache.membraneStroke)

                // Subtle top-left glass bubble specular crescent
                val sheenR = baseR * 0.80f
                drawArc(
                    color = OrbWhiteCyan.copy(alpha = 0.34f * sphereAlpha),
                    startAngle = 198f,
                    sweepAngle = 56f,
                    useCenter = false,
                    topLeft = Offset(cx - sheenR, cy - sheenR),
                    size = Size(sheenR * 2f, sheenR * 2f),
                    style = cache.sheenStroke
                )
            }

            // Drifting micro-particles inside the membrane (zero allocation)
            for (i in 0 until PARTICLE_COUNT) {
                val baseAngle = cache.particleAngle[i]
                val baseDist = cache.particleDist[i]
                val speed = cache.particleSpeed[i]
                val phase = cache.particlePhase[i]

                val angle: Float
                val distPx: Float
                val pColor: Color
                val pAlpha: Float

                if (isThinking) {
                    val swirlR = (0.12f + ((baseDist - 0.16f * t * speed) % 0.48f + 0.48f) % 0.48f)
                    angle = baseAngle + t * (1.2f + speed * 2.1f) + (1f - swirlR) * 2.5f
                    distPx = radius * swirlR * 1.15f
                    pColor = if (i % 2 == 0) OrbGoldLight else OrbPink
                    pAlpha = (0.45f + 0.40f * sin(t * 2.8f + phase)) * sphereAlpha
                } else if (isSpeaking) {
                    angle = baseAngle + t * speed * 0.65f
                    distPx = radius * (0.18f + baseDist * 0.54f + smoothTts * 0.06f * sin(t * 3.2f + phase))
                    pColor = if (i % 3 == 0) OrbGoldLight else OrbWhiteCyan
                    pAlpha = (0.34f + 0.42f * smoothTts + 0.16f * sin(t * 2.4f + phase)) * sphereAlpha
                } else {
                    angle = baseAngle + t * speed * 0.25f
                    val drift = sin(t * 0.85f + phase) * 0.055f
                    distPx = radius * (baseDist * 0.72f + drift).coerceIn(0.10f, 0.54f)
                    pColor = if (i % 3 == 0) OrbWhiteCyan else OrbCyanLight
                    pAlpha = (0.28f + 0.42f * (0.5f + 0.5f * sin(t * 1.15f + phase))) * sphereAlpha
                }

                drawCircle(
                    color = pColor.copy(alpha = pAlpha.coerceIn(0f, 0.94f)),
                    radius = radius * cache.particleRadiusFactor[i] * (if (isThinking) 1.25f else 1.0f),
                    center = Offset(cx + cos(angle) * distPx, cy + sin(angle) * distPx)
                )
            }
        }

        // 3. LISTENING: Horizontal 3D sinusoidal translucent wave ribbons (no background ring!)
        if (m > 0.02f) {
            val amp = (0.22f + smoothMic * 0.78f).coerceIn(0.20f, 1f)
            val halfSpan = radius * 0.94f
            val maxWaveH = radius * (0.18f + 0.30f * amp)

            // Horizontal axis beam
            drawLine(
                brush = cache.listenAxisBrush,
                start = Offset(cx - halfSpan, cy),
                end = Offset(cx + halfSpan, cy),
                strokeWidth = (1.6f * (radius / 66f)).coerceAtLeast(1f),
                alpha = 0.70f * m
            )

            // Three overlapping translucent sinusoidal ribbons with crisp glowing crests
            fillWaveRibbonPath(
                cache.waveFillTertiary, null,
                cx, cy, halfSpan, maxWaveH * 0.68f, 1.8f, -2.6f, 2.1f, t, -1f
            )
            fillWaveRibbonPath(
                cache.waveFillSecondary, cache.waveCrestSecondary,
                cx, cy, halfSpan, maxWaveH * 0.85f, 2.5f, 3.2f, 1.05f, t, -1f
            )
            fillWaveRibbonPath(
                cache.waveFillPrimary, cache.waveCrestPrimary,
                cx, cy, halfSpan, maxWaveH, 2.15f, -3.9f, 0f, t, 1f
            )

            drawPath(cache.waveFillTertiary, brush = cache.listenFillBrushB, alpha = 0.60f * m)
            drawPath(cache.waveFillSecondary, brush = cache.listenFillBrushB, alpha = 0.76f * m)
            drawPath(cache.waveFillPrimary, brush = cache.listenFillBrushA, alpha = 0.90f * m)

            drawPath(cache.waveCrestSecondary, color = OrbCyanLight.copy(alpha = 0.68f * m), style = cache.waveStrokeSec)
            drawPath(cache.waveCrestPrimary, color = OrbWhiteCyan.copy(alpha = 0.90f * m), style = cache.waveStrokeMain)

            // Reactive cyan micro-particle spray around the wave peaks
            for (i in 0 until PARTICLE_COUNT) {
                val u = (i + 0.5f) / PARTICLE_COUNT
                val x = cx - halfSpan * 0.82f + u * (halfSpan * 1.64f)
                val env = sin(u * PI.toFloat())
                val sign = if (i % 2 == 0) 1f else -1f
                val spread = maxWaveH * (0.48f + 0.88f * amp) * env
                val py = cy + sign * spread * (0.50f + 0.50f * sin(t * 3.6f + cache.particlePhase[i]))
                drawCircle(
                    color = (if (i % 3 == 0) OrbWhiteCyan else OrbCyanLight).copy(
                        alpha = (0.34f + 0.52f * amp) * m
                    ),
                    radius = radius * cache.particleRadiusFactor[i] * (0.85f + 0.75f * amp),
                    center = Offset(x, py)
                )
            }
        }
    }
}
