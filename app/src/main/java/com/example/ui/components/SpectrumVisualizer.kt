package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.model.SpectrumFrame
import com.example.model.VisualizerStyle
import com.example.ui.theme.LocalNeonAccents
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * High-fluidity 60fps real-time audio spectrum visualizer reacting to decoded PCM FFT data
 * and sub-bass beat energy. Tap anywhere on the visualizer to switch visual modes.
 */
@Composable
fun RealTimeSpectrumVisualizer(
    spectrum: SpectrumFrame,
    isPlaying: Boolean,
    style: VisualizerStyle,
    onCycleStyle: () -> Unit,
    modifier: Modifier = Modifier
) {
    val accents = LocalNeonAccents.current
    val primary = accents.glowPrimary
    val secondary = accents.glowSecondary
    val tertiary = accents.glowTertiary

    // Subtle idle breathing phase when paused so the canvas stays alive and refined
    var idlePhase by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(isPlaying) {
        while (!isPlaying) {
            idlePhase = (idlePhase + 0.045f) % (2f * PI.toFloat())
            delay(32L)
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(108.dp)
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onCycleStyle)
            .testTag("spectrum_visualizer")
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            if (w <= 0f || h <= 0f) return@Canvas

            val bars = spectrum.bars
            val peaks = spectrum.peaks
            val barCount = bars.size.coerceAtLeast(1)

            // Ambient beat-reactive background glow
            val glowAlpha = if (isPlaying) (0.10f + spectrum.beatIntensity * 0.18f) else 0.06f
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color.Transparent,
                        primary.copy(alpha = glowAlpha)
                    )
                )
            )

            when (style) {
                VisualizerStyle.NEON_BARS -> {
                    val horizontalPadding = 10.dp.toPx()
                    val usableW = w - horizontalPadding * 2
                    val slotW = usableW / barCount
                    val barW = (slotW * 0.64f).coerceAtLeast(2.dp.toPx())
                    val maxBarH = h - 16.dp.toPx()
                    val baselineY = h - 6.dp.toPx()

                    val barBrush = Brush.verticalGradient(
                        colors = listOf(secondary, primary, tertiary.copy(alpha = 0.7f)),
                        startY = 4.dp.toPx(),
                        endY = baselineY
                    )

                    for (i in 0 until barCount) {
                        val amp = if (isPlaying && spectrum.isActive) {
                            bars[i].coerceIn(0.03f, 1f)
                        } else {
                            (0.06f + 0.04f * sin(idlePhase + i * 0.28f)).coerceIn(0.03f, 0.15f)
                        }
                        val barH = (amp * maxBarH).coerceAtLeast(3.dp.toPx())
                        val x = horizontalPadding + i * slotW + (slotW - barW) / 2f
                        val topY = baselineY - barH

                        // Soft neon bloom behind each active bar
                        if (isPlaying && amp > 0.2f) {
                            drawRoundRect(
                                color = primary.copy(alpha = 0.22f * amp),
                                topLeft = Offset(x - 2.dp.toPx(), topY - 2.dp.toPx()),
                                size = Size(barW + 4.dp.toPx(), barH + 4.dp.toPx()),
                                cornerRadius = CornerRadius(barW, barW)
                            )
                        }

                        drawRoundRect(
                            brush = barBrush,
                            topLeft = Offset(x, topY),
                            size = Size(barW, barH),
                            cornerRadius = CornerRadius(barW / 2f, barW / 2f)
                        )

                        // Floating peak-hold cap
                        if (isPlaying && spectrum.isActive) {
                            val peakVal = peaks[i].coerceIn(amp, 1f)
                            val peakY = baselineY - (peakVal * maxBarH) - 3.dp.toPx()
                            drawRoundRect(
                                color = secondary.copy(alpha = 0.92f),
                                topLeft = Offset(x, peakY.coerceAtLeast(3.dp.toPx())),
                                size = Size(barW, 2.5.dp.toPx()),
                                cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx())
                            )
                        }
                    }
                }

                VisualizerStyle.MIRROR_WAVE -> {
                    val centerY = h * 0.52f
                    val horizontalPadding = 12.dp.toPx()
                    val usableW = w - horizontalPadding * 2
                    val slotW = usableW / barCount
                    val barW = (slotW * 0.58f).coerceAtLeast(2.dp.toPx())
                    val halfMaxH = (h * 0.42f)

                    // Center neon axis
                    drawLine(
                        color = primary.copy(alpha = 0.35f),
                        start = Offset(horizontalPadding, centerY),
                        end = Offset(w - horizontalPadding, centerY),
                        strokeWidth = 1.dp.toPx()
                    )

                    val mirrorBrush = Brush.horizontalGradient(
                        colors = listOf(tertiary, primary, secondary, primary, tertiary)
                    )

                    for (i in 0 until barCount) {
                        val amp = if (isPlaying && spectrum.isActive) {
                            bars[i].coerceIn(0.04f, 1f)
                        } else {
                            (0.08f + 0.05f * sin(idlePhase + i * 0.35f)).coerceIn(0.04f, 0.2f)
                        }
                        val segH = (amp * halfMaxH).coerceAtLeast(2.dp.toPx())
                        val x = horizontalPadding + i * slotW + (slotW - barW) / 2f

                        // Upper & lower mirrored neon bars
                        drawRoundRect(
                            brush = mirrorBrush,
                            topLeft = Offset(x, centerY - segH),
                            size = Size(barW, segH * 2f),
                            cornerRadius = CornerRadius(barW / 2f, barW / 2f)
                        )
                    }
                }

                VisualizerStyle.RADIAL_PULSE -> {
                    val center = Offset(w / 2f, h / 2f)
                    val baseRadius = (minOf(w, h) * 0.24f) + spectrum.beatIntensity * 8.dp.toPx()
                    val maxExtend = minOf(w, h) * 0.24f

                    // Glowing core circle
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                primary.copy(alpha = 0.35f + spectrum.beatIntensity * 0.3f),
                                Color.Transparent
                            ),
                            center = center,
                            radius = baseRadius * 2.1f
                        ),
                        center = center,
                        radius = baseRadius * 2.1f
                    )

                    // Smooth closed neon frequency ring
                    val ringPath = Path()
                    for (i in 0 until barCount) {
                        val angle = (2.0 * PI * i / barCount).toFloat()
                        val amp = if (isPlaying && spectrum.isActive) {
                            bars[i].coerceIn(0.05f, 1f)
                        } else {
                            (0.10f + 0.06f * sin(idlePhase + i * 0.4f))
                        }
                        val r = baseRadius + amp * maxExtend
                        val px = center.x + r * cos(angle)
                        val py = center.y + r * sin(angle)
                        if (i == 0) ringPath.moveTo(px, py) else ringPath.lineTo(px, py)

                        // Radial neon spokes
                        val innerX = center.x + (baseRadius * 0.85f) * cos(angle)
                        val innerY = center.y + (baseRadius * 0.85f) * sin(angle)
                        drawLine(
                            color = secondary.copy(alpha = 0.4f + amp * 0.6f),
                            start = Offset(innerX, innerY),
                            end = Offset(px, py),
                            strokeWidth = 2.dp.toPx(),
                            cap = StrokeCap.Round
                        )
                    }
                    ringPath.close()
                    drawPath(
                        path = ringPath,
                        brush = Brush.sweepGradient(
                            colors = listOf(primary, secondary, tertiary, primary),
                            center = center
                        ),
                        style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round)
                    )
                }
            }
        }

        // Subtle mode pill at top-right
        Surface(
            shape = RoundedCornerShape(50),
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(8.dp)
        ) {
            Text(
                text = style.labelPt.uppercase(),
                style = MaterialTheme.typography.labelSmall,
                color = primary,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
            )
        }
    }
}
