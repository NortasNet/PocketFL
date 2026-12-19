package com.pocketfl.daw.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import com.pocketfl.daw.ui.theme.FlColors

@Composable
fun VerticalStereoMeter(
    peakL: Float,
    peakR: Float,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val gap = 2f
        val barW = ((size.width - gap) * 0.5f).coerceAtLeast(2f)

        fun drawBar(x: Float, level: Float) {
            val clamped = level.coerceIn(0f, 1.15f) / 1.15f
            drawRoundRect(
                color = FlColors.BgCanvas,
                topLeft = Offset(x, 0f),
                size = Size(barW, size.height),
                cornerRadius = CornerRadius(2f, 2f)
            )
            val fillH = size.height * clamped
            if (fillH <= 1f) return

            val segments = 14
            val segH = size.height / segments
            for (s in 0 until segments) {
                val frac = (s + 1).toFloat() / segments
                if (frac <= clamped + 0.04f) {
                    val color = when {
                        frac > 0.86f -> FlColors.Red
                        frac > 0.68f -> FlColors.Yellow
                        else -> FlColors.GreenLed
                    }
                    val topY = size.height - (s + 1) * segH
                    drawRect(
                        color = color,
                        topLeft = Offset(x + 0.5f, topY + 1f),
                        size = Size((barW - 1f).coerceAtLeast(1f), (segH - 1.5f).coerceAtLeast(1f))
                    )
                }
            }
        }

        drawBar(0f, peakL)
        drawBar(barW + gap, peakR)
    }
}

@Composable
fun HorizontalStereoMeter(
    peakL: Float,
    peakR: Float,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val gap = 2f
        val barH = ((size.height - gap) * 0.5f).coerceAtLeast(2f)

        fun drawBar(y: Float, level: Float) {
            val clamped = (level.coerceIn(0f, 1.1f) / 1.1f)
            drawRoundRect(
                color = FlColors.BgCanvas,
                topLeft = Offset(0f, y),
                size = Size(size.width, barH),
                cornerRadius = CornerRadius(2f, 2f)
            )
            val fillW = size.width * clamped
            if (fillW <= 1f) return
            val color = when {
                clamped > 0.88f -> FlColors.Red
                clamped > 0.70f -> FlColors.Yellow
                else -> FlColors.GreenLed
            }
            drawRoundRect(
                color = color,
                topLeft = Offset(0f, y),
                size = Size(fillW, barH),
                cornerRadius = CornerRadius(2f, 2f)
            )
        }

        drawBar(0f, peakL)
        drawBar(barH + gap, peakR)
    }
}
