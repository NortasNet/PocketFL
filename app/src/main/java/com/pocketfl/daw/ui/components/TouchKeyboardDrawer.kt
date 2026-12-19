package com.pocketfl.daw.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pocketfl.daw.model.ChannelModel
import com.pocketfl.daw.ui.theme.FlColors

@Composable
fun TouchKeyboardDrawer(
    selectedChannel: ChannelModel?,
    allChannels: List<ChannelModel>,
    octave: Int,
    padMode: Boolean,
    onTogglePadMode: (Boolean) -> Unit,
    onShiftOctave: (Int) -> Unit,
    onNoteOn: (channelId: Int, midiNote: Int, velocity: Float) -> Unit,
    onNoteOff: (channelId: Int, midiNote: Int) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(FlColors.BgPanelHeader)
            .border(1.dp, FlColors.Border)
    ) {
        // Header controls
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = selectedChannel?.name ?: "Keyboard",
                    color = Color(selectedChannel?.colorHex ?: 0xFFFF7A1A),
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp
                )
                ModePill("KEYS", !padMode) { onTogglePadMode(false) }
                ModePill("PADS", padMode) { onTogglePadMode(true) }
            }

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (!padMode) {
                    SmallChip("- Oct") { onShiftOctave(-1) }
                    Text("C$octave", color = FlColors.TextPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    SmallChip("+ Oct") { onShiftOctave(1) }
                }
                SmallChip("Hide") { onClose() }
            }
        }

        if (padMode) {
            DrumPadsGrid(
                channels = allChannels,
                selectedChannel = selectedChannel,
                onNoteOn = onNoteOn,
                onNoteOff = onNoteOff,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(126.dp)
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            )
        } else {
            PianoTouchKeys(
                channelId = selectedChannel?.id ?: 1,
                baseMidiNote = (octave + 1) * 12, // C4 = 60 when octave = 4
                onNoteOn = onNoteOn,
                onNoteOff = onNoteOff,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(118.dp)
                    .padding(horizontal = 4.dp, vertical = 4.dp)
            )
        }
    }
}

@Composable
private fun ModePill(label: String, active: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(4.dp))
            .background(if (active) FlColors.Orange else FlColors.BgElevated)
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 3.dp)
    ) {
        Text(
            text = label,
            color = if (active) Color(0xFF14171C) else FlColors.TextSecondary,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun SmallChip(label: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(4.dp))
            .background(FlColors.BgElevated)
            .border(1.dp, FlColors.Border, RoundedCornerShape(4.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 7.dp, vertical = 3.dp)
    ) {
        Text(label, color = FlColors.TextPrimary, fontSize = 10.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun PianoTouchKeys(
    channelId: Int,
    baseMidiNote: Int,
    onNoteOn: (Int, Int, Float) -> Unit,
    onNoteOff: (Int, Int) -> Unit,
    modifier: Modifier = Modifier
) {
    // 14 white keys (2 octaves: C..B, C..B)
    val whiteOffsets = listOf(0, 2, 4, 5, 7, 9, 11, 12, 14, 16, 17, 19, 21, 23)
    val blackEntries = listOf(
        0 to 1, 1 to 3, 3 to 6, 4 to 8, 5 to 10,
        7 to 13, 8 to 15, 10 to 18, 11 to 20, 12 to 22
    )
    val pressedNotes = remember { mutableStateMapOf<Int, Boolean>() }
    val curCh by rememberUpdatedState(channelId)
    val curOn by rememberUpdatedState(onNoteOn)
    val curOff by rememberUpdatedState(onNoteOff)

    BoxWithConstraints(modifier = modifier) {
        val whiteW = maxWidth / whiteOffsets.size
        val blackW = whiteW * 0.64f

        // White keys layer
        Row(modifier = Modifier.fillMaxSize()) {
            whiteOffsets.forEachIndexed { idx, semi ->
                val note = (baseMidiNote + semi).coerceIn(24, 108)
                val isPressed = pressedNotes[note] == true
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .padding(horizontal = 1.dp)
                        .clip(RoundedCornerShape(bottomStart = 5.dp, bottomEnd = 5.dp))
                        .background(if (isPressed) FlColors.OrangeGlow else Color(0xFFE6ECF2))
                        .border(1.dp, Color(0xFF202630), RoundedCornerShape(bottomStart = 5.dp, bottomEnd = 5.dp))
                        .pointerInput(note) {
                            awaitEachGesture {
                                awaitFirstDown(requireUnconsumed = false)
                                pressedNotes[note] = true
                                curOn(curCh, note, 0.90f)
                                waitForUpOrCancellation()
                                pressedNotes.remove(note)
                                curOff(curCh, note)
                            }
                        },
                    contentAlignment = Alignment.BottomCenter
                ) {
                    if (idx % 7 == 0) {
                        Text(
                            text = "C${(note / 12) - 1}",
                            color = Color(0xFF475569),
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(bottom = 4.dp)
                        )
                    }
                }
            }
        }

        // Black keys overlay
        blackEntries.forEach { (whiteIdx, semi) ->
            val note = (baseMidiNote + semi).coerceIn(24, 108)
            val isPressed = pressedNotes[note] == true
            val leftX = whiteW * (whiteIdx + 1) - blackW * 0.5f
            Box(
                modifier = Modifier
                    .offset(x = leftX)
                    .width(blackW)
                    .fillMaxHeight(0.60f)
                    .clip(RoundedCornerShape(bottomStart = 4.dp, bottomEnd = 4.dp))
                    .background(if (isPressed) FlColors.Orange else Color(0xFF14181F))
                    .border(1.dp, Color(0xFF334155), RoundedCornerShape(bottomStart = 4.dp, bottomEnd = 4.dp))
                    .pointerInput(note) {
                        awaitEachGesture {
                            awaitFirstDown(requireUnconsumed = false)
                            pressedNotes[note] = true
                            curOn(curCh, note, 0.90f)
                            waitForUpOrCancellation()
                            pressedNotes.remove(note)
                            curOff(curCh, note)
                        }
                    }
            )
        }
    }
}

@Composable
private fun DrumPadsGrid(
    channels: List<ChannelModel>,
    selectedChannel: ChannelModel?,
    onNoteOn: (Int, Int, Float) -> Unit,
    onNoteOff: (Int, Int) -> Unit,
    modifier: Modifier = Modifier
) {
    // 2 rows x 4 pads = 8 tactile MPC/FPC-style pads triggering existing channels or chromatic pitches
    val pressed = remember { mutableStateMapOf<Int, Boolean>() }
    val curOn by rememberUpdatedState(onNoteOn)
    val curOff by rememberUpdatedState(onNoteOff)

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        for (row in 0..1) {
            Row(modifier = Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (col in 0..3) {
                    val padIdx = row * 4 + col
                    val ch = channels.getOrNull(padIdx) ?: selectedChannel
                    val targetChId = ch?.id ?: 1
                    val pitch = if (padIdx < channels.size) 60 else (60 + (padIdx - channels.size) * 2)
                    val label = if (padIdx < channels.size) channels[padIdx].name else "${ch?.name ?: "Pad"} +${pitch - 60}"
                    val accent = Color(ch?.colorHex ?: 0xFFFF7A1A)
                    val isDown = pressed[padIdx] == true

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (isDown) accent else FlColors.BgElevated)
                            .border(1.5.dp, accent.copy(alpha = 0.75f), RoundedCornerShape(6.dp))
                            .pointerInput(padIdx, targetChId, pitch) {
                                awaitEachGesture {
                                    awaitFirstDown(requireUnconsumed = false)
                                    pressed[padIdx] = true
                                    curOn(targetChId, pitch, 0.94f)
                                    waitForUpOrCancellation()
                                    pressed.remove(padIdx)
                                    curOff(targetChId, pitch)
                                }
                            }
                            .padding(6.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = label,
                            color = if (isDown) Color(0xFF101318) else FlColors.TextPrimary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}
