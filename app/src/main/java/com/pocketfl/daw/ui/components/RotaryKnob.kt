package com.pocketfl.daw.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pocketfl.daw.ui.theme.FlColors
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
fun RotaryKnob(
    value: Float,
    min: Float,
    max: Float,
    defaultValue: Float = (min + max) * 0.5f,
    label: String = "",
    valueText: String? = null,
    accentColor: Color = FlColors.Orange,
    size: Dp = 44.dp,
    bipolar: Boolean = false,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val currentVal by rememberUpdatedState(value)
    val currentCb by rememberUpdatedState(onValueChange)
    val normalized = ((value - min) / (max - min).coerceAtLeast(1e-5f)).coerceIn(0f, 1f)

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier.widthIn(min = size)
    ) {
        Canvas(
            modifier = Modifier
                .size(size)
                .pointerInput(min, max, defaultValue) {
                    detectTapGestures(onDoubleTap = { currentCb(defaultValue) })
                }
                .pointerInput(min, max) {
                    detectVerticalDragGestures { change, dragAmount ->
                        change.consume()
                        val deltaNorm = -dragAmount / 180f
                        val curNorm = ((currentVal - min) / (max - min).coerceAtLeast(1e-5f)).coerceIn(0f, 1f)
                        val nextNorm = (curNorm + deltaNorm).coerceIn(0f, 1f)
                        currentCb(min + nextNorm * (max - min))
                    }
                }
        ) {
            val strokeW = this.size.minDimension * 0.11f
            val pad = strokeW * 0.8f
            val arcSize = Size(this.size.width - pad * 2, this.size.height - pad * 2)
            val topLeft = Offset(pad, pad)

            // Track arc (135 deg -> +270 deg)
            drawArc(
                color = FlColors.Border,
                startAngle = 135f,
                sweepAngle = 270f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokeW, cap = StrokeCap.Round)
            )

            // Active value arc
            if (bipolar) {
                val centerAngle = 270f
                val sweep = (normalized - 0.5f) * 270f
                drawArc(
                    color = accentColor,
                    startAngle = centerAngle,
                    sweepAngle = sweep,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokeW, cap = StrokeCap.Round)
                )
            } else {
                drawArc(
                    color = accentColor,
                    startAngle = 135f,
                    sweepAngle = normalized * 270f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokeW, cap = StrokeCap.Round)
                )
            }

            // Inner metallic knob cap
            val radius = (this.size.minDimension * 0.34f)
            drawCircle(
                color = FlColors.BgElevated,
                radius = radius,
                center = center
            )
            drawCircle(
                color = FlColors.Border,
                radius = radius,
                center = center,
                style = Stroke(width = 1.5f)
            )

            // Indicator pointer line
            val angleRad = (135.0 + normalized * 270.0) * PI / 180.0
            val innerPt = Offset(
                center.x + (cos(angleRad) * radius * 0.25).toFloat(),
                center.y + (sin(angleRad) * radius * 0.25).toFloat()
            )
            val outerPt = Offset(
                center.x + (cos(angleRad) * radius * 0.86).toFloat(),
                center.y + (sin(angleRad) * radius * 0.86).toFloat()
            )
            drawLine(
                color = Color.White,
                start = innerPt,
                end = outerPt,
                strokeWidth = (strokeW * 0.65f).coerceAtLeast(2f),
                cap = StrokeCap.Round
            )
        }

        if (label.isNotEmpty()) {
            Spacer(Modifier.height(2.dp))
            Text(
                text = label,
                color = FlColors.TextSecondary,
                fontSize = 10.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (valueText != null) {
            Text(
                text = valueText,
                color = FlColors.TextPrimary,
                fontSize = 9.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1
            )
        }
    }
}

fun formatParamValue(value: Float, unit: String, isStepped: Boolean, stepLabels: List<String> = emptyList()): String {
    if (stepLabels.isNotEmpty()) {
        val idx = value.roundToInt().coerceIn(0, stepLabels.lastIndex)
        return stepLabels[idx]
    }
    if (isStepped) {
        return "${value.roundToInt()}$unit"
    }
    return when (unit) {
        "%" -> "${(value * 100f).roundToInt()}%"
        "Hz" -> if (value >= 1000f) String.format("%.1fk", value / 1000f) else "${value.roundToInt()}Hz"
        "dB" -> String.format("%+.1fdB", value)
        "ms" -> "${value.roundToInt()}ms"
        "s" -> if (value < 0.1f) "${(value * 1000f).roundToInt()}ms" else String.format("%.2fs", value)
        else -> String.format("%.2f%s", value, unit)
    }
}
