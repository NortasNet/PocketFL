package com.pocketfl.daw.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pocketfl.daw.model.DawConstants
import com.pocketfl.daw.ui.theme.FlColors
import com.pocketfl.daw.viewmodel.DawUiState

@Composable
fun PlaylistScreen(
    state: DawUiState,
    onSelectPattern: (Int) -> Unit,
    onToggleClip: (trackIndex: Int, barIndex: Int) -> Unit,
    onSwitchToSongMode: () -> Unit
) {
    val numBars = 16
    val barWidthDp = 64.dp
    val trackHeightDp = 42.dp
    val hScroll = rememberScrollState()
    val vScroll = rememberScrollState()

    val patternsById = state.project.patterns.associateBy { it.id }
    val playheadBar = if (state.isPlaying && state.isSongMode) {
        state.telemetry.playheadTick / DawConstants.TICKS_PER_BAR.toFloat()
    } else -1f

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(FlColors.BgCanvas)
    ) {
        // Pattern Palette Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(FlColors.BgSurface)
                .border(1.dp, FlColors.BorderSubtle)
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text("PLAYLIST", color = FlColors.TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
            if (!state.isSongMode) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(FlColors.GreenLed.copy(alpha = 0.2f))
                        .border(1.dp, FlColors.GreenLed, RoundedCornerShape(4.dp))
                        .clickable(onClick = onSwitchToSongMode)
                        .padding(horizontal = 7.dp, vertical = 3.dp)
                ) {
                    Text("Switch to SONG", color = FlColors.GreenLed, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                }
            }
            Text("Paint Pattern:", color = FlColors.TextMuted, fontSize = 10.sp)
            state.project.patterns.forEach { pat ->
                val active = pat.id == state.project.activePatternId
                val c = Color(pat.colorHex)
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(5.dp))
                        .background(if (active) c else FlColors.BgElevated)
                        .border(1.dp, c, RoundedCornerShape(5.dp))
                        .clickable { onSelectPattern(pat.id) }
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = pat.name,
                        color = if (active) Color(0xFF12151A) else FlColors.TextPrimary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        // Timeline Ruler + Tracks
        Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
            // Track Headers Column
            Column(
                modifier = Modifier
                    .width(74.dp)
                    .fillMaxHeight()
                    .background(FlColors.BgPanelHeader)
                    .border(1.dp, FlColors.BorderSubtle)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(24.dp)
                        .background(FlColors.BgSurface)
                        .border(0.5.dp, FlColors.BorderSubtle),
                    contentAlignment = Alignment.Center
                ) {
                    Text("BARS", color = FlColors.TextMuted, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                }
                Column(modifier = Modifier.verticalScroll(vScroll)) {
                    for (t in 0 until DawConstants.PLAYLIST_TRACK_COUNT) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(trackHeightDp)
                                .border(0.5.dp, FlColors.BorderSubtle)
                                .padding(horizontal = 6.dp),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            Text("Track ${t + 1}", color = FlColors.TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                        }
                    }
                }
            }

            // Scrollable Bar Grid + Clips
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .horizontalScroll(hScroll)
            ) {
                // Bar Ruler
                Row(
                    modifier = Modifier
                        .width(barWidthDp * numBars)
                        .height(24.dp)
                        .background(FlColors.BgSurface)
                ) {
                    for (bar in 0 until numBars) {
                        Box(
                            modifier = Modifier
                                .width(barWidthDp)
                                .fillMaxHeight()
                                .border(0.5.dp, FlColors.BorderSubtle)
                                .padding(start = 4.dp),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            Text("${bar + 1}", color = FlColors.TextSecondary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                // Track Lanes Grid
                Box(
                    modifier = Modifier
                        .width(barWidthDp * numBars)
                        .verticalScroll(vScroll)
                ) {
                    Column {
                        for (t in 0 until DawConstants.PLAYLIST_TRACK_COUNT) {
                            Row(
                                modifier = Modifier
                                    .width(barWidthDp * numBars)
                                    .height(trackHeightDp)
                            ) {
                                for (bar in 0 until numBars) {
                                    val clip = state.project.playlistClips.firstOrNull {
                                        it.trackIndex == t && bar in it.startBar until (it.startBar + it.lengthBars)
                                    }
                                    val pat = clip?.let { patternsById[it.patternId] }
                                    val bg = if ((bar / 4) % 2 == 0) Color(0xFF1D232C) else Color(0xFF222934)

                                    Box(
                                        modifier = Modifier
                                            .width(barWidthDp)
                                            .fillMaxHeight()
                                            .background(bg)
                                            .border(0.5.dp, FlColors.BorderSubtle)
                                            .clickable { onToggleClip(t, bar) }
                                            .padding(2.dp)
                                    ) {
                                        if (clip != null && pat != null) {
                                            val clipColor = Color(pat.colorHex)
                                            Column(
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .clip(RoundedCornerShape(4.dp))
                                                    .background(clipColor.copy(alpha = 0.28f))
                                                    .border(1.dp, clipColor, RoundedCornerShape(4.dp))
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .background(clipColor)
                                                        .padding(horizontal = 4.dp, vertical = 1.dp)
                                                ) {
                                                    Text(
                                                        text = pat.name,
                                                        color = Color(0xFF101318),
                                                        fontSize = 8.sp,
                                                        fontWeight = FontWeight.ExtraBold,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Song-mode Playhead overlay
                    if (playheadBar >= 0f) {
                        Box(
                            modifier = Modifier
                                .offset(x = barWidthDp * playheadBar)
                                .width(2.dp)
                                .height(trackHeightDp * DawConstants.PLAYLIST_TRACK_COUNT)
                                .background(FlColors.GreenLed)
                        )
                    }
                }
            }
        }
    }
}
