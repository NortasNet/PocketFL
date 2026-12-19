package com.pocketfl.daw.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pocketfl.daw.model.ParamSpec
import com.pocketfl.daw.model.PluginCatalog
import com.pocketfl.daw.model.PluginPreset
import com.pocketfl.daw.model.PluginPresets
import com.pocketfl.daw.model.PluginSpec
import com.pocketfl.daw.ui.components.RotaryKnob
import com.pocketfl.daw.ui.components.formatParamValue
import com.pocketfl.daw.ui.theme.FlColors
import com.pocketfl.daw.viewmodel.DawUiState
import com.pocketfl.daw.viewmodel.EditorTarget
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PluginEditorOverlay(
    state: DawUiState,
    onClose: () -> Unit,
    onSetInstrumentParam: (channelId: Int, paramId: Int, value: Float) -> Unit,
    onSetFxParam: (trackIndex: Int, slotIndex: Int, paramId: Int, value: Float) -> Unit,
    onSelectBuiltInDrum: (channelId: Int, drumIdx: Int) -> Unit,
    onPickWavFile: (channelId: Int) -> Unit,
    onPickSf2File: (channelId: Int) -> Unit,
    onSelectSf2Preset: (channelId: Int, presetIdx: Int) -> Unit,
    onApplyInstrumentPreset: (channelId: Int, preset: PluginPreset) -> Unit,
    onApplyFxPreset: (trackIndex: Int, slotIndex: Int, preset: PluginPreset) -> Unit,
    onTestNote: (channelId: Int) -> Unit
) {
    val target = state.editorTarget ?: return

    val title: String
    val subtitle: String
    val spec: PluginSpec
    val paramValues: Map<Int, Float>
    val onParamChange: (Int, Float) -> Unit

    when (target) {
        is EditorTarget.Instrument -> {
            val ch = state.project.channels.firstOrNull { it.id == target.channelId } ?: return
            spec = PluginCatalog.findById(ch.pluginId) ?: return
            title = "${ch.name} — ${spec.name}"
            subtitle = "Channel Plugin • Routed to Mixer ${if (ch.mixerTrack == 0) "Master" else "Insert ${ch.mixerTrack}"}"
            paramValues = ch.params
            onParamChange = { pId, v -> onSetInstrumentParam(ch.id, pId, v) }
        }
        is EditorTarget.MixerFx -> {
            val track = state.project.mixerTracks.getOrNull(target.trackIndex) ?: return
            val slot = track.fxSlots.getOrNull(target.slotIndex) ?: return
            spec = PluginCatalog.findById(slot.pluginId) ?: return
            title = spec.name
            subtitle = "${track.name} • FX Slot ${target.slotIndex + 1}"
            paramValues = slot.params
            onParamChange = { pId, v -> onSetFxParam(target.trackIndex, target.slotIndex, pId, v) }
        }
    }

    val accent = Color(spec.accentColorHex)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xAA0A0D12))
            .padding(10.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(10.dp))
                .background(FlColors.BgSurface)
                .border(1.5.dp, accent.copy(alpha = 0.8f), RoundedCornerShape(10.dp))
        ) {
            // Editor Title Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(FlColors.BgPanelHeader)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(title, color = accent, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp)
                    Text(subtitle, color = FlColors.TextSecondary, fontSize = 10.sp)
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (target is EditorTarget.Instrument) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(5.dp))
                                .background(FlColors.GreenLed)
                                .clickable { onTestNote(target.channelId) }
                                .padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.PlayArrow, contentDescription = null, tint = Color(0xFF101318), modifier = Modifier.size(14.dp))
                            Text("Test", color = Color(0xFF101318), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }

                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(RoundedCornerShape(5.dp))
                            .background(FlColors.BgElevated)
                            .clickable(onClick = onClose),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "Close", tint = FlColors.TextPrimary, modifier = Modifier.size(16.dp))
                    }
                }
            }

            // Scrollable Plugin Body
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Studio Presets Bar (1-tap sound presets!)
                val presets = PluginPresets.forPlugin(spec.id)
                if (presets.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("PRESETS:", color = FlColors.TextMuted, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        presets.forEach { preset ->
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(5.dp))
                                    .background(FlColors.BgElevated)
                                    .border(1.dp, accent.copy(alpha = 0.65f), RoundedCornerShape(5.dp))
                                    .clickable {
                                        when (target) {
                                            is EditorTarget.Instrument -> onApplyInstrumentPreset(target.channelId, preset)
                                            is EditorTarget.MixerFx -> onApplyFxPreset(target.trackIndex, target.slotIndex, preset)
                                        }
                                    }
                                    .padding(horizontal = 9.dp, vertical = 4.dp)
                            ) {
                                Text(preset.name, color = FlColors.TextPrimary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                // Custom Visual Modules per Plugin Type
                if (spec.id == "fx.eq5" && target is EditorTarget.MixerFx) {
                    ParametricEqGraphSection(
                        eqCurveDb = state.eqCurveDb,
                        liveSpectrum = state.telemetry.spectrum,
                        params = paramValues,
                        onParamChange = onParamChange
                    )
                }

                if (spec.id == "inst.sampler" && target is EditorTarget.Instrument) {
                    val ch = state.project.channels.firstOrNull { it.id == target.channelId }
                    if (ch != null) {
                        SamplerCustomSection(
                            waveform = state.samplerWaveform,
                            startTrim = paramValues[2] ?: 0f,
                            endTrim = paramValues[3] ?: 1f,
                            currentDrumIdx = ch.builtInDrumIndex,
                            customSampleName = ch.customSampleFile,
                            onSelectBuiltInDrum = { onSelectBuiltInDrum(ch.id, it) },
                            onPickWav = { onPickWavFile(ch.id) }
                        )
                    }
                }

                if (spec.id == "inst.sf2" && target is EditorTarget.Instrument) {
                    val ch = state.project.channels.firstOrNull { it.id == target.channelId }
                    if (ch != null) {
                        SoundFontCustomSection(
                            sf2FileName = ch.sf2File,
                            presetNames = ch.sf2PresetNames,
                            selectedPreset = ch.sf2PresetIndex,
                            onPickSf2 = { onPickSf2File(ch.id) },
                            onSelectPreset = { onSelectSf2Preset(ch.id, it) }
                        )
                    }
                }

                // Parameter Groups (Stepped selectors + Rotary Knobs)
                val grouped = spec.params.groupBy { it.group }
                grouped.forEach { (groupName, groupParams) ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(FlColors.BgCanvas)
                            .border(1.dp, FlColors.BorderSubtle, RoundedCornerShape(8.dp))
                            .padding(10.dp)
                    ) {
                        Text(
                            text = groupName.uppercase(),
                            color = FlColors.TextSecondary,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Spacer(Modifier.height(8.dp))

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            groupParams.forEach { pSpec ->
                                val curVal = paramValues[pSpec.id] ?: pSpec.defaultValue
                                if (pSpec.stepLabels.isNotEmpty()) {
                                    SteppedChoiceControl(
                                        spec = pSpec,
                                        value = curVal,
                                        accent = accent,
                                        onValueChange = { onParamChange(pSpec.id, it) }
                                    )
                                } else {
                                    RotaryKnob(
                                        value = curVal,
                                        min = pSpec.min,
                                        max = pSpec.max,
                                        defaultValue = pSpec.defaultValue,
                                        label = pSpec.name,
                                        valueText = formatParamValue(curVal, pSpec.unit, pSpec.isStepped),
                                        accentColor = accent,
                                        size = 48.dp,
                                        bipolar = pSpec.min < 0f && pSpec.max > 0f,
                                        onValueChange = { next ->
                                            val snapped = if (pSpec.isStepped) next.roundToInt().toFloat() else next
                                            onParamChange(pSpec.id, snapped)
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SteppedChoiceControl(
    spec: ParamSpec,
    value: Float,
    accent: Color,
    onValueChange: (Float) -> Unit
) {
    val activeIdx = value.roundToInt().coerceIn(0, spec.stepLabels.lastIndex)
    Column {
        Text(spec.name, color = FlColors.TextSecondary, fontSize = 10.sp)
        Spacer(Modifier.height(4.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            spec.stepLabels.forEachIndexed { idx, lbl ->
                val selected = idx == activeIdx
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(if (selected) accent else FlColors.BgElevated)
                        .border(1.dp, if (selected) accent else FlColors.Border, RoundedCornerShape(4.dp))
                        .clickable { onValueChange(idx.toFloat()) }
                        .padding(horizontal = 8.dp, vertical = 5.dp)
                ) {
                    Text(
                        text = lbl,
                        color = if (selected) Color(0xFF101318) else FlColors.TextPrimary,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun ParametricEqGraphSection(
    eqCurveDb: FloatArray,
    liveSpectrum: FloatArray,
    params: Map<Int, Float>,
    onParamChange: (Int, Float) -> Unit
) {
    val bandColors = listOf(FlColors.Red, FlColors.Orange, FlColors.Yellow, FlColors.GreenLed, FlColors.Cyan)
    var draggingBand by remember { mutableIntStateOf(-1) }
    val curParams by rememberUpdatedState(params)
    val curCb by rememberUpdatedState(onParamChange)

    fun freqToNormX(freq: Float): Float = (ln((freq.coerceIn(20f, 20000f) / 20f).toDouble()) / ln(1000.0)).toFloat()
    fun normXToFreq(nx: Float): Float = (20.0 * 1000.0.pow(nx.coerceIn(0f, 1f).toDouble())).toFloat()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(FlColors.BgCanvas)
            .border(1.dp, FlColors.Border, RoundedCornerShape(8.dp))
            .padding(8.dp)
    ) {
        Text("PARAMETRIC EQ 2 — DRAG BAND NODES (20Hz – 20kHz, ±18dB)", color = FlColors.Cyan, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(6.dp))
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(148.dp)
                .pointerInput(Unit) {
                    detectDragGestures(
                        onDragStart = { pos ->
                            var best = -1
                            var bestDist = Float.MAX_VALUE
                            for (b in 0..4) {
                                val f = curParams[b * 3] ?: 1000f
                                val g = curParams[b * 3 + 1] ?: 0f
                                val bx = freqToNormX(f) * size.width
                                val by = (0.5f - g / 36f) * size.height
                                val d = (pos - Offset(bx, by)).getDistance()
                                if (d < bestDist && d < 90f) {
                                    bestDist = d
                                    best = b
                                }
                            }
                            draggingBand = best
                        },
                        onDragEnd = { draggingBand = -1 },
                        onDragCancel = { draggingBand = -1 },
                        onDrag = { change, _ ->
                            change.consume()
                            val b = draggingBand
                            if (b in 0..4) {
                                val nx = (change.position.x / size.width).coerceIn(0f, 1f)
                                val ny = (change.position.y / size.height).coerceIn(0f, 1f)
                                val freq = normXToFreq(nx)
                                val gain = ((0.5f - ny) * 36f).coerceIn(-18f, 18f)
                                curCb(b * 3, freq)
                                curCb(b * 3 + 1, gain)
                            }
                        }
                    )
                }
        ) {
            // Grid lines (0 dB center, +12/-12 dB, decade freqs)
            val midY = size.height * 0.5f
            drawLine(FlColors.Border, Offset(0f, midY), Offset(size.width, midY), 1.5f)
            listOf(100f, 1000f, 10000f).forEach { hz ->
                val x = freqToNormX(hz) * size.width
                drawLine(FlColors.BorderSubtle, Offset(x, 0f), Offset(x, size.height), 1f)
            }

            // Live 32-band FFT Spectrum behind the Parametric EQ 2 curve (FL Studio style!)
            if (liveSpectrum.isNotEmpty()) {
                val barW = size.width / liveSpectrum.size.toFloat()
                liveSpectrum.forEachIndexed { idx, v ->
                    val h = size.height * v.coerceIn(0f, 1f) * 0.92f
                    if (h > 1f) {
                        drawRect(
                            color = FlColors.Orange.copy(alpha = 0.24f),
                            topLeft = Offset(idx * barW, size.height - h),
                            size = androidx.compose.ui.geometry.Size((barW - 1.5f).coerceAtLeast(1f), h)
                        )
                    }
                }
            }

            // Live biquad response curve from C++ engine
            if (eqCurveDb.size >= 2) {
                val path = Path()
                eqCurveDb.forEachIndexed { i, db ->
                    val x = (i.toFloat() / (eqCurveDb.size - 1)) * size.width
                    val y = (0.5f - (db / 36f)).coerceIn(0.02f, 0.98f) * size.height
                    if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                drawPath(path, color = FlColors.Cyan, style = Stroke(width = 3f))
            }

            // 5 draggable band circles
            for (b in 0..4) {
                val f = params[b * 3] ?: 1000f
                val g = params[b * 3 + 1] ?: 0f
                val bx = freqToNormX(f) * size.width
                val by = (0.5f - g / 36f).coerceIn(0.05f, 0.95f) * size.height
                drawCircle(color = bandColors[b], radius = 12f, center = Offset(bx, by))
                drawCircle(color = Color.White, radius = 12f, center = Offset(bx, by), style = Stroke(2f))
            }
        }
    }
}

@Composable
private fun SamplerCustomSection(
    waveform: FloatArray,
    startTrim: Float,
    endTrim: Float,
    currentDrumIdx: Int,
    customSampleName: String?,
    onSelectBuiltInDrum: (Int) -> Unit,
    onPickWav: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(FlColors.BgCanvas)
            .border(1.dp, FlColors.Border, RoundedCornerShape(8.dp))
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = customSampleName ?: "Built-in: ${PluginCatalog.builtInDrums.getOrElse(currentDrumIdx) { "Drum" }}",
                color = FlColors.GreenLed,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold
            )
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(5.dp))
                    .background(FlColors.Orange)
                    .clickable(onClick = onPickWav)
                    .padding(horizontal = 10.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Default.FolderOpen, contentDescription = null, tint = Color(0xFF101318), modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(4.dp))
                Text("Import .WAV", color = Color(0xFF101318), fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
            }
        }

        // Waveform preview with trim markers
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(74.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(FlColors.BgPanelHeader)
        ) {
            val midY = size.height * 0.5f
            drawLine(FlColors.BorderSubtle, Offset(0f, midY), Offset(size.width, midY), 1f)
            if (waveform.isNotEmpty()) {
                val stepX = size.width / waveform.size.toFloat()
                waveform.forEachIndexed { idx, pk ->
                    val x = idx * stepX + stepX * 0.5f
                    val h = (pk.coerceIn(0f, 1f) * size.height * 0.45f).coerceAtLeast(1.5f)
                    drawLine(FlColors.GreenLed, Offset(x, midY - h), Offset(x, midY + h), (stepX * 0.7f).coerceAtLeast(1.5f))
                }
            }
            val startX = startTrim.coerceIn(0f, 0.95f) * size.width
            val endX = endTrim.coerceIn(0.05f, 1f) * size.width
            drawLine(FlColors.Orange, Offset(startX, 0f), Offset(startX, size.height), 3f)
            drawLine(FlColors.Red, Offset(endX, 0f), Offset(endX, size.height), 3f)
        }

        // Built-in 808/909 drum presets
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            PluginCatalog.builtInDrums.forEachIndexed { idx, name ->
                val active = customSampleName == null && currentDrumIdx == idx
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(if (active) FlColors.GreenLed else FlColors.BgElevated)
                        .border(1.dp, if (active) FlColors.GreenLed else FlColors.Border, RoundedCornerShape(4.dp))
                        .clickable { onSelectBuiltInDrum(idx) }
                        .padding(horizontal = 8.dp, vertical = 5.dp)
                ) {
                    Text(
                        text = name,
                        color = if (active) Color(0xFF101318) else FlColors.TextPrimary,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun SoundFontCustomSection(
    sf2FileName: String?,
    presetNames: List<String>,
    selectedPreset: Int,
    onPickSf2: () -> Unit,
    onSelectPreset: (Int) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(FlColors.BgCanvas)
            .border(1.dp, FlColors.Border, RoundedCornerShape(8.dp))
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("SOUNDFONT2 (.SF2) BANK", color = FlColors.Yellow, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold)
                Text(sf2FileName ?: "Built-in Starter E-Piano (Import any .sf2)", color = FlColors.TextPrimary, fontSize = 12.sp)
            }
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(5.dp))
                    .background(FlColors.Yellow)
                    .clickable(onClick = onPickSf2)
                    .padding(horizontal = 10.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Default.FolderOpen, contentDescription = null, tint = Color(0xFF101318), modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(4.dp))
                Text("Import .SF2", color = Color(0xFF101318), fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
            }
        }

        if (presetNames.isNotEmpty()) {
            Text("Presets (${presetNames.size}):", color = FlColors.TextSecondary, fontSize = 10.sp)
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                presetNames.forEachIndexed { idx, pName ->
                    val active = idx == selectedPreset
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(if (active) FlColors.Yellow else FlColors.BgElevated)
                            .border(1.dp, if (active) FlColors.Yellow else FlColors.Border, RoundedCornerShape(4.dp))
                            .clickable { onSelectPreset(idx) }
                            .padding(horizontal = 8.dp, vertical = 5.dp)
                    ) {
                        Text(
                            text = pName,
                            color = if (active) Color(0xFF101318) else FlColors.TextPrimary,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}
