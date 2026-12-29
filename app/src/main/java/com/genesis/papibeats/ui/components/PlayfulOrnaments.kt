package com.genesis.papibeats.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import com.genesis.papibeats.ui.theme.PapibeatsColors
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Playful urban-pop smiling flower ornament drawn via Jetpack Compose Canvas
 * with vibrant alternating petals and crisp black outlines.
 * Designed to tuck softly into corners/edges without obstructing interaction.
 */
@Composable
fun SmilingFlowerOrnament(
    modifier: Modifier = Modifier,
    rotationDegrees: Float = 0f,
    petalCount: Int = 8,
    alpha: Float = 0.88f
) {
    val petalPalette = listOf(
        PapibeatsColors.VibrantMagenta,
        PapibeatsColors.NeonCyan,
        PapibeatsColors.SolarYellow,
        PapibeatsColors.ElectricViolet
    )

    Canvas(modifier = modifier) {
        val cx = size.width / 2f
        val cy = size.height / 2f
        val radius = size.minDimension * 0.44f
        val petalDist = radius * 0.62f
        val petalRadius = radius * 0.37f
        val faceRadius = radius * 0.46f
        val outlineWidth = (size.minDimension * 0.036f).coerceIn(2f, 5.5f)
        val inkBlack = Color.Black.copy(alpha = alpha)

        rotate(degrees = rotationDegrees, pivot = Offset(cx, cy)) {
            // Draw petals with crisp black outlines
            for (i in 0 until petalCount) {
                val angleRad = (2.0 * PI * i / petalCount) - PI / 2.0
                val px = cx + (cos(angleRad) * petalDist).toFloat()
                val py = cy + (sin(angleRad) * petalDist).toFloat()
                val petalColor = petalPalette[i % petalPalette.size].copy(alpha = alpha)

                drawCircle(
                    color = petalColor,
                    radius = petalRadius,
                    center = Offset(px, py)
                )
                drawCircle(
                    color = inkBlack,
                    radius = petalRadius,
                    center = Offset(px, py),
                    style = Stroke(width = outlineWidth)
                )
            }

            // Smiling center face in Solar Yellow with crisp black outline
            drawCircle(
                color = PapibeatsColors.SolarYellow.copy(alpha = alpha),
                radius = faceRadius,
                center = Offset(cx, cy)
            )
            drawCircle(
                color = inkBlack,
                radius = faceRadius,
                center = Offset(cx, cy),
                style = Stroke(width = outlineWidth)
            )

            // Playful rosy cheeks
            val cheekOffsetX = faceRadius * 0.48f
            val cheekOffsetY = faceRadius * 0.14f
            val cheekR = faceRadius * 0.14f
            drawCircle(
                color = PapibeatsColors.VibrantMagenta.copy(alpha = alpha * 0.85f),
                radius = cheekR,
                center = Offset(cx - cheekOffsetX, cy + cheekOffsetY)
            )
            drawCircle(
                color = PapibeatsColors.VibrantMagenta.copy(alpha = alpha * 0.85f),
                radius = cheekR,
                center = Offset(cx + cheekOffsetX, cy + cheekOffsetY)
            )

            // Crisp happy eyes
            val eyeX = faceRadius * 0.30f
            val eyeY = -faceRadius * 0.18f
            val eyeR = faceRadius * 0.12f
            drawCircle(color = inkBlack, radius = eyeR, center = Offset(cx - eyeX, cy + eyeY))
            drawCircle(color = inkBlack, radius = eyeR, center = Offset(cx + eyeX, cy + eyeY))

            // Tiny white eye sparkles
            drawCircle(
                color = PapibeatsColors.CrispWhite.copy(alpha = alpha),
                radius = eyeR * 0.38f,
                center = Offset(cx - eyeX + eyeR * 0.25f, cy + eyeY - eyeR * 0.25f)
            )
            drawCircle(
                color = PapibeatsColors.CrispWhite.copy(alpha = alpha),
                radius = eyeR * 0.38f,
                center = Offset(cx + eyeX + eyeR * 0.25f, cy + eyeY - eyeR * 0.25f)
            )

            // Happy curved smile arc
            val smileWidth = faceRadius * 0.92f
            val smileHeight = faceRadius * 0.72f
            drawArc(
                color = inkBlack,
                startAngle = 22f,
                sweepAngle = 136f,
                useCenter = false,
                topLeft = Offset(cx - smileWidth / 2f, cy - smileHeight * 0.22f),
                size = Size(smileWidth, smileHeight),
                style = Stroke(width = outlineWidth * 0.92f, cap = StrokeCap.Round)
            )
        }
    }
}
