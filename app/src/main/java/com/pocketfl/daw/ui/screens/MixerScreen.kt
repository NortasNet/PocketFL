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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pocketfl.daw.model.DawConstants
import com.pocketfl.daw.model.MixerTrackModel
import com.pocketfl.daw.model.PluginCatalog
import com.pocketfl.daw.ui.components.RotaryKnob
import com.pocketfl.daw.ui.components.VerticalStereoMeter
import com.pocketfl.daw.ui.theme.FlColors
import com.pocketfl.daw.viewmodel.DawUiState
import kotlin.math.roundToInt

@Composable
fun MixerScreen(
    state: DawUiState,
    onSelectTrack: (Int) -> Unit,
    onUpdateTrack: (trackIndex: Int, volume: Float?, pan: Float?, width: Float?, muted: Boolean?, solo: Boolean?) -> Unit,
    onAddFx: (trackIndex: Int, slotIndex: Int, pluginId: String) -> Unit,
    onRemoveFx: (trackIndex: Int, slotIndex: Int) -> Unit,
    onMoveFx: (trackIndex: Int, fromSlot: Int, toSlot: Int) -> Unit,
    onToggleFxBypass: (trackIndex: Int, slotIndex: Int) -> Unit,
    onOpenFxEditor: (trackIndex: Int, slotIndex: Int) -> Unit
) {
    val selectedTrack = state.project.mixerTracks.getOrElse(state.selectedMixerTrack) { state.project.mixerTracks.first() }
    var pickingFxSlot by remember { mutableIntStateOf(-1) }
    var showAddFxDialog by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxSize()
            .background(FlColors.BgCanvas)
    ) {
        // Left: Horizontal scrollable mixer console (Master + Inserts 1..16)
        Row(
            modifier = Modifier
                .weight(1.35f)
                .fillMaxHeight()
                .horizontalScroll(rememberScrollState())
                .padding(6.dp),
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            state.project.mixerTracks.forEach { track ->
                val isSelected = track.index == state.selectedMixerTrack
                val peakL = state.telemetry.peakL.getOrElse(track.index) { 0f }
                val peakR = state.telemetry.peakR.getOrElse(track.index) { 0f }
                MixerStrip(
                    track = track,
                    isSelected = isSelected,
                    peakL = peakL,
                    peakR = peakR,
                    onSelect = { onSelectTrack(track.index) },
                    onVolumeChange = { onUpdateTrack(track.index, it, null, null, null, null) },
                    onPanChange = { onUpdateTrack(track.index, null, it, null, null, null) },
                    onToggleMute = { onUpdateTrack(track.index, null, null, null, !track.muted, null) },
                    onToggleSolo = { onUpdateTrack(track.index, null, null, null, null, !track.solo) }
                )
            }
        }

        // Right: 8-Slot FX Rack for Selected Mixer Track
        Column(
            modifier = Modifier
                .weight(0.95f)
                .fillMaxHeight()
                .background(FlColors.BgSurface)
                .border(1.dp, FlColors.BorderSubtle)
                .padding(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "${selectedTrack.name} FX RACK",
                        color = FlColors.OrangeGlow,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        text = "8 Insert Slots (tap to edit)",
                        color = FlColors.TextMuted,
                        fontSize = 9.sp
                    )
                }

                // Track Stereo Width mini-knob
                RotaryKnob(
                    value = selectedTrack.stereoWidth,
                    min = 0f,
                    max = 2f,
                    defaultValue = 1f,
                    label = "Stereo",
                    accentColor = FlColors.Purple,
                    size = 30.dp,
                    onValueChange = { onUpdateTrack(selectedTrack.index, null, null, it, null, null) }
                )
            }

            Spacer(Modifier.height(6.dp))

            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                items(DawConstants.MAX_FX_SLOTS) { slotIdx ->
                    val slot = selectedTrack.fxSlots.getOrNull(slotIdx)
                    val spec = slot?.let { PluginCatalog.findById(it.pluginId) }
                    val accent = Color(spec?.accentColorHex ?: 0xFF394454)

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(38.dp)
                            .clip(RoundedCornerShape(5.dp))
                            .background(if (slot != null) FlColors.BgElevated else FlColors.BgCanvas)
                            .border(
                                1.dp,
                                if (slot != null && !slot.bypassed) accent.copy(alpha = 0.7f) else FlColors.BorderSubtle,
                                RoundedCornerShape(5.dp)
                            )
                            .clickable {
                                if (slot != null) {
                                    onOpenFxEditor(selectedTrack.index, slotIdx)
                                } else {
                                    pickingFxSlot = slotIdx
                                    showAddFxDialog = true
                                }
                            }
                            .padding(horizontal = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${slotIdx + 1}",
                            color = FlColors.TextMuted,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.width(14.dp)
                        )

                        if (slot != null && spec != null) {
                            // Bypass LED
                            Box(
                                modifier = Modifier
                                    .size(14.dp)
                                    .clip(CircleShape)
                                    .background(if (!slot.bypassed) FlColors.GreenLed else FlColors.BgCanvas)
                                    .border(1.dp, FlColors.Border, CircleShape)
                                    .clickable { onToggleFxBypass(selectedTrack.index, slotIdx) }
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = spec.name,
                                color = if (slot.bypassed) FlColors.TextMuted else FlColors.TextPrimary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            if (slotIdx > 0) {
                                Icon(
                                    Icons.Default.ArrowUpward,
                                    contentDescription = "Up",
                                    tint = FlColors.TextSecondary,
                                    modifier = Modifier
                                        .size(16.dp)
                                        .clickable { onMoveFx(selectedTrack.index, slotIdx, slotIdx - 1) }
                                )
                            }
                            if (slotIdx < DawConstants.MAX_FX_SLOTS - 1) {
                                Icon(
                                    Icons.Default.ArrowDownward,
                                    contentDescription = "Down",
                                    tint = FlColors.TextSecondary,
                                    modifier = Modifier
                                        .size(16.dp)
                                        .clickable { onMoveFx(selectedTrack.index, slotIdx, slotIdx + 1) }
                                )
                            }
                            Spacer(Modifier.width(4.dp))
                            Icon(
                                Icons.Default.Close,
                                contentDescription = "Remove FX",
                                tint = FlColors.Red,
                                modifier = Modifier
                                    .size(16.dp)
                                    .clickable { onRemoveFx(selectedTrack.index, slotIdx) }
                            )
                        } else {
                            Icon(Icons.Default.Add, contentDescription = null, tint = FlColors.TextMuted, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Empty Slot — Add FX", color = FlColors.TextMuted, fontSize = 10.sp)
                        }
                    }
                }
            }
        }
    }

    if (showAddFxDialog && pickingFxSlot >= 0) {
        AlertDialog(
            onDismissRequest = { showAddFxDialog = false },
            containerColor = FlColors.BgSurface,
            title = { Text("Добавить FX плагин (Слот ${pickingFxSlot + 1})", color = FlColors.TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold) },
            text = {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(PluginCatalog.effects) { spec ->
                        val accent = Color(spec.accentColorHex)
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(6.dp))
                                .background(FlColors.BgElevated)
                                .border(1.dp, accent.copy(alpha = 0.65f), RoundedCornerShape(6.dp))
                                .clickable {
                                    onAddFx(selectedTrack.index, pickingFxSlot, spec.id)
                                    showAddFxDialog = false
                                }
                                .padding(10.dp)
                        ) {
                            Text(spec.name, color = accent, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            Text(spec.description, color = FlColors.TextSecondary, fontSize = 11.sp)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showAddFxDialog = false }) {
                    Text("Отмена", color = FlColors.TextSecondary)
                }
            }
        )
    }
}

@Composable
private fun MixerStrip(
    track: MixerTrackModel,
    isSelected: Boolean,
    peakL: Float,
    peakR: Float,
    onSelect: () -> Unit,
    onVolumeChange: (Float) -> Unit,
    onPanChange: (Float) -> Unit,
    onToggleMute: () -> Unit,
    onToggleSolo: () -> Unit
) {
    val curVol by rememberUpdatedState(track.volume)
    val curVolCb by rememberUpdatedState(onVolumeChange)
    val activeFxCount = track.fxSlots.count { it != null && !it.bypassed }
    val isMaster = track.index == 0

    Column(
        modifier = Modifier
            .width(64.dp)
            .fillMaxHeight()
            .clip(RoundedCornerShape(6.dp))
            .background(if (isSelected) FlColors.BgElevated else FlColors.BgSurface)
            .border(
                width = if (isSelected) 1.5.dp else 1.dp,
                color = if (isSelected) FlColors.Orange else if (isMaster) FlColors.Cyan.copy(alpha = 0.6f) else FlColors.BorderSubtle,
                shape = RoundedCornerShape(6.dp)
            )
            .clickable(onClick = onSelect)
            .padding(horizontal = 4.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Track Name Header
        Text(
            text = track.name,
            color = if (isMaster) FlColors.Cyan else FlColors.TextPrimary,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = if (activeFxCount > 0) "FX:$activeFxCount" else if (isMaster) "MST" else "INS ${track.index}",
            color = if (activeFxCount > 0) FlColors.GreenLed else FlColors.TextMuted,
            fontSize = 8.sp
        )

        Spacer(Modifier.height(4.dp))

        // Pan Knob
        RotaryKnob(
            value = track.pan,
            min = -1f,
            max = 1f,
            defaultValue = 0f,
            accentColor = FlColors.Cyan,
            size = 28.dp,
            bipolar = true,
            onValueChange = onPanChange
        )

        Spacer(Modifier.height(4.dp))

        // Mute / Solo row
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Box(
                modifier = Modifier
                    .size(20.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(if (!track.muted) FlColors.GreenLed else FlColors.BgCanvas)
                    .clickable(onClick = onToggleMute),
                contentAlignment = Alignment.Center
            ) {
                Text("M", color = if (!track.muted) Color(0xFF101318) else FlColors.TextMuted, fontSize = 9.sp, fontWeight = FontWeight.ExtraBold)
            }
            if (!isMaster) {
                Box(
                    modifier = Modifier
                        .size(20.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(if (track.solo) FlColors.Yellow else FlColors.BgCanvas)
                        .clickable(onClick = onToggleSolo),
                    contentAlignment = Alignment.Center
                ) {
                    Text("S", color = if (track.solo) Color(0xFF101318) else FlColors.TextMuted, fontSize = 9.sp, fontWeight = FontWeight.ExtraBold)
                }
            }
        }

        Spacer(Modifier.height(6.dp))

        // Vertical Fader + Stereo Meter side-by-side
        Row(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            // Stereo Peak Meter
            VerticalStereoMeter(
                peakL = peakL,
                peakR = peakR,
                modifier = Modifier
                    .width(12.dp)
                    .fillMaxHeight()
            )

            // Tactile Vertical Fader Track
            Box(
                modifier = Modifier
                    .width(24.dp)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(4.dp))
                    .background(FlColors.BgCanvas)
                    .border(1.dp, FlColors.BorderSubtle, RoundedCornerShape(4.dp))
                    .pointerInput(track.index) {
                        detectVerticalDragGestures { change, dragAmount ->
                            change.consume()
                            val next = (curVol - dragAmount / 240f).coerceIn(0f, 1.35f)
                            curVolCb(next)
                        }
                    },
                contentAlignment = Alignment.BottomCenter
            ) {
                val frac = (track.volume / 1.35f).coerceIn(0f, 1f)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .fillMaxHeight(frac)
                        .background(if (isMaster) FlColors.Cyan.copy(alpha = 0.35f) else FlColors.Orange.copy(alpha = 0.35f))
                )
                // Fader cap
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = (frac * 110f).coerceAtLeast(0f).dp)
                        .height(10.dp)
                        .background(Color(0xFFDCE4EC), RoundedCornerShape(2.dp))
                        .border(1.dp, FlColors.BgCanvas, RoundedCornerShape(2.dp))
                )
            }
        }

        Spacer(Modifier.height(4.dp))
        Text(
            text = "${(track.volume * 100f).roundToInt()}%",
            color = FlColors.TextSecondary,
            fontSize = 9.sp
        )
    }
}
