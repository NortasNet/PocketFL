package com.pocketfl.daw.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pocketfl.daw.ui.theme.FlColors

@Composable
fun MasterScopeSpectrumWidget(
    scope: FloatArray,
    spectrum: FloatArray,
    isRecordingMic: Boolean,
    micInputLevel: Float,
    modifier: Modifier = Modifier
) {
    Canvas(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(Color(0xFF0E1217))
            .border(1.dp, if (isRecordingMic) FlColors.Red else FlColors.Border, RoundedCornerShape(6.dp))
    ) {
        val midY = size.height * 0.5f
        drawLine(Color(0xFF1E2630), Offset(0f, midY), Offset(size.width, midY), 1f)

        if (isRecordingMic) {
            // Live Red Mic VU Bar + Glow
            val w = size.width * micInputLevel.coerceIn(0f, 1f)
            drawRect(
                brush = Brush.horizontalGradient(listOf(FlColors.Orange, FlColors.Red)),
                topLeft = Offset(0f, size.height * 0.2f),
                size = Size(w, size.height * 0.6f)
            )
            return@Canvas
        }

        // Background subtle spectrum bars
        if (spectrum.isNotEmpty()) {
            val barW = size.width / spectrum.size.toFloat()
            spectrum.forEachIndexed { idx, v ->
                val h = size.height * v.coerceIn(0f, 1f) * 0.85f
                if (h > 1f) {
                    drawRect(
                        color = FlColors.Orange.copy(alpha = 0.28f),
                        topLeft = Offset(idx * barW, size.height - h),
                        size = Size((barW - 1f).coerceAtLeast(1f), h)
                    )
                }
            }
        }

        // Live glowing oscilloscope trace
        if (scope.size >= 2) {
            val path = Path()
            val stepX = size.width / (scope.size - 1).toFloat()
            scope.forEachIndexed { idx, s ->
                val x = idx * stepX
                val y = (midY - s.coerceIn(-1f, 1f) * (size.height * 0.44f)).coerceIn(2f, size.height - 2f)
                if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            drawPath(
                path = path,
                color = FlColors.GreenLed,
                style = Stroke(width = 2f, cap = StrokeCap.Round)
            )
        }
    }
}

data class AutomationTargetOption(
    val paramId: Int,
    val label: String,
    val min: Float,
    val max: Float
)

@Composable
fun AutomationCurveEditor(
    channelName: String,
    stepCount: Int,
    targets: List<AutomationTargetOption>,
    selectedTarget: AutomationTargetOption,
    values: List<Float>,
    onSelectTarget: (AutomationTargetOption) -> Unit,
    onSetStepValue: (stepIndex: Int, rawValue: Float) -> Unit,
    onClearLane: () -> Unit,
    modifier: Modifier = Modifier
) {
    val curTarget by rememberUpdatedState(selectedTarget)
    val curCb by rememberUpdatedState(onSetStepValue)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(6.dp))
            .background(Color(0xFF131820))
            .border(1.dp, FlColors.Purple.copy(alpha = 0.7f), RoundedCornerShape(6.dp))
            .padding(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("AUTO: $channelName", color = FlColors.Purple, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold)
                targets.forEach { opt ->
                    val active = opt.paramId == selectedTarget.paramId
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(if (active) FlColors.Purple else FlColors.BgElevated)
                            .clickable { onSelectTarget(opt) }
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = opt.label,
                            color = if (active) Color.White else FlColors.TextSecondary,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(4.dp))
                    .background(FlColors.Red.copy(alpha = 0.25f))
                    .clickable(onClick = onClearLane)
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            ) {
                Text("Clear", color = FlColors.Red, fontSize = 9.sp, fontWeight = FontWeight.Bold)
            }
        }

        Spacer(Modifier.height(5.dp))

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(66.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(Color(0xFF0C1016))
                .pointerInput(stepCount) {
                    detectTapGestures { pos ->
                        val step = ((pos.x / size.width) * stepCount).toInt().coerceIn(0, stepCount - 1)
                        val normY = (1f - pos.y / size.height).coerceIn(0f, 1f)
                        val raw = curTarget.min + normY * (curTarget.max - curTarget.min)
                        curCb(step, raw)
                    }
                }
                .pointerInput(stepCount) {
                    detectDragGestures { change, _ ->
                        change.consume()
                        val step = ((change.position.x / size.width) * stepCount).toInt().coerceIn(0, stepCount - 1)
                        val normY = (1f - change.position.y / size.height).coerceIn(0f, 1f)
                        val raw = curTarget.min + normY * (curTarget.max - curTarget.min)
                        curCb(step, raw)
                    }
                }
        ) {
            val stepW = size.width / stepCount.toFloat()
            for (s in 0 until stepCount) {
                val x = s * stepW
                drawLine(
                    color = if (s % 4 == 0) FlColors.Border else FlColors.BorderSubtle.copy(alpha = 0.45f),
                    start = Offset(x, 0f),
                    end = Offset(x, size.height),
                    strokeWidth = if (s % 4 == 0) 1.5f else 0.7f
                )
            }

            if (values.size == stepCount) {
                val fillPath = Path()
                val linePath = Path()
                val range = (selectedTarget.max - selectedTarget.min).coerceAtLeast(1e-5f)
                values.forEachIndexed { idx, raw ->
                    val norm = ((raw - selectedTarget.min) / range).coerceIn(0f, 1f)
                    val x = idx * stepW + stepW * 0.5f
                    val y = size.height * (1f - norm)
                    if (idx == 0) {
                        linePath.moveTo(x, y)
                        fillPath.moveTo(x, size.height)
                        fillPath.lineTo(x, y)
                    } else {
                        linePath.lineTo(x, y)
                        fillPath.lineTo(x, y)
                    }
                    drawCircle(FlColors.Cyan, radius = 4f, center = Offset(x, y))
                }
                fillPath.lineTo((stepCount - 1) * stepW + stepW * 0.5f, size.height)
                fillPath.close()

                drawPath(
                    path = fillPath,
                    brush = Brush.verticalGradient(listOf(FlColors.Purple.copy(alpha = 0.42f), Color.Transparent))
                )
                drawPath(
                    path = linePath,
                    color = FlColors.Purple,
                    style = Stroke(width = 2.5f, cap = StrokeCap.Round)
                )
            }
        }
    }
}
