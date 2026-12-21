package com.example.ui.theme

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

val CosmicBgTop = Color(0xFF060911)
val CosmicBgMid = Color(0xFF091220)
val CosmicBgBottom = Color(0xFF0D1829)
val GlassPanelFill = Color(0xFF0D1624)
val ConsoleCenterBg = Color(0xFF0D1829)
val ConsoleEdgeBg = Color(0xFF050911)
val HudCyanBorder = Color(0xFF00E5FF)

private fun buildChamferPathPx(
    size: Size,
    topLeftPx: Float,
    topRightPx: Float,
    bottomRightPx: Float,
    bottomLeftPx: Float
): Path {
    val w = size.width
    val h = size.height
    val maxCut = minOf(w, h) * 0.35f
    val tl = topLeftPx.coerceIn(0f, maxCut)
    val tr = topRightPx.coerceIn(0f, maxCut)
    val br = bottomRightPx.coerceIn(0f, maxCut)
    val bl = bottomLeftPx.coerceIn(0f, maxCut)
    return Path().apply {
        moveTo(tl, 0f)
        lineTo(w - tr, 0f)
        if (tr > 0f) lineTo(w, tr)
        lineTo(w, h - br)
        if (br > 0f) lineTo(w - br, h)
        lineTo(bl, h)
        if (bl > 0f) lineTo(0f, h - bl)
        lineTo(0f, tl)
        close()
    }
}

private fun buildVisorPathPx(
    size: Size,
    chamferPx: Float,
    insetPx: Float = 0f,
    notchDepthPx: Float = 0f,
    notchHalfWidthRatio: Float = 0.27f
): Path {
    val w = size.width
    val h = size.height
    val innerW = (w - insetPx * 2f).coerceAtLeast(1f)
    val innerH = (h - insetPx * 2f).coerceAtLeast(1f)
    val c = chamferPx.coerceIn(0f, minOf(innerW, innerH) * 0.28f)
    val d = notchDepthPx.coerceIn(0f, innerH * 0.12f)
    val cx = w * 0.5f
    val maxHalfShelf = ((innerW * 0.5f) - c - d - 4f).coerceAtLeast(0f)
    val halfShelf = (innerW * notchHalfWidthRatio).coerceIn(0f, maxHalfShelf)

    val left = insetPx
    val top = insetPx
    val right = w - insetPx
    val bottom = h - insetPx

    return Path().apply {
        moveTo(left + c, top)
        if (d > 0.5f && halfShelf > 2f) {
            lineTo(cx - halfShelf - d, top)
            lineTo(cx - halfShelf, top + d)
            lineTo(cx + halfShelf, top + d)
            lineTo(cx + halfShelf + d, top)
        }
        lineTo(right - c, top)
        lineTo(right, top + c)
        lineTo(right, bottom - c)
        lineTo(right - c, bottom)
        lineTo(left + c, bottom)
        lineTo(left, bottom - c)
        lineTo(left, top + c)
        close()
    }
}

/**
 * Density-aware stepped HUD visor shape (45° chamfered corners + centered inward top shelf).
 */
@Composable
fun rememberVisorShape(
    chamfer: Dp = 14.dp,
    notchDepth: Dp = 7.dp
): Shape {
    val density = LocalDensity.current
    val chamferPx = with(density) { chamfer.toPx() }
    val notchPx = with(density) { notchDepth.toPx() }
    return remember(chamferPx, notchPx) {
        GenericShape { size, _ ->
            addPath(buildVisorPathPx(size, chamferPx = chamferPx, insetPx = 0f, notchDepthPx = notchPx))
        }
    }
}

/**
 * Density-aware chamfered rectangle shape for cyber-HUD panels.
 */
@Composable
fun rememberChamferShape(
    cutTopStart: Dp = 12.dp,
    cutTopEnd: Dp = 12.dp,
    cutBottomEnd: Dp = 12.dp,
    cutBottomStart: Dp = 12.dp
): Shape {
    val density = LocalDensity.current
    val tl = with(density) { cutTopStart.toPx() }
    val tr = with(density) { cutTopEnd.toPx() }
    val br = with(density) { cutBottomEnd.toPx() }
    val bl = with(density) { cutBottomStart.toPx() }
    return remember(tl, tr, br, bl) {
        GenericShape { size, _ ->
            addPath(buildChamferPathPx(size, tl, tr, br, bl))
        }
    }
}

/**
 * Zero-lag cosmic background:
 *  - Deep graphite-navy gradient (#060911 -> #0D1829)
 *  - Static dual-tone nebula behind the central sphere (cyan #00E5FF + warm amber #FFB300)
 *  - Deterministic micro star-dust layer (no blur filter, no animations)
 */
fun Modifier.hudCosmicBackground(): Modifier = this.drawBehind {
    drawRect(
        brush = Brush.verticalGradient(
            colors = listOf(CosmicBgTop, CosmicBgMid, CosmicBgBottom)
        )
    )

    // Left-upper cool cyan nebula plume behind the core sphere
    val cyanNebulaCenter = Offset(size.width * 0.36f, size.height * 0.255f)
    val cyanRadius = size.minDimension * 0.62f
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(
                CyanElectric.copy(alpha = 0.14f),
                Color(0xFF0A4961).copy(alpha = 0.08f),
                Color.Transparent
            ),
            center = cyanNebulaCenter,
            radius = cyanRadius
        ),
        radius = cyanRadius,
        center = cyanNebulaCenter
    )

    // Right-lower warm amber nebula plume behind the core sphere
    val amberNebulaCenter = Offset(size.width * 0.66f, size.height * 0.295f)
    val amberRadius = size.minDimension * 0.50f
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(
                GoldAmber.copy(alpha = 0.10f),
                Color(0xFF5A3B0E).copy(alpha = 0.045f),
                Color.Transparent
            ),
            center = amberNebulaCenter,
            radius = amberRadius
        ),
        radius = amberRadius,
        center = amberNebulaCenter
    )

    // Subtle deep bottom glow under the mic dock
    val bottomGlowCenter = Offset(size.width * 0.5f, size.height * 0.94f)
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(
                CyanElectric.copy(alpha = 0.065f),
                Color.Transparent
            ),
            center = bottomGlowCenter,
            radius = size.minDimension * 0.45f
        ),
        radius = size.minDimension * 0.45f,
        center = bottomGlowCenter
    )

    // Deterministic static micro star-dust (pure drawCircle, zero animation cost)
    val starCount = 72
    for (i in 0 until starCount) {
        val h1 = ((i * 73856093) xor (i * 19349663) xor 0x5A3C) and 0xFFFF
        val h2 = ((i * 83492791) xor (i * 297121507) xor 0x3F9B) and 0xFFFF
        val h3 = (i * 1103515245 + 12345) and 0xFF
        val x = (h1 / 65535f) * size.width
        val y = (h2 / 65535f) * size.height
        val isAccent = (i % 9 == 0)
        val isBright = (i % 17 == 0)
        val radius = when {
            isBright -> 1.35.dp.toPx()
            isAccent -> 1.05.dp.toPx()
            else -> 0.72.dp.toPx()
        }
        val alpha = (0.10f + (h3 / 255f) * (if (isBright) 0.34f else if (isAccent) 0.24f else 0.16f))
            .coerceAtMost(0.50f)
        val starColor = when {
            isAccent && i % 18 == 0 -> GoldAmber.copy(alpha = alpha)
            isAccent -> CyanElectric.copy(alpha = alpha)
            else -> TextPrimary.copy(alpha = alpha)
        }
        drawCircle(
            color = starColor,
            radius = radius,
            center = Offset(x, y)
        )
    }
}

/**
 * Lightweight tinted glass panel (NO backdrop blur):
 *  - semi-transparent dark navy fill (rgba(13, 22, 36, 0.78))
 *  - crisp 1.dp inner top specular highlight (rgba(255, 255, 255, 0.12))
 *  - subtle gradient 1.dp contour border
 */
fun Modifier.hudGlassPanel(
    cornerRadius: Dp = 10.dp,
    fillAlpha: Float = 0.78f,
    borderTopAlpha: Float = 0.34f,
    borderBottomAlpha: Float = 0.14f,
    topHighlightAlpha: Float = 0.12f
): Modifier = this.drawBehind {
    val r = cornerRadius.toPx()
    val cr = CornerRadius(r, r)

    // Tinted glass fill
    drawRoundRect(
        brush = Brush.verticalGradient(
            colors = listOf(
                GlassPanelFill.copy(alpha = (fillAlpha + 0.05f).coerceAtMost(0.95f)),
                Color(0xFF080E18).copy(alpha = fillAlpha)
            )
        ),
        cornerRadius = cr
    )

    // Top inner glass reflection
    val insetX = r * 0.65f
    val topY = 0.9.dp.toPx()
    drawLine(
        brush = Brush.horizontalGradient(
            colors = listOf(
                Color.Transparent,
                Color.White.copy(alpha = topHighlightAlpha),
                Color.Transparent
            )
        ),
        start = Offset(insetX, topY),
        end = Offset(size.width - insetX, topY),
        strokeWidth = 1.dp.toPx()
    )

    // Shimmering 1.dp gradient contour border
    drawRoundRect(
        brush = Brush.verticalGradient(
            colors = listOf(
                HudCyanBorder.copy(alpha = borderTopAlpha),
                HudCyanBorder.copy(alpha = (borderTopAlpha + borderBottomAlpha) * 0.45f),
                HudCyanBorder.copy(alpha = borderBottomAlpha)
            )
        ),
        cornerRadius = cr,
        style = Stroke(width = 1.dp.toPx())
    )
}

/**
 * Renders the main stepped cyber-HUD visor CONSOLE LOG frame (zero blur, 60 FPS):
 *  - semi-transparent dark tinted glass + concave radial vignette + inner side shadows
 *  - ultra-subtle coordinate grid
 *  - outer 45° chamfered contour (1.5.dp, #00E5FF @ 0.70f) with stepped top shelf (7.dp inward)
 *  - zero-lag layered glow (4.5.dp @ 0.14f, boosted to 0.22f on top shelf & 45° corners)
 *  - parallel inner contour (1.dp, #00E5FF @ 0.20f) inset 4.dp
 *  - trapezoidal side mounting brackets (~40% height) on left & right vertical edges
 */
fun Modifier.hudConsoleFrame(
    chamfer: Dp = 14.dp,
    notchDepth: Dp = 7.dp
): Modifier = this.drawWithContent {
    val outerInset = 1.dp.toPx()
    val c = chamfer.toPx()
    val d = notchDepth.toPx()
    val w = size.width
    val h = size.height
    val cx = w * 0.5f
    val innerW = (w - outerInset * 2f).coerceAtLeast(1f)
    val maxHalfShelf = ((innerW * 0.5f) - c - d - 4f).coerceAtLeast(0f)
    val halfShelf = (innerW * 0.27f).coerceIn(0f, maxHalfShelf)

    val outerPath = buildVisorPathPx(
        size = size,
        chamferPx = c,
        insetPx = outerInset,
        notchDepthPx = d,
        notchHalfWidthRatio = 0.27f
    )
    val innerInset = outerInset + 4.dp.toPx()
    val innerPath = buildVisorPathPx(
        size = size,
        chamferPx = (c - 1.5.dp.toPx()).coerceAtLeast(4.dp.toPx()),
        insetPx = innerInset,
        notchDepthPx = d,
        notchHalfWidthRatio = 0.265f
    )

    // 1. Tinted glass + concave radial vignette
    drawRect(
        brush = Brush.radialGradient(
            colors = listOf(
                ConsoleCenterBg.copy(alpha = 0.68f),
                ConsoleEdgeBg.copy(alpha = 0.91f)
            ),
            center = Offset(w * 0.5f, h * 0.44f),
            radius = maxOf(w, h) * 0.78f
        )
    )

    // 2. Subtle coordinate grid
    val stepPx = 28.dp.toPx()
    val gridColor = HudCyanBorder.copy(alpha = 0.036f)
    var x = stepPx
    while (x < w) {
        drawLine(gridColor, Offset(x, 0f), Offset(x, h), strokeWidth = 0.7.dp.toPx())
        x += stepPx
    }
    var y = stepPx
    while (y < h) {
        drawLine(gridColor, Offset(0f, y), Offset(w, y), strokeWidth = 0.7.dp.toPx())
        y += stepPx
    }

    // 3. Directional inner shadows for recessed screen depth
    val edgeDepthV = 22.dp.toPx().coerceAtMost(h * 0.18f)
    val edgeDepthH = 16.dp.toPx().coerceAtMost(w * 0.12f)
    drawRect(
        brush = Brush.verticalGradient(
            colors = listOf(ConsoleEdgeBg.copy(alpha = 0.56f), Color.Transparent),
            startY = 0f,
            endY = edgeDepthV
        )
    )
    drawRect(
        brush = Brush.verticalGradient(
            colors = listOf(Color.Transparent, ConsoleEdgeBg.copy(alpha = 0.56f)),
            startY = h - edgeDepthV,
            endY = h
        )
    )
    drawRect(
        brush = Brush.horizontalGradient(
            colors = listOf(ConsoleEdgeBg.copy(alpha = 0.42f), Color.Transparent),
            startX = 0f,
            endX = edgeDepthH
        )
    )
    drawRect(
        brush = Brush.horizontalGradient(
            colors = listOf(Color.Transparent, ConsoleEdgeBg.copy(alpha = 0.42f)),
            startX = w - edgeDepthH,
            endX = w
        )
    )

    // 4. Crisp foreground content (text stays razor-sharp)
    drawContent()

    // 5. Inner parallel contour (1.dp, rgba(0,229,255,0.20)) inset 4.dp from outer contour
    drawPath(
        path = innerPath,
        color = HudCyanBorder.copy(alpha = 0.20f),
        style = Stroke(width = 1.dp.toPx())
    )

    // 6. Zero-Lag Glow pass under main outer contour (4.5.dp @ 0.14f)
    drawPath(
        path = outerPath,
        color = HudCyanBorder.copy(alpha = 0.14f),
        style = Stroke(width = 4.5.dp.toPx())
    )

    // 7. Boosted glow (5.2.dp @ 0.22f) along top stepped shelf and four 45° chamfered corners
    val boostedGlowColor = HudCyanBorder.copy(alpha = 0.22f)
    val boostW = 5.2.dp.toPx()
    val topStepPath = Path().apply {
        moveTo(cx - halfShelf - d - 6.dp.toPx(), outerInset)
        lineTo(cx - halfShelf - d, outerInset)
        lineTo(cx - halfShelf, outerInset + d)
        lineTo(cx + halfShelf, outerInset + d)
        lineTo(cx + halfShelf + d, outerInset)
        lineTo(cx + halfShelf + d + 6.dp.toPx(), outerInset)
    }
    drawPath(topStepPath, color = boostedGlowColor, style = Stroke(width = boostW))
    // 45° corners boosted glow
    drawLine(boostedGlowColor, Offset(outerInset, outerInset + c), Offset(outerInset + c, outerInset), strokeWidth = boostW)
    drawLine(boostedGlowColor, Offset(w - outerInset - c, outerInset), Offset(w - outerInset, outerInset + c), strokeWidth = boostW)
    drawLine(boostedGlowColor, Offset(w - outerInset, h - outerInset - c), Offset(w - outerInset - c, h - outerInset), strokeWidth = boostW)
    drawLine(boostedGlowColor, Offset(outerInset + c, h - outerInset), Offset(outerInset, h - outerInset - c), strokeWidth = boostW)

    // 8. Main crisp outer visor contour (1.5.dp, #00E5FF @ 0.70f)
    drawPath(
        path = outerPath,
        color = HudCyanBorder.copy(alpha = 0.70f),
        style = Stroke(width = 1.5.dp.toPx())
    )

    // 9. Side mounting brackets (~40% height, centered vertically on left & right edges)
    val brkTop = h * 0.30f
    val brkBottom = h * 0.70f
    val brkDepth = 3.5.dp.toPx()
    val brkSlope = 9.dp.toPx().coerceAtMost((brkBottom - brkTop) * 0.16f)

    val leftBracket = Path().apply {
        moveTo(outerInset, brkTop)
        lineTo(outerInset + brkDepth, brkTop + brkSlope)
        lineTo(outerInset + brkDepth, brkBottom - brkSlope)
        lineTo(outerInset, brkBottom)
        close()
    }
    val rightBracket = Path().apply {
        moveTo(w - outerInset, brkTop)
        lineTo(w - outerInset - brkDepth, brkTop + brkSlope)
        lineTo(w - outerInset - brkDepth, brkBottom - brkSlope)
        lineTo(w - outerInset, brkBottom)
        close()
    }
    val brkFill = HudCyanBorder.copy(alpha = 0.11f)
    val brkGlow = HudCyanBorder.copy(alpha = 0.16f)
    val brkStroke = HudCyanBorder.copy(alpha = 0.68f)

    drawPath(leftBracket, color = brkFill)
    drawPath(rightBracket, color = brkFill)
    drawPath(leftBracket, color = brkGlow, style = Stroke(width = 3.6.dp.toPx()))
    drawPath(rightBracket, color = brkGlow, style = Stroke(width = 3.6.dp.toPx()))
    drawLine(brkStroke, Offset(outerInset + brkDepth, brkTop + brkSlope), Offset(outerInset + brkDepth, brkBottom - brkSlope), strokeWidth = 1.6.dp.toPx())
    drawLine(brkStroke, Offset(outerInset, brkTop), Offset(outerInset + brkDepth, brkTop + brkSlope), strokeWidth = 1.2.dp.toPx())
    drawLine(brkStroke, Offset(outerInset + brkDepth, brkBottom - brkSlope), Offset(outerInset, brkBottom), strokeWidth = 1.2.dp.toPx())
    drawLine(brkStroke, Offset(w - outerInset - brkDepth, brkTop + brkSlope), Offset(w - outerInset - brkDepth, brkBottom - brkSlope), strokeWidth = 1.6.dp.toPx())
    drawLine(brkStroke, Offset(w - outerInset, brkTop), Offset(w - outerInset - brkDepth, brkTop + brkSlope), strokeWidth = 1.2.dp.toPx())
    drawLine(brkStroke, Offset(w - outerInset - brkDepth, brkBottom - brkSlope), Offset(w - outerInset, brkBottom), strokeWidth = 1.2.dp.toPx())
}

/**
 * Chamfered cyan HUD glass border + zero-lag glow for the text input box,
 * repeating the 45° bottom bevel of the outer visor.
 */
fun Modifier.hudInputFrame(
    cutTopStart: Dp = 10.dp,
    cutTopEnd: Dp = 10.dp,
    cutBottomEnd: Dp = 10.dp,
    cutBottomStart: Dp = 10.dp,
    focused: Boolean = false
): Modifier = this.drawWithContent {
    val tl = cutTopStart.toPx()
    val tr = cutTopEnd.toPx()
    val br = cutBottomEnd.toPx()
    val bl = cutBottomStart.toPx()
    val path = buildChamferPathPx(size, tl, tr, br, bl)

    drawRect(
        brush = Brush.verticalGradient(
            colors = listOf(Color(0xFF0A1422).copy(alpha = 0.88f), Color(0xFF050A12).copy(alpha = 0.94f))
        )
    )
    // Subtle inner top glass highlight
    drawLine(
        brush = Brush.horizontalGradient(
            colors = listOf(
                Color.Transparent,
                Color.White.copy(alpha = if (focused) 0.16f else 0.10f),
                Color.Transparent
            )
        ),
        start = Offset(tl + 4.dp.toPx(), 1.dp.toPx()),
        end = Offset(size.width - tr - 4.dp.toPx(), 1.dp.toPx()),
        strokeWidth = 1.dp.toPx()
    )
    drawContent()
    // Zero-lag outer glow stroke
    drawPath(
        path = path,
        color = HudCyanBorder.copy(alpha = if (focused) 0.22f else 0.13f),
        style = Stroke(width = 4.dp.toPx())
    )
    // Crisp 1.dp chamfered HUD contour
    drawPath(
        path = path,
        color = HudCyanBorder.copy(alpha = if (focused) 0.82f else 0.40f),
        style = Stroke(width = (if (focused) 1.3.dp else 1.dp).toPx())
    )
    // Subtle bottom chamfer highlights locking visually to the outer visor base
    val accentColor = HudCyanBorder.copy(alpha = if (focused) 0.90f else 0.62f)
    val aw = 1.6.dp.toPx()
    drawLine(accentColor, Offset(0.5.dp.toPx(), size.height - bl), Offset(bl, size.height - 0.5.dp.toPx()), strokeWidth = aw)
    drawLine(accentColor, Offset(size.width - br, size.height - 0.5.dp.toPx()), Offset(size.width - 0.5.dp.toPx(), size.height - br), strokeWidth = aw)
}

/**
 * Tactile 3D button fill: vertical gradient, crisp 1.dp top specular highlight,
 * and dark bottom bevel (zero GPU blur).
 */
fun Modifier.hudTactileGradient(
    topColor: Color = Color(0xFF1A2B3F),
    bottomColor: Color = Color(0xFF0A121D),
    topHighlightAlpha: Float = 0.14f,
    bottomBevelAlpha: Float = 0.45f
): Modifier = this.drawBehind {
    drawRect(
        brush = Brush.verticalGradient(colors = listOf(topColor, bottomColor))
    )
    // Crisp top specular highlight
    val topY = 0.5.dp.toPx()
    drawLine(
        brush = Brush.horizontalGradient(
            colors = listOf(
                Color.White.copy(alpha = topHighlightAlpha * 0.35f),
                Color.White.copy(alpha = topHighlightAlpha),
                Color.White.copy(alpha = topHighlightAlpha * 0.35f)
            )
        ),
        start = Offset(0f, topY),
        end = Offset(size.width, topY),
        strokeWidth = 1.dp.toPx()
    )
    // Subtle dark bottom bevel
    val botY = size.height - 0.6.dp.toPx()
    drawLine(
        color = Color.Black.copy(alpha = bottomBevelAlpha),
        start = Offset(0f, botY),
        end = Offset(size.width, botY),
        strokeWidth = 1.2.dp.toPx()
    )
}

/**
 * Lightweight soft neon outer halo (layered strokes/radial gradient, NO BlurMaskFilter).
 */
fun Modifier.hudNeonGlow(
    glowColor: Color = HudCyanBorder,
    enabled: Boolean = true,
    cornerRadius: Dp = 10.dp
): Modifier = if (!enabled) this else this.drawBehind {
    val r = cornerRadius.toPx()
    drawRoundRect(
        color = glowColor.copy(alpha = 0.12f),
        topLeft = Offset(-3.dp.toPx(), -3.dp.toPx()),
        size = Size(size.width + 6.dp.toPx(), size.height + 6.dp.toPx()),
        cornerRadius = CornerRadius(r + 3.dp.toPx(), r + 3.dp.toPx())
    )
    drawRoundRect(
        color = glowColor.copy(alpha = 0.22f),
        topLeft = Offset(-1.2.dp.toPx(), -1.2.dp.toPx()),
        size = Size(size.width + 2.4.dp.toPx(), size.height + 2.4.dp.toPx()),
        cornerRadius = CornerRadius(r + 1.2.dp.toPx(), r + 1.2.dp.toPx())
    )
}

/**
 * Hardware-accelerated right-edge alpha fade mask for horizontal scrollers (equivalent to CSS mask-image).
 */
fun Modifier.hudRightEdgeFade(fadeWidth: Dp = 32.dp): Modifier = this
    .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
    .drawWithContent {
        drawContent()
        val fadePx = fadeWidth.toPx().coerceAtMost(size.width * 0.35f)
        drawRect(
            brush = Brush.horizontalGradient(
                colors = listOf(Color.Black, Color.Transparent),
                startX = size.width - fadePx,
                endX = size.width
            ),
            blendMode = BlendMode.DstIn
        )
    }

/**
 * Fast, hardware-accelerated press scale feedback (1.0 -> 0.97).
 */
fun Modifier.hudPressScale(interactionSource: InteractionSource): Modifier = composed {
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.97f else 1f,
        animationSpec = tween(durationMillis = 75),
        label = "hud_press_scale"
    )
    this.graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

/**
 * Thin horizontal divider line fading smoothly to transparent at both edges.
 */
@Composable
fun HudFadingDivider(
    modifier: Modifier = Modifier,
    color: Color = HudCyanBorder,
    alpha: Float = 0.28f
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(
                brush = Brush.horizontalGradient(
                    colors = listOf(
                        Color.Transparent,
                        color.copy(alpha = alpha),
                        color.copy(alpha = alpha * 1.15f),
                        color.copy(alpha = alpha),
                        Color.Transparent
                    )
                )
            )
    )
}
