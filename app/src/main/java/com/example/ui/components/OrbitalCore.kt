package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.ui.theme.CyanBright
import com.example.ui.theme.CyanElectric
import com.example.ui.theme.GoldAmber
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun OrbitalCore(
    isActive: Boolean,
    isListening: Boolean,
    modifier: Modifier = Modifier,
    size: Dp = 132.dp
) {
    val transition = rememberInfiniteTransition(label = "orbital_core")
    val spinDuration = when {
        isListening -> 3200
        isActive -> 4500
        else -> 14000
    }
    val rotation by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = spinDuration, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "rotation"
    )
    val pulse by transition.animateFloat(
        initialValue = 0.85f,
        targetValue = 1.08f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (isActive || isListening) 700 else 2200),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse"
    )

    Canvas(modifier = modifier.size(size)) {
        val center = Offset(this.size.width / 2f, this.size.height / 2f)
        val radius = this.size.minDimension / 2f

        // Ambient core glow
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    (if (isListening) GoldAmber else CyanElectric).copy(alpha = 0.34f * pulse),
                    CyanElectric.copy(alpha = 0.12f),
                    Color.Transparent
                ),
                center = center,
                radius = radius * 0.92f
            ),
            radius = radius * 0.92f,
            center = center
        )

        // Outer segmented cyan ring
        rotate(degrees = rotation, pivot = center) {
            val arcRadius = radius * 0.86f
            drawArc(
                color = CyanBright.copy(alpha = 0.75f),
                startAngle = 15f,
                sweepAngle = 125f,
                useCenter = false,
                topLeft = Offset(center.x - arcRadius, center.y - arcRadius),
                size = Size(arcRadius * 2f, arcRadius * 2f),
                style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
            )
            drawArc(
                color = CyanElectric.copy(alpha = 0.55f),
                startAngle = 195f,
                sweepAngle = 115f,
                useCenter = false,
                topLeft = Offset(center.x - arcRadius, center.y - arcRadius),
                size = Size(arcRadius * 2f, arcRadius * 2f),
                style = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round)
            )
        }

        // Inner circular lattice ring
        val innerCircleRadius = radius * 0.54f
        drawCircle(
            color = CyanElectric.copy(alpha = 0.4f),
            radius = innerCircleRadius,
            center = center,
            style = Stroke(width = 1.1.dp.toPx())
        )

        // Tilted gold orbital ellipse
        rotate(degrees = -14f + rotation * 0.15f, pivot = center) {
            val rx = radius * 0.92f
            val ry = radius * 0.28f
            drawOval(
                color = GoldAmber.copy(alpha = if (isListening) 0.95f else 0.75f),
                topLeft = Offset(center.x - rx, center.y - ry),
                size = Size(rx * 2f, ry * 2f),
                style = Stroke(width = 1.5.dp.toPx())
            )
        }

        // Tilted cyan counter-ellipse
        rotate(degrees = 26f - rotation * 0.2f, pivot = center) {
            val rx = radius * 0.78f
            val ry = radius * 0.24f
            drawOval(
                color = CyanElectric.copy(alpha = 0.45f),
                topLeft = Offset(center.x - rx, center.y - ry),
                size = Size(rx * 2f, ry * 2f),
                style = Stroke(width = 1.1.dp.toPx())
            )
        }

        // Geometric 8-point star lattice
        rotate(degrees = -rotation * 0.35f, pivot = center) {
            val pointsCount = 8
            val latticeRadius = radius * 0.50f * (0.94f + 0.06f * pulse)
            val vertices = List(pointsCount) { idx ->
                val angle = (2.0 * PI * idx / pointsCount)
                Offset(
                    x = center.x + (latticeRadius * cos(angle)).toFloat(),
                    y = center.y + (latticeRadius * sin(angle)).toFloat()
                )
            }

            val path = Path()
            for (i in vertices.indices) {
                val p1 = vertices[i]
                val p2 = vertices[(i + 3) % pointsCount]
                path.moveTo(p1.x, p1.y)
                path.lineTo(p2.x, p2.y)
                val pNext = vertices[(i + 1) % pointsCount]
                path.moveTo(p1.x, p1.y)
                path.lineTo(pNext.x, pNext.y)
            }
            drawPath(
                path = path,
                color = CyanElectric.copy(alpha = 0.65f),
                style = Stroke(width = 1.dp.toPx())
            )

            vertices.forEachIndexed { idx, pt ->
                drawCircle(
                    color = if (idx % 2 == 0) GoldAmber else CyanElectric,
                    radius = 2.4.dp.toPx(),
                    center = pt
                )
            }
        }
    }
}
