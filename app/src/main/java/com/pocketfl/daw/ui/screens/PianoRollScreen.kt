package com.pocketfl.daw.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pocketfl.daw.model.DawConstants
import com.pocketfl.daw.model.MidiNote
import com.pocketfl.daw.ui.theme.FlColors
import com.pocketfl.daw.viewmodel.DawUiState

private val NOTE_NAMES = arrayOf("C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B")
private val IS_BLACK_KEY = booleanArrayOf(false, true, false, true, false, false, true, false, true, false, true, false)

@Composable
fun PianoRollScreen(
    state: DawUiState,
    onSelectChannel: (Int) -> Unit,
    onAddNote: (channelId: Int, pitch: Int, startTick: Int, durationTicks: Int) -> Unit,
    onDeleteNote: (channelId: Int, noteId: Long) -> Unit,
    onUpdateNote: (channelId: Int, note: MidiNote) -> Unit,
    onClearChannelNotes: (Int) -> Unit,
    onPreviewNote: (channelId: Int, pitch: Int) -> Unit,
    onImportMidiOrFlp: (channelId: Int) -> Unit
) {
    val activePattern = state.project.activePattern()
    val channel = state.project.channels.firstOrNull { it.id == state.selectedChannelId }
        ?: state.project.channels.firstOrNull()
        ?: return

    val notes = activePattern.notesByChannel[channel.id].orEmpty()
    val ghostNotes = activePattern.notesByChannel
        .filterKeys { it != channel.id }
        .values
        .flatten()

    val minPitch = 36 // C2
    val maxPitch = 84 // C6
    val numRows = maxPitch - minPitch + 1

    var snapTicks by remember { mutableIntStateOf(24) } // 24 = 1/16, 48 = 1/8, 96 = 1/4, 12 = 1/32
    var noteLenTicks by remember { mutableIntStateOf(24) }
    var eraseMode by remember { mutableStateOf(false) }
    var showChannelMenu by remember { mutableStateOf(false) }
    var selectedNoteId by remember { mutableStateOf<Long?>(null) }
    var zoomLevel by remember { mutableIntStateOf(2) } // 1=compact, 2=default, 3=wide

    val rowHeightDp = 24.dp
    val stepWidthDp = when (zoomLevel) {
        1 -> 24.dp
        3 -> 48.dp
        else -> 34.dp
    }
    val textMeasurer = rememberTextMeasurer()
    val totalSteps = activePattern.lengthSteps
    val gridWidthDp = stepWidthDp * totalSteps
    val gridHeightDp = rowHeightDp * numRows

    val vScroll = rememberScrollState(initial = 420)
    val hScroll = rememberScrollState()
    val density = LocalDensity.current

    val curNotes by rememberUpdatedState(notes)
    val curSnap by rememberUpdatedState(snapTicks)
    val curNoteLen by rememberUpdatedState(noteLenTicks)
    val curErase by rememberUpdatedState(eraseMode)
    val curChannelId by rememberUpdatedState(channel.id)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(FlColors.BgCanvas)
    ) {
        // Piano Roll Toolbar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(FlColors.BgSurface)
                .border(1.dp, FlColors.BorderSubtle)
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 8.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // Channel picker
            Box {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(5.dp))
                        .background(FlColors.BgCanvas)
                        .border(1.dp, Color(channel.colorHex), RoundedCornerShape(5.dp))
                        .clickable { showChannelMenu = true }
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(channel.name, color = Color(channel.colorHex), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
                DropdownMenu(
                    expanded = showChannelMenu,
                    onDismissRequest = { showChannelMenu = false },
                    modifier = Modifier.background(FlColors.BgElevated)
                ) {
                    state.project.channels.forEach { ch ->
                        DropdownMenuItem(
                            text = { Text(ch.name, color = Color(ch.colorHex), fontSize = 12.sp) },
                            onClick = {
                                onSelectChannel(ch.id)
                                showChannelMenu = false
                            }
                        )
                    }
                }
            }

            // Draw / Erase toggle
            ToolChip("DRAW", !eraseMode, FlColors.GreenLed) { eraseMode = false }
            ToolChip("ERASE", eraseMode, FlColors.Red) { eraseMode = true }

            // Snap Grid
            Text("SNAP:", color = FlColors.TextMuted, fontSize = 10.sp)
            listOf(96 to "1/4", 48 to "1/8", 24 to "1/16", 12 to "1/32").forEach { (ticks, lbl) ->
                ToolChip(lbl, snapTicks == ticks, FlColors.Orange) {
                    snapTicks = ticks
                    noteLenTicks = ticks
                }
            }

            // Selected note duration +/- quick tweak
            val selNote = notes.firstOrNull { it.id == selectedNoteId }
            if (selNote != null) {
                ToolChip("Len -", false, FlColors.Cyan) {
                    onUpdateNote(channel.id, selNote.copy(durationTicks = (selNote.durationTicks - snapTicks).coerceAtLeast(12)))
                }
                ToolChip("Len +", false, FlColors.Cyan) {
                    onUpdateNote(channel.id, selNote.copy(durationTicks = (selNote.durationTicks + snapTicks).coerceAtMost(384)))
                }
            }

            ToolChip("Z-", false, FlColors.TextSecondary) { zoomLevel = (zoomLevel - 1).coerceIn(1, 3) }
            ToolChip("Z+", false, FlColors.TextSecondary) { zoomLevel = (zoomLevel + 1).coerceIn(1, 3) }
            ToolChip("MID/FLP", false, FlColors.Cyan) { onImportMidiOrFlp(channel.id) }
            ToolChip("CLEAR", false, FlColors.Red) { onClearChannelNotes(channel.id) }
        }

        // Main Piano Roll Area (Synced vertical scroll: Left Keys + Right Note Grid)
        Row(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            // Left Vertical Piano Keyboard
            Column(
                modifier = Modifier
                    .width(50.dp)
                    .fillMaxHeight()
                    .verticalScroll(vScroll)
                    .background(FlColors.BgPanelHeader)
            ) {
                for (pitch in maxPitch downTo minPitch) {
                    val semi = pitch % 12
                    val octave = (pitch / 12) - 1
                    val isBlack = IS_BLACK_KEY[semi]
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(rowHeightDp)
                            .background(if (isBlack) Color(0xFF1A2028) else Color(0xFFDCE4EC))
                            .border(0.5.dp, FlColors.BorderSubtle)
                            .clickable { onPreviewNote(channel.id, pitch) }
                            .padding(end = 4.dp),
                        contentAlignment = Alignment.CenterEnd
                    ) {
                        if (semi == 0 || isBlack) {
                            Text(
                                text = "${NOTE_NAMES[semi]}$octave",
                                color = if (isBlack) FlColors.TextMuted else Color(0xFF1E293B),
                                fontSize = 9.sp,
                                fontWeight = if (semi == 0) FontWeight.Bold else FontWeight.Normal
                            )
                        }
                    }
                }
            }

            // Right Interactive Note Grid
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .verticalScroll(vScroll)
                    .horizontalScroll(hScroll)
            ) {
                val accent = Color(channel.colorHex)
                val playheadTick = if (state.isPlaying && !state.isSongMode) state.telemetry.playheadTick else -1f
                val totalTicks = totalSteps * DawConstants.TICKS_PER_STEP

                Canvas(
                    modifier = Modifier
                        .width(gridWidthDp)
                        .height(gridHeightDp)
                        .pointerInput(totalTicks, numRows) {
                            val rowPx = with(density) { rowHeightDp.toPx() }
                            val pxPerTick = with(density) { stepWidthDp.toPx() } / DawConstants.TICKS_PER_STEP.toFloat()

                            detectTapGestures { pos ->
                                val rowIdx = (pos.y / rowPx).toInt().coerceIn(0, numRows - 1)
                                val pitch = maxPitch - rowIdx
                                val rawTick = (pos.x / pxPerTick).toInt().coerceIn(0, totalTicks - 1)

                                val hitNote = curNotes.firstOrNull { n ->
                                    n.pitch == pitch && rawTick in n.startTick until (n.startTick + n.durationTicks)
                                }

                                if (hitNote != null) {
                                    if (curErase || selectedNoteId == hitNote.id) {
                                        onDeleteNote(curChannelId, hitNote.id)
                                        if (selectedNoteId == hitNote.id) selectedNoteId = null
                                    } else {
                                        selectedNoteId = hitNote.id
                                    }
                                } else if (!curErase) {
                                    val snapped = (rawTick / curSnap) * curSnap
                                    onAddNote(curChannelId, pitch, snapped, curNoteLen)
                                }
                            }
                        }
                ) {
                    val rowPx = size.height / numRows
                    val pxPerTick = size.width / totalTicks.toFloat()

                    // Row backgrounds (darker rows for black keys)
                    for (r in 0 until numRows) {
                        val pitch = maxPitch - r
                        val isBlack = IS_BLACK_KEY[pitch % 12]
                        val y = r * rowPx
                        drawRect(
                            color = if (isBlack) Color(0xFF1A2027) else Color(0xFF232B35),
                            topLeft = Offset(0f, y),
                            size = Size(size.width, rowPx)
                        )
                        drawLine(
                            color = if (pitch % 12 == 0) FlColors.Border else FlColors.BorderSubtle,
                            start = Offset(0f, y + rowPx),
                            end = Offset(size.width, y + rowPx),
                            strokeWidth = if (pitch % 12 == 0) 1.5f else 0.7f
                        )
                    }

                    // Vertical grid lines (steps, beats, bars)
                    val gridStep = snapTicks.coerceAtLeast(12)
                    var t = 0
                    while (t <= totalTicks) {
                        val x = t * pxPerTick
                        val isBar = t % DawConstants.TICKS_PER_BAR == 0
                        val isBeat = t % DawConstants.PPQ == 0
                        drawLine(
                            color = when {
                                isBar -> FlColors.TextSecondary.copy(alpha = 0.6f)
                                isBeat -> FlColors.Border
                                else -> FlColors.BorderSubtle.copy(alpha = 0.6f)
                            },
                            start = Offset(x, 0f),
                            end = Offset(x, size.height),
                            strokeWidth = if (isBar) 2f else if (isBeat) 1.2f else 0.7f
                        )
                        t += gridStep
                    }

                    // Ghost notes from other channels
                    for (gn in ghostNotes) {
                        if (gn.pitch !in minPitch..maxPitch) continue
                        val y = (maxPitch - gn.pitch) * rowPx + 2f
                        val x = gn.startTick * pxPerTick
                        val w = (gn.durationTicks * pxPerTick).coerceAtLeast(6f)
                        drawRoundRect(
                            color = FlColors.TextMuted.copy(alpha = 0.25f),
                            topLeft = Offset(x, y),
                            size = Size(w - 1f, rowPx - 4f),
                            cornerRadius = CornerRadius(3f, 3f)
                        )
                    }

                    // Active channel notes
                    for (n in notes) {
                        if (n.pitch !in minPitch..maxPitch) continue
                        val y = (maxPitch - n.pitch) * rowPx + 1.5f
                        val x = n.startTick * pxPerTick
                        val w = (n.durationTicks * pxPerTick).coerceAtLeast(10f)
                        val isSel = n.id == selectedNoteId
                        drawRoundRect(
                            color = if (isSel) FlColors.OrangeGlow else accent,
                            topLeft = Offset(x + 1f, y),
                            size = Size(w - 2f, rowPx - 3f),
                            cornerRadius = CornerRadius(4f, 4f)
                        )
                        drawRoundRect(
                            color = Color.White.copy(alpha = if (isSel) 0.85f else 0.25f),
                            topLeft = Offset(x + 1f, y),
                            size = Size(w - 2f, 3f),
                            cornerRadius = CornerRadius(2f, 2f)
                        )
                        if (w >= 30f) {
                            val lbl = "${NOTE_NAMES[n.pitch % 12]}${(n.pitch / 12) - 1}"
                            val measured = textMeasurer.measure(
                                text = lbl,
                                style = TextStyle(color = Color(0xFF101318), fontSize = 8.sp, fontWeight = FontWeight.Bold)
                            )
                            drawText(
                                textLayoutResult = measured,
                                topLeft = Offset(x + 5f, y + (rowPx - 3f - measured.size.height) * 0.5f)
                            )
                        }
                    }

                    // Live playhead bar
                    if (playheadTick >= 0f) {
                        val px = (playheadTick % totalTicks) * pxPerTick
                        drawLine(
                            color = FlColors.Orange,
                            start = Offset(px, 0f),
                            end = Offset(px, size.height),
                            strokeWidth = 3f
                        )
                    }
                }
            }
        }

        // Bottom Velocity Lane
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .background(FlColors.BgPanelHeader)
                .border(1.dp, FlColors.BorderSubtle)
        ) {
            Box(
                modifier = Modifier
                    .width(50.dp)
                    .fillMaxHeight(),
                contentAlignment = Alignment.Center
            ) {
                Text("VEL", color = FlColors.TextMuted, fontSize = 9.sp, fontWeight = FontWeight.Bold)
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .horizontalScroll(hScroll)
            ) {
                val totalTicks = totalSteps * DawConstants.TICKS_PER_STEP
                val accent = Color(channel.colorHex)
                Canvas(
                    modifier = Modifier
                        .width(gridWidthDp)
                        .fillMaxHeight()
                        .pointerInput(totalTicks) {
                            val pxPerTick = with(density) { stepWidthDp.toPx() } / DawConstants.TICKS_PER_STEP.toFloat()
                            detectTapGestures { pos ->
                                val tick = (pos.x / pxPerTick).toInt()
                                val target = curNotes.minByOrNull { kotlin.math.abs(it.startTick - tick) }
                                if (target != null && kotlin.math.abs(target.startTick - tick) <= 24) {
                                    val newVel = (1f - (pos.y / size.height)).coerceIn(0.1f, 1.0f)
                                    onUpdateNote(curChannelId, target.copy(velocity = newVel))
                                }
                            }
                        }
                ) {
                    val pxPerTick = size.width / totalTicks.toFloat()
                    for (n in notes) {
                        val x = n.startTick * pxPerTick + 3f
                        val h = size.height * n.velocity.coerceIn(0.1f, 1f)
                        drawLine(
                            color = accent,
                            start = Offset(x, size.height),
                            end = Offset(x, size.height - h),
                            strokeWidth = 5f
                        )
                        drawCircle(
                            color = Color.White,
                            radius = 3.5f,
                            center = Offset(x, size.height - h)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ToolChip(label: String, active: Boolean, activeColor: Color, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(4.dp))
            .background(if (active) activeColor else FlColors.BgElevated)
            .border(1.dp, if (active) activeColor else FlColors.Border, RoundedCornerShape(4.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 7.dp, vertical = 4.dp)
    ) {
        Text(
            text = label,
            color = if (active) Color(0xFF111418) else FlColors.TextPrimary,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold
        )
    }
}
