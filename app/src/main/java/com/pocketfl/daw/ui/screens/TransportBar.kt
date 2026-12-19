package com.pocketfl.daw.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Piano
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pocketfl.daw.model.DawConstants
import com.pocketfl.daw.model.DawTab
import com.pocketfl.daw.ui.components.HorizontalStereoMeter
import com.pocketfl.daw.ui.components.MasterScopeSpectrumWidget
import com.pocketfl.daw.ui.theme.FlColors
import com.pocketfl.daw.viewmodel.DawUiState
import kotlin.math.roundToInt

@Composable
fun TransportBar(
    state: DawUiState,
    onTogglePlay: () -> Unit,
    onStop: () -> Unit,
    onToggleMicRecord: () -> Unit,
    onSetSongMode: (Boolean) -> Unit,
    onSetBpm: (Float) -> Unit,
    onToggleMetronome: () -> Unit,
    onSelectPattern: (Int) -> Unit,
    onAddPattern: () -> Unit,
    onSelectTab: (DawTab) -> Unit,
    onToggleKeyboard: () -> Unit,
    onOpenProjectDialog: () -> Unit
) {
    val curBpm by rememberUpdatedState(state.project.bpm)
    var lastTapMs by remember { mutableLongStateOf(0L) }
    var showPatternMenu by remember { mutableStateOf(false) }

    val totalTicks = state.telemetry.playheadTick.toInt().coerceAtLeast(0)
    val barNum = (totalTicks / DawConstants.TICKS_PER_BAR) + 1
    val beatNum = ((totalTicks % DawConstants.TICKS_PER_BAR) / DawConstants.PPQ) + 1
    val stepSub = ((totalTicks % DawConstants.PPQ) / DawConstants.TICKS_PER_STEP) + 1

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Brush.verticalGradient(listOf(Color(0xFF232B36), FlColors.BgPanelHeader)))
            .border(1.dp, FlColors.BorderSubtle)
    ) {
        // Row 1: Transport, PAT/SONG, BPM, Metronome, Pattern Selector, Master Meter, Menu
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // Project Menu button
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(FlColors.BgElevated)
                    .border(1.dp, FlColors.Border, RoundedCornerShape(6.dp))
                    .clickable(onClick = onOpenProjectDialog),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Default.Menu, contentDescription = "Menu", tint = FlColors.Orange, modifier = Modifier.size(18.dp))
            }

            // PAT / SONG switch
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(FlColors.BgCanvas)
                    .border(1.dp, FlColors.Border, RoundedCornerShape(6.dp))
                    .padding(2.dp)
            ) {
                ModeToggleChip("PAT", !state.isSongMode, FlColors.Orange) { onSetSongMode(false) }
                ModeToggleChip("SONG", state.isSongMode, FlColors.GreenLed) { onSetSongMode(true) }
            }

            // Play / Pause
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(if (state.isPlaying) FlColors.GreenLed else FlColors.BgElevated)
                    .border(1.dp, if (state.isPlaying) FlColors.GreenLed else FlColors.Border, RoundedCornerShape(6.dp))
                    .clickable(onClick = onTogglePlay),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (state.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                    contentDescription = "Play",
                    tint = if (state.isPlaying) Color(0xFF101318) else FlColors.TextPrimary,
                    modifier = Modifier.size(20.dp)
                )
            }

            // Stop
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(FlColors.BgElevated)
                    .border(1.dp, FlColors.Border, RoundedCornerShape(6.dp))
                    .clickable(onClick = onStop),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Default.Stop, contentDescription = "Stop", tint = FlColors.TextPrimary, modifier = Modifier.size(18.dp))
            }

            // Mic Record Button (REC)
            Row(
                modifier = Modifier
                    .height(34.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(if (state.isRecordingMic) FlColors.Red else FlColors.BgElevated)
                    .border(1.dp, if (state.isRecordingMic) Color(0xFFFF8888) else FlColors.Border, RoundedCornerShape(6.dp))
                    .clickable(onClick = onToggleMicRecord)
                    .padding(horizontal = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Icon(
                    imageVector = if (state.isRecordingMic) Icons.Default.FiberManualRecord else Icons.Default.Mic,
                    contentDescription = "Record Mic",
                    tint = if (state.isRecordingMic) Color.White else FlColors.Red,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = if (state.isRecordingMic) String.format("%.1fs", state.recordingSeconds) else "REC",
                    color = if (state.isRecordingMic) Color.White else FlColors.TextPrimary,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.ExtraBold
                )
            }

            // FL LED Clock Display (Bar:Beat:Step)
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color(0xFF0E1217))
                    .border(1.dp, FlColors.BorderSubtle, RoundedCornerShape(6.dp))
                    .padding(horizontal = 7.dp, vertical = 5.dp)
            ) {
                Text(
                    text = String.format("%02d:%d:%d", barNum, beatNum, stepSub),
                    color = FlColors.GreenLed,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.sp
                )
            }

            // BPM Drag + Tap Tempo LED Box
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(FlColors.BgCanvas)
                    .border(1.dp, FlColors.Border, RoundedCornerShape(6.dp))
                    .pointerInput(Unit) {
                        detectVerticalDragGestures { change, dragAmount ->
                            change.consume()
                            onSetBpm((curBpm - dragAmount * 0.25f).coerceIn(40f, 240f))
                        }
                    }
                    .clickable {
                        val now = System.currentTimeMillis()
                        val diff = now - lastTapMs
                        if (diff in 250L..1500L) {
                            onSetBpm((60000f / diff.toFloat()).coerceIn(40f, 240f))
                        }
                        lastTapMs = now
                    }
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "${state.project.bpm.roundToInt()}",
                        color = FlColors.OrangeGlow,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 13.sp
                    )
                    Text("BPM", color = FlColors.TextMuted, fontSize = 8.sp)
                }
            }

            // Metronome toggle
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(if (state.metronomeEnabled) FlColors.Orange.copy(alpha = 0.25f) else FlColors.BgElevated)
                    .border(1.dp, if (state.metronomeEnabled) FlColors.Orange else FlColors.Border, RoundedCornerShape(6.dp))
                    .clickable(onClick = onToggleMetronome),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Default.MusicNote,
                    contentDescription = "Metronome",
                    tint = if (state.metronomeEnabled) FlColors.Orange else FlColors.TextSecondary,
                    modifier = Modifier.size(16.dp)
                )
            }

            // Pattern selector + add
            Box {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(FlColors.BgCanvas)
                        .border(1.dp, FlColors.Border, RoundedCornerShape(6.dp))
                        .clickable { showPatternMenu = true }
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = state.project.activePattern().name,
                        color = Color(state.project.activePattern().colorHex),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                DropdownMenu(
                    expanded = showPatternMenu,
                    onDismissRequest = { showPatternMenu = false },
                    modifier = Modifier.background(FlColors.BgElevated)
                ) {
                    state.project.patterns.forEach { pat ->
                        DropdownMenuItem(
                            text = { Text(pat.name, color = Color(pat.colorHex), fontSize = 12.sp) },
                            onClick = {
                                onSelectPattern(pat.id)
                                showPatternMenu = false
                            }
                        )
                    }
                }
            }

            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(FlColors.BgElevated)
                    .border(1.dp, FlColors.Border, RoundedCornerShape(6.dp))
                    .clickable(onClick = onAddPattern),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Default.Add, contentDescription = "Add Pattern", tint = FlColors.TextPrimary, modifier = Modifier.size(16.dp))
            }

            // Live Oscilloscope + Spectrum Display (switches to Mic VU while recording!)
            MasterScopeSpectrumWidget(
                scope = state.telemetry.scope,
                spectrum = state.telemetry.spectrum,
                isRecordingMic = state.isRecordingMic,
                micInputLevel = state.micInputLevel,
                modifier = Modifier
                    .width(90.dp)
                    .height(32.dp)
            )

            // Master stereo meter + CPU %
            Column(
                modifier = Modifier
                    .width(72.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color(0xFF0E1217))
                    .border(1.dp, FlColors.BorderSubtle, RoundedCornerShape(6.dp))
                    .padding(horizontal = 6.dp, vertical = 4.dp)
            ) {
                HorizontalStereoMeter(
                    peakL = state.telemetry.peakL.getOrElse(0) { 0f },
                    peakR = state.telemetry.peakR.getOrElse(0) { 0f },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(10.dp)
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "CPU ${state.telemetry.cpuLoadPercent.roundToInt().coerceIn(0, 99)}%",
                    color = FlColors.TextMuted,
                    fontSize = 8.sp
                )
            }
        }

        // Row 2: FL Workspace Tabs + Keyboard Toggle
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(FlColors.BgSurface)
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            DawTab.entries.forEach { tab ->
                val active = state.activeTab == tab
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(5.dp))
                        .background(if (active) FlColors.Orange else FlColors.BgElevated)
                        .border(1.dp, if (active) FlColors.OrangeGlow else FlColors.BorderSubtle, RoundedCornerShape(5.dp))
                        .clickable { onSelectTab(tab) }
                        .padding(vertical = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = tab.label,
                        color = if (active) Color(0xFF14181E) else FlColors.TextPrimary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }
            }

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(5.dp))
                    .background(if (state.showTouchKeyboard) FlColors.Cyan else FlColors.BgElevated)
                    .border(1.dp, if (state.showTouchKeyboard) FlColors.Cyan else FlColors.Border, RoundedCornerShape(5.dp))
                    .clickable(onClick = onToggleKeyboard)
                    .padding(horizontal = 10.dp, vertical = 5.dp),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Default.Piano,
                    contentDescription = "Keys",
                    tint = if (state.showTouchKeyboard) Color(0xFF101318) else FlColors.TextPrimary,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@Composable
private fun ModeToggleChip(label: String, active: Boolean, activeColor: Color, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(4.dp))
            .background(if (active) activeColor else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 7.dp, vertical = 4.dp)
    ) {
        Text(
            text = label,
            color = if (active) Color(0xFF12151A) else FlColors.TextSecondary,
            fontSize = 10.sp,
            fontWeight = FontWeight.ExtraBold
        )
    }
}
