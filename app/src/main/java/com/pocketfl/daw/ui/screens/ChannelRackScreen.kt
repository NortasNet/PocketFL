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
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Piano
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pocketfl.daw.model.ChannelModel
import com.pocketfl.daw.model.DawConstants
import com.pocketfl.daw.model.PluginCatalog
import com.pocketfl.daw.ui.components.AutomationCurveEditor
import com.pocketfl.daw.ui.components.AutomationTargetOption
import com.pocketfl.daw.ui.components.RotaryKnob
import com.pocketfl.daw.ui.theme.FlColors
import com.pocketfl.daw.viewmodel.DawUiState
import kotlin.math.roundToInt

@Composable
fun ChannelRackScreen(
    state: DawUiState,
    onToggleStep: (channelId: Int, stepIndex: Int) -> Unit,
    onSetStepVelocity: (channelId: Int, stepIndex: Int, velocity: Float) -> Unit,
    onSelectChannel: (Int) -> Unit,
    onOpenPluginEditor: (Int) -> Unit,
    onOpenPianoRoll: (Int) -> Unit,
    onUpdateChannelMix: (Int, Float?, Float?, Boolean?, Boolean?) -> Unit,
    onCycleMixerTrack: (Int, Int) -> Unit,
    onAddChannel: (pluginId: String, drumPresetIndex: Int) -> Unit,
    onRemoveChannel: (Int) -> Unit,
    onSetSwing: (Float) -> Unit,
    onSetPatternLength: (Int) -> Unit,
    onSetAutomationStep: (channelId: Int, targetParamId: Int, stepIndex: Int, value: Float) -> Unit,
    onClearAutomationLane: (channelId: Int, targetParamId: Int) -> Unit
) {
    val activePattern = state.project.activePattern()
    val stepCount = activePattern.lengthSteps
    val currentStep = if (state.isPlaying && !state.isSongMode) {
        ((state.telemetry.playheadTick / DawConstants.TICKS_PER_STEP).toInt()) % stepCount
    } else -1

    var showAddDialog by remember { mutableStateOf(false) }
    var velocityMode by remember { mutableStateOf(false) }
    var autoMode by remember { mutableStateOf(false) }
    var selectedAutoParamId by remember { mutableStateOf(-1) }
    val stepsScroll = rememberScrollState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(FlColors.BgCanvas)
    ) {
        // Channel Rack Sub-Toolbar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(FlColors.BgSurface)
                .border(1.dp, FlColors.BorderSubtle)
                .padding(horizontal = 8.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("CHANNEL RACK", color = FlColors.TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)

                // Step length toggle (16 / 32)
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(FlColors.BgCanvas)
                        .border(1.dp, FlColors.Border, RoundedCornerShape(4.dp))
                        .padding(2.dp)
                ) {
                    listOf(16, 32).forEach { len ->
                        val active = stepCount == len
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(3.dp))
                                .background(if (active) FlColors.Orange else Color.Transparent)
                                .clickable { onSetPatternLength(len) }
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text(
                                "${len}st",
                                color = if (active) Color(0xFF14181E) else FlColors.TextSecondary,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                // Velocity lane toggle
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(if (velocityMode) FlColors.Cyan else FlColors.BgElevated)
                        .border(1.dp, if (velocityMode) FlColors.Cyan else FlColors.Border, RoundedCornerShape(4.dp))
                        .clickable { velocityMode = !velocityMode }
                        .padding(horizontal = 7.dp, vertical = 3.dp)
                ) {
                    Text(
                        "VEL",
                        color = if (velocityMode) Color(0xFF101318) else FlColors.TextPrimary,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                // Automation curve drawer toggle
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(if (autoMode) FlColors.Purple else FlColors.BgElevated)
                        .border(1.dp, if (autoMode) FlColors.Purple else FlColors.Border, RoundedCornerShape(4.dp))
                        .clickable { autoMode = !autoMode }
                        .padding(horizontal = 7.dp, vertical = 3.dp)
                ) {
                    Text(
                        "AUTO",
                        color = if (autoMode) Color.White else FlColors.TextPrimary,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                // Swing mini slider
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("SWG ${(state.project.swing * 100).roundToInt()}%", color = FlColors.TextSecondary, fontSize = 10.sp)
                    Slider(
                        value = state.project.swing,
                        onValueChange = onSetSwing,
                        modifier = Modifier.width(68.dp).height(20.dp),
                        colors = SliderDefaults.colors(thumbColor = FlColors.Orange, activeTrackColor = FlColors.Orange)
                    )
                }

                // Add Instrument button
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(5.dp))
                        .background(FlColors.Orange)
                        .clickable { showAddDialog = true }
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, tint = Color(0xFF12151A), modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(2.dp))
                    Text("Plugin", color = Color(0xFF12151A), fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
                }
            }
        }

        // Channel Rows List
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            items(state.project.channels, key = { it.id }) { ch ->
                val isSelected = ch.id == state.selectedChannelId
                ChannelRowItem(
                    channel = ch,
                    isSelected = isSelected,
                    stepCount = stepCount,
                    currentStep = currentStep,
                    stepsScrollState = stepsScroll,
                    stepNoteLookup = { stepIdx -> activePattern.stepNoteAt(ch.id, stepIdx) },
                    velocityMode = velocityMode && isSelected,
                    canDelete = state.project.channels.size > 1,
                    onSelect = { onSelectChannel(ch.id) },
                    onOpenEditor = { onOpenPluginEditor(ch.id) },
                    onOpenPianoRoll = { onOpenPianoRoll(ch.id) },
                    onToggleMute = { onUpdateChannelMix(ch.id, null, null, !ch.muted, null) },
                    onVolumeChange = { onUpdateChannelMix(ch.id, it, null, null, null) },
                    onPanChange = { onUpdateChannelMix(ch.id, null, it, null, null) },
                    onCycleMixer = { onCycleMixerTrack(ch.id, (ch.mixerTrack % 16) + 1) },
                    onToggleStep = { stepIdx -> onToggleStep(ch.id, stepIdx) },
                    onSetVelocity = { stepIdx, vel -> onSetStepVelocity(ch.id, stepIdx, vel) },
                    onRemove = { onRemoveChannel(ch.id) }
                )
            }
        }

        // Collapsible Real-Time Parameter Automation Curve Editor
        if (autoMode) {
            val selCh = state.project.channels.firstOrNull { it.id == state.selectedChannelId }
                ?: state.project.channels.firstOrNull()
            if (selCh != null) {
                val spec = PluginCatalog.findById(selCh.pluginId)
                val cutoffParam = spec?.params?.firstOrNull {
                    it.name.contains("Cutoff", ignoreCase = true) ||
                        it.name.contains("Lowpass", ignoreCase = true) ||
                        it.name.contains("Mod 1 Index", ignoreCase = true)
                }
                val targets = buildList {
                    add(AutomationTargetOption(-1, "Vol", 0f, 1.3f))
                    add(AutomationTargetOption(-2, "Pan", -1f, 1f))
                    if (cutoffParam != null) {
                        add(AutomationTargetOption(cutoffParam.id, cutoffParam.name, cutoffParam.min, cutoffParam.max))
                    }
                }
                val activeTarget = targets.firstOrNull { it.paramId == selectedAutoParamId } ?: targets.first()
                val lane = activePattern.automationFor(selCh.id, activeTarget.paramId)
                val defaultVal = when (activeTarget.paramId) {
                    -1 -> selCh.volume
                    -2 -> selCh.pan
                    else -> selCh.params[activeTarget.paramId] ?: cutoffParam?.defaultValue ?: 0.5f
                }
                val curveValues = if (lane != null && lane.values.size == stepCount) {
                    lane.values
                } else {
                    List(stepCount) { defaultVal }
                }

                AutomationCurveEditor(
                    channelName = selCh.name,
                    stepCount = stepCount,
                    targets = targets,
                    selectedTarget = activeTarget,
                    values = curveValues,
                    onSelectTarget = { selectedAutoParamId = it.paramId },
                    onSetStepValue = { stepIdx, rawVal -> onSetAutomationStep(selCh.id, activeTarget.paramId, stepIdx, rawVal) },
                    onClearLane = { onClearAutomationLane(selCh.id, activeTarget.paramId) },
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)
                )
            }
        }
    }

    if (showAddDialog) {
        AddInstrumentDialog(
            onDismiss = { showAddDialog = false },
            onPick = { pluginId, drumIdx ->
                onAddChannel(pluginId, drumIdx)
                showAddDialog = false
            }
        )
    }
}

@Composable
private fun ChannelRowItem(
    channel: ChannelModel,
    isSelected: Boolean,
    stepCount: Int,
    currentStep: Int,
    stepsScrollState: androidx.compose.foundation.ScrollState,
    stepNoteLookup: (Int) -> com.pocketfl.daw.model.MidiNote?,
    velocityMode: Boolean,
    canDelete: Boolean,
    onSelect: () -> Unit,
    onOpenEditor: () -> Unit,
    onOpenPianoRoll: () -> Unit,
    onToggleMute: () -> Unit,
    onVolumeChange: (Float) -> Unit,
    onPanChange: (Float) -> Unit,
    onCycleMixer: () -> Unit,
    onToggleStep: (Int) -> Unit,
    onSetVelocity: (Int, Float) -> Unit,
    onRemove: () -> Unit
) {
    val accent = Color(channel.colorHex)
    val pluginShort = PluginCatalog.findById(channel.pluginId)?.shortName ?: channel.pluginId

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(6.dp))
            .background(if (isSelected) FlColors.BgElevated else FlColors.BgSurface)
            .border(1.dp, if (isSelected) accent.copy(alpha = 0.85f) else FlColors.BorderSubtle, RoundedCornerShape(6.dp))
            .padding(horizontal = 6.dp, vertical = 5.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            // Mute LED
            Box(
                modifier = Modifier
                    .size(16.dp)
                    .clip(CircleShape)
                    .background(if (!channel.muted) FlColors.GreenLed else FlColors.BgCanvas)
                    .border(1.dp, FlColors.Border, CircleShape)
                    .clickable(onClick = onToggleMute)
            )

            // Mini Pan & Volume Knobs
            RotaryKnob(
                value = channel.pan,
                min = -1f,
                max = 1f,
                defaultValue = 0f,
                accentColor = FlColors.Cyan,
                size = 28.dp,
                bipolar = true,
                onValueChange = onPanChange
            )
            RotaryKnob(
                value = channel.volume,
                min = 0f,
                max = 1.3f,
                defaultValue = 0.85f,
                accentColor = FlColors.Orange,
                size = 28.dp,
                onValueChange = onVolumeChange
            )

            // Mixer Track Routing Badge
            Box(
                modifier = Modifier
                    .width(34.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(FlColors.BgCanvas)
                    .border(1.dp, FlColors.Border, RoundedCornerShape(4.dp))
                    .clickable(onClick = onCycleMixer)
                    .padding(vertical = 4.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (channel.mixerTrack == 0) "M" else "${channel.mixerTrack}",
                    color = FlColors.OrangeGlow,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.ExtraBold
                )
            }

            // FL Channel Name Pill (tap opens Plugin Editor)
            Row(
                modifier = Modifier
                    .width(114.dp)
                    .clip(RoundedCornerShape(5.dp))
                    .background(FlColors.BgCanvas)
                    .border(1.dp, accent.copy(alpha = 0.7f), RoundedCornerShape(5.dp))
                    .clickable {
                        onSelect()
                        onOpenEditor()
                    }
                    .padding(horizontal = 6.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .width(4.dp)
                        .height(22.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(accent)
                )
                Spacer(Modifier.width(5.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = channel.name,
                        color = FlColors.TextPrimary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = pluginShort,
                        color = FlColors.TextMuted,
                        fontSize = 9.sp,
                        maxLines = 1
                    )
                }
            }

            // Jump to Piano Roll button
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(FlColors.BgCanvas)
                    .border(1.dp, FlColors.Border, RoundedCornerShape(4.dp))
                    .clickable {
                        onSelect()
                        onOpenPianoRoll()
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Default.Piano, contentDescription = "Piano Roll", tint = FlColors.TextSecondary, modifier = Modifier.size(14.dp))
            }

            // Step Sequencer 16/32 Pads (FL 4-beat grouping!)
            Row(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(stepsScrollState),
                horizontalArrangement = Arrangement.spacedBy(3.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                for (step in 0 until stepCount) {
                    val isGroupB = ((step / 4) % 2) == 1
                    val note = stepNoteLookup(step)
                    val isOn = note != null
                    val isPlayhead = step == currentStep

                    val bgColor = when {
                        isOn && isGroupB -> FlColors.StepActiveB
                        isOn -> FlColors.StepActiveA
                        isGroupB -> FlColors.StepGroupB
                        else -> FlColors.StepGroupA
                    }

                    Box(
                        modifier = Modifier
                            .width(24.dp)
                            .height(34.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(bgColor)
                            .border(
                                width = if (isPlayhead) 2.dp else 1.dp,
                                color = if (isPlayhead) FlColors.Orange else FlColors.BgCanvas,
                                shape = RoundedCornerShape(4.dp)
                            )
                            .clickable {
                                onSelect()
                                onToggleStep(step)
                            },
                        contentAlignment = Alignment.BottomCenter
                    ) {
                        if (isOn) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(4.dp)
                                    .background(accent)
                            )
                        }
                    }

                    if (step % 4 == 3 && step < stepCount - 1) {
                        Spacer(Modifier.width(3.dp))
                    }
                }
            }

            if (canDelete && isSelected) {
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(FlColors.Red.copy(alpha = 0.2f))
                        .clickable(onClick = onRemove),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.Delete, contentDescription = "Remove", tint = FlColors.Red, modifier = Modifier.size(14.dp))
                }
            }
        }

        // Optional per-step velocity bar editor for selected channel
        if (velocityMode) {
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp)
                    .background(FlColors.BgCanvas, RoundedCornerShape(4.dp))
                    .horizontalScroll(stepsScrollState)
                    .padding(horizontal = 6.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(3.dp),
                verticalAlignment = Alignment.Bottom
            ) {
                for (step in 0 until stepCount) {
                    val note = stepNoteLookup(step)
                    val vel = note?.velocity ?: 0f
                    Box(
                        modifier = Modifier
                            .width(24.dp)
                            .fillMaxHeight()
                            .background(FlColors.BgSurface, RoundedCornerShape(2.dp))
                            .clickable(enabled = note != null) {
                                val nextVel = if (vel > 0.85f) 0.45f else if (vel < 0.6f) 0.72f else 0.96f
                                onSetVelocity(step, nextVel)
                            },
                        contentAlignment = Alignment.BottomCenter
                    ) {
                        if (note != null) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .fillMaxHeight(vel.coerceIn(0.1f, 1f))
                                    .background(accent, RoundedCornerShape(2.dp))
                            )
                        }
                    }
                    if (step % 4 == 3 && step < stepCount - 1) {
                        Spacer(Modifier.width(3.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun AddInstrumentDialog(
    onDismiss: () -> Unit,
    onPick: (pluginId: String, drumPresetIndex: Int) -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = FlColors.BgSurface,
        title = { Text("Добавить инструмент / плагин", color = FlColors.TextPrimary, fontWeight = FontWeight.Bold, fontSize = 16.sp) },
        text = {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.height(340.dp)) {
                items(PluginCatalog.instruments) { spec ->
                    val accent = Color(spec.accentColorHex)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(6.dp))
                            .background(FlColors.BgElevated)
                            .border(1.dp, accent.copy(alpha = 0.6f), RoundedCornerShape(6.dp))
                            .clickable { onPick(spec.id, 0) }
                            .padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.GraphicEq, contentDescription = null, tint = accent, modifier = Modifier.size(22.dp))
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text(spec.name, color = FlColors.TextPrimary, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            Text(spec.description, color = FlColors.TextSecondary, fontSize = 11.sp)
                        }
                    }
                }
                item {
                    Spacer(Modifier.height(4.dp))
                    Text("Быстрые ударные (808/909 Kit):", color = FlColors.TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
                items(PluginCatalog.builtInDrums.indices.toList()) { drumIdx ->
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(5.dp))
                            .background(FlColors.BgCanvas)
                            .border(1.dp, FlColors.BorderSubtle, RoundedCornerShape(5.dp))
                            .clickable { onPick("inst.sampler", drumIdx) }
                            .padding(horizontal = 10.dp, vertical = 7.dp)
                    ) {
                        Text(PluginCatalog.builtInDrums[drumIdx], color = FlColors.GreenLed, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Закрыть", color = FlColors.TextSecondary) }
        }
    )
}
