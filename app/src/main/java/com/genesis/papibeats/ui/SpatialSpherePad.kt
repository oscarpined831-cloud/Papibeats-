package com.genesis.papibeats.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.genesis.papibeats.ui.theme.PapibeatsColors
import java.util.Locale
import kotlin.math.hypot
import kotlin.math.roundToInt

/**
 * Hero Centerpiece 3D Spatial Sphere ("Método Tyler") wired directly by JNI
 * into the C++20 float64-accumulator IIR Biquad + Mid/Side Width + Auto-Gain core.
 *
 * Open, continuous dark-canvas stage with generous negative space,
 * zero heavy boxed borders, and vibrant multi-stop urban-pop gradients.
 */
@Composable
fun InteractiveSpatialSpherePad(
    sphereX: Float,
    sphereY: Float,
    lowDb: Float,
    highDb: Float,
    stereoWidth: Float,
    autoGainDb: Float,
    maxBoostDb: Float,
    isAudioActive: Boolean,
    speakerSimActive: Boolean,
    onCoordinatesChanged: (xNorm: Float, yNorm: Float) -> Unit,
    onReset: () -> Unit,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val orbDiameterDp = 74.dp

    val pulseTransition = rememberInfiniteTransition(label = "spherePulse")
    val pulseScale by pulseTransition.animateFloat(
        initialValue = 0.94f,
        targetValue = 1.07f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse"
    )

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .height(290.dp)
                .pointerInput(Unit) {
                    detectTapGestures(onDoubleTap = { onReset() })
                }
        ) {
            val padWidthPx = with(density) { maxWidth.toPx() }
            val padHeightPx = with(density) { maxHeight.toPx() }
            val orbRadiusPx = with(density) { (orbDiameterDp / 2).toPx() }
            val usableHalfW = (padWidthPx * 0.5f - orbRadiusPx - 20f).coerceAtLeast(1f)
            val usableHalfH = (padHeightPx * 0.5f - orbRadiusPx - 28f).coerceAtLeast(1f)

            Canvas(modifier = Modifier.fillMaxSize()) {
                val center = Offset(size.width / 2f, size.height / 2f)
                val orbCenter = Offset(
                    center.x + sphereX * usableHalfW,
                    center.y - sphereY * usableHalfH
                )
                val baseRingR = size.minDimension * 0.40f
                val activePulse = if (isAudioActive) pulseScale else 1.0f

                // Soft ambient aurora glow following the 3D sphere on the continuous #0D1520 canvas
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            PapibeatsColors.VibrantMagenta.copy(alpha = 0.24f),
                            PapibeatsColors.ElectricViolet.copy(alpha = 0.14f),
                            PapibeatsColors.NeonCyan.copy(alpha = 0.06f),
                            Color.Transparent
                        ),
                        center = orbCenter,
                        radius = size.minDimension * 0.52f * activePulse
                    ),
                    radius = size.minDimension * 0.52f * activePulse,
                    center = orbCenter
                )

                // Subtle outer orbital guide ring (clean, airy, zero harsh boxes)
                drawCircle(
                    brush = Brush.sweepGradient(
                        colors = listOf(
                            PapibeatsColors.NeonCyan.copy(alpha = 0.35f),
                            PapibeatsColors.VibrantMagenta.copy(alpha = 0.35f),
                            PapibeatsColors.ElectricViolet.copy(alpha = 0.35f),
                            PapibeatsColors.SolarYellow.copy(alpha = 0.35f),
                            PapibeatsColors.NeonCyan.copy(alpha = 0.35f)
                        ),
                        center = center
                    ),
                    radius = baseRingR,
                    center = center,
                    style = Stroke(width = 2.2f)
                )

                // Inner dashed precision orbit
                drawCircle(
                    color = PapibeatsColors.CrispWhite.copy(alpha = 0.14f),
                    radius = baseRingR * 0.56f,
                    center = center,
                    style = Stroke(
                        width = 1.5f,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 12f), 0f)
                    )
                )

                // Subtle center crosshair dots
                drawCircle(
                    color = PapibeatsColors.CrispWhite.copy(alpha = 0.35f),
                    radius = 4f,
                    center = center
                )

                // Energy vector tether from neutral center to active sphere position
                if (hypot(sphereX.toDouble(), sphereY.toDouble()) > 0.04) {
                    drawLine(
                        brush = Brush.linearGradient(
                            colors = listOf(
                                PapibeatsColors.NeonCyan,
                                PapibeatsColors.VibrantMagenta,
                                PapibeatsColors.SolarYellow
                            ),
                            start = center,
                            end = orbCenter
                        ),
                        start = center,
                        end = orbCenter,
                        strokeWidth = 4f
                    )
                }
            }

            // Minimal edge axis labels with generous breathing room
            Text(
                text = "AIRE · +${maxBoostDb.toInt()} dB",
                color = PapibeatsColors.NeonCyan,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 4.dp)
            )
            Text(
                text = "SUB-BASS · +${maxBoostDb.toInt()} dB",
                color = PapibeatsColors.VibrantMagenta,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 4.dp)
            )
            Text(
                text = "FOCO",
                color = PapibeatsColors.SubtleWhite,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.8.sp,
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = 6.dp)
            )
            Text(
                text = "WIDE 3D",
                color = PapibeatsColors.SubtleWhite,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.8.sp,
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 6.dp)
            )

            // Interactive 3D Gradient Sphere Orb
            val offsetX = (sphereX * usableHalfW).roundToInt()
            val offsetY = (-sphereY * usableHalfH).roundToInt()

            Box(
                modifier = Modifier
                    .size(orbDiameterDp)
                    .offset { IntOffset(offsetX, offsetY) }
                    .align(Alignment.Center)
                    .clip(CircleShape)
                    .background(
                        Brush.radialGradient(
                            colors = if (speakerSimActive) {
                                listOf(
                                    PapibeatsColors.CrispWhite,
                                    PapibeatsColors.SolarYellow,
                                    PapibeatsColors.VibrantMagenta,
                                    PapibeatsColors.ElectricViolet
                                )
                            } else {
                                listOf(
                                    PapibeatsColors.CrispWhite,
                                    PapibeatsColors.NeonCyan,
                                    PapibeatsColors.VibrantMagenta,
                                    PapibeatsColors.ElectricViolet
                                )
                            },
                            center = Offset(28f, 24f),
                            radius = 125f
                        )
                    )
                    .border(
                        width = 2.5.dp,
                        brush = PapibeatsColors.SphereRimGradient,
                        shape = CircleShape
                    )
                    .pointerInput(usableHalfW, usableHalfH) {
                        detectDragGestures { change, dragAmount ->
                            change.consume()
                            val nextX = (sphereX + dragAmount.x / usableHalfW).coerceIn(-1f, 1f)
                            val nextY = (sphereY - dragAmount.y / usableHalfH).coerceIn(-1f, 1f)
                            onCoordinatesChanged(nextX, nextY)
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "⚡",
                    fontSize = 24.sp
                )
            }
        }

        Spacer(Modifier.height(10.dp))

        // Clean airy floating pills showing live float64 IIR + M/S + Auto-Gain state
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically
        ) {
            SphereStatPill(
                label = "85Hz",
                value = String.format(Locale.US, "%+.1f dB", lowDb),
                accent = PapibeatsColors.VibrantMagenta
            )
            SphereStatPill(
                label = "8.5kHz",
                value = String.format(Locale.US, "%+.1f dB", highDb),
                accent = PapibeatsColors.NeonCyan
            )
            SphereStatPill(
                label = "M/S",
                value = String.format(Locale.US, "%.2fx", stereoWidth),
                accent = PapibeatsColors.ElectricViolet
            )
            SphereStatPill(
                label = "Guard",
                value = String.format(Locale.US, "%+.1f dB", autoGainDb),
                accent = PapibeatsColors.SolarYellow
            )
        }
    }
}

@Composable
private fun SphereStatPill(label: String, value: String, accent: Color) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(PapibeatsColors.TranslucentSurface)
            .border(1.dp, accent.copy(alpha = 0.45f), RoundedCornerShape(50))
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "$label ",
            color = accent,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = value,
            color = PapibeatsColors.CrispWhite,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}
