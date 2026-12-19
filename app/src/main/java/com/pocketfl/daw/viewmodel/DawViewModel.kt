package com.pocketfl.daw.viewmodel

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pocketfl.daw.audio.AudioEngineClient
import com.pocketfl.daw.audio.AudioTelemetry
import com.pocketfl.daw.audio.MicRecorder
import com.pocketfl.daw.data.DemoProjectFactory
import com.pocketfl.daw.data.MidiAndFlpImporter
import com.pocketfl.daw.data.ProjectRepository
import com.pocketfl.daw.data.SavedProjectSummary
import com.pocketfl.daw.model.AutomationLane
import com.pocketfl.daw.model.ChannelModel
import com.pocketfl.daw.model.DawConstants
import com.pocketfl.daw.model.DawProject
import com.pocketfl.daw.model.DawTab
import com.pocketfl.daw.model.FxSlotModel
import com.pocketfl.daw.model.MidiNote
import com.pocketfl.daw.model.PatternModel
import com.pocketfl.daw.model.PlaylistClip
import com.pocketfl.daw.model.PluginCatalog
import com.pocketfl.daw.model.PluginPreset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface EditorTarget {
    data class Instrument(val channelId: Int) : EditorTarget
    data class MixerFx(val trackIndex: Int, val slotIndex: Int) : EditorTarget
}

data class DawUiState(
    val project: DawProject = DemoProjectFactory.createStarterProject(),
    val activeTab: DawTab = DawTab.CHANNEL_RACK,
    val isPlaying: Boolean = false,
    val isSongMode: Boolean = false,
    val metronomeEnabled: Boolean = false,
    val selectedChannelId: Int = 1,
    val selectedMixerTrack: Int = 0,
    val editorTarget: EditorTarget? = null,
    val showTouchKeyboard: Boolean = false,
    val keyboardOctave: Int = 4, // C4..B5
    val keyboardPadMode: Boolean = false,
    val telemetry: AudioTelemetry = AudioTelemetry(),
    val samplerWaveform: FloatArray = FloatArray(0),
    val eqCurveDb: FloatArray = FloatArray(0),
    val savedProjects: List<SavedProjectSummary> = emptyList(),
    val isRecordingMic: Boolean = false,
    val micInputLevel: Float = 0f,
    val recordingSeconds: Float = 0f,
    val isExporting: Boolean = false,
    val statusMessage: String? = null
)

class DawViewModel(
    private val engine: AudioEngineClient,
    private val repository: ProjectRepository? = null,
    private val enableTelemetryLoop: Boolean = true
) : ViewModel() {

    private val _uiState = MutableStateFlow(DawUiState())
    val uiState: StateFlow<DawUiState> = _uiState.asStateFlow()

    private var telemetryJob: Job? = null
    private var recordingTimerJob: Job? = null
    private val micRecorder = MicRecorder()
    private var nextNoteId: Long = 10_000L
    private var nextClipId: Long = 10_000L

    private val channelColors = listOf(
        0xFFFF7A1A, 0xFFEF4444, 0xFF3DDC84, 0xFF38BDF8,
        0xFFA855F7, 0xFFFACC15, 0xFF2DD4BF, 0xFFF472B6
    )

    init {
        loadFullProjectIntoEngine(_uiState.value.project)
        engine.start()
        if (repository != null) refreshSavedProjects()
        if (enableTelemetryLoop) startTelemetryPolling()
    }

    private fun startTelemetryPolling() {
        telemetryJob?.cancel()
        telemetryJob = viewModelScope.launch {
            while (isActive) {
                val t = engine.pollTelemetry()
                _uiState.update { it.copy(telemetry = t) }
                delay(33L) // ~30 fps meter/playhead refresh
            }
        }
    }

    fun onAppPause() {
        if (_uiState.value.isRecordingMic) stopMicRecording()
        if (_uiState.value.isPlaying) togglePlay()
        engine.stop()
    }

    fun onAppResume() {
        engine.start()
    }

    override fun onCleared() {
        recordingTimerJob?.cancel()
        if (micRecorder.isRecording()) micRecorder.stopAndBuildWav()
        telemetryJob?.cancel()
        engine.release()
        super.onCleared()
    }

    fun clearStatusMessage() {
        _uiState.update { it.copy(statusMessage = null) }
    }

    private fun showStatus(msg: String) {
        _uiState.update { it.copy(statusMessage = msg) }
    }

    // --- Navigation & UI Toggles ---

    fun selectTab(tab: DawTab) {
        _uiState.update { it.copy(activeTab = tab) }
    }

    fun selectChannel(channelId: Int) {
        _uiState.update { it.copy(selectedChannelId = channelId) }
    }

    fun selectMixerTrack(trackIndex: Int) {
        _uiState.update { it.copy(selectedMixerTrack = trackIndex.coerceIn(0, DawConstants.NUM_MIXER_TRACKS - 1)) }
    }

    fun toggleTouchKeyboard() {
        _uiState.update { it.copy(showTouchKeyboard = !it.showTouchKeyboard) }
    }

    fun setKeyboardPadMode(padMode: Boolean) {
        _uiState.update { it.copy(keyboardPadMode = padMode) }
    }

    fun shiftKeyboardOctave(delta: Int) {
        _uiState.update { it.copy(keyboardOctave = (it.keyboardOctave + delta).coerceIn(1, 7)) }
    }

    fun openInstrumentEditor(channelId: Int) {
        val chIdx = channelIndexById(channelId)
        val wave = if (chIdx >= 0) engine.getChannelWaveform(chIdx, 96) else FloatArray(0)
        _uiState.update {
            it.copy(
                selectedChannelId = channelId,
                editorTarget = EditorTarget.Instrument(channelId),
                samplerWaveform = wave
            )
        }
    }

    fun openFxEditor(trackIndex: Int, slotIndex: Int) {
        val slot = _uiState.value.project.mixerTracks.getOrNull(trackIndex)?.fxSlots?.getOrNull(slotIndex)
        val eqCurve = if (slot?.pluginId == "fx.eq5") engine.getEqCurve(trackIndex, slotIndex, 64) else FloatArray(0)
        _uiState.update {
            it.copy(
                selectedMixerTrack = trackIndex,
                editorTarget = EditorTarget.MixerFx(trackIndex, slotIndex),
                eqCurveDb = eqCurve
            )
        }
    }

    fun closePluginEditor() {
        _uiState.update { it.copy(editorTarget = null) }
    }

    // --- Transport ---

    fun togglePlay() {
        val next = !_uiState.value.isPlaying
        engine.setPlaying(next)
        _uiState.update { it.copy(isPlaying = next) }
    }

    fun stopPlayback() {
        engine.setPlaying(false)
        engine.allNotesOff()
        engine.seekTick(0.0)
        _uiState.update { it.copy(isPlaying = false) }
    }

    fun setSongMode(songMode: Boolean) {
        engine.setSongMode(songMode)
        engine.seekTick(0.0)
        _uiState.update { it.copy(isSongMode = songMode) }
    }

    fun setBpm(bpm: Float) {
        val clamped = bpm.coerceIn(40f, 240f)
        engine.setBpm(clamped)
        _uiState.update { it.copy(project = it.project.copy(bpm = clamped)) }
    }

    fun setSwing(swing: Float) {
        val clamped = swing.coerceIn(0f, 1f)
        engine.setSwing(clamped)
        _uiState.update { it.copy(project = it.project.copy(swing = clamped)) }
    }

    fun toggleMetronome() {
        val next = !_uiState.value.metronomeEnabled
        engine.setMetronome(next)
        _uiState.update { it.copy(metronomeEnabled = next) }
    }

    // --- Live Preview ---

    fun previewNoteOn(midiNote: Int, velocity: Float = 0.88f, channelId: Int = _uiState.value.selectedChannelId) {
        val chIdx = channelIndexById(channelId)
        if (chIdx >= 0) engine.previewNoteOn(chIdx, midiNote, velocity)
    }

    fun previewNoteOff(midiNote: Int, channelId: Int = _uiState.value.selectedChannelId) {
        val chIdx = channelIndexById(channelId)
        if (chIdx >= 0) engine.previewNoteOff(chIdx, midiNote)
    }

    // --- Patterns & Step Sequencer ---

    fun selectPattern(patternId: Int) {
        val updated = _uiState.value.project.copy(activePatternId = patternId)
        _uiState.update { it.copy(project = updated) }
        engine.syncSequencer(updated)
    }

    fun addPattern() {
        val proj = _uiState.value.project
        val nextId = (proj.patterns.maxOfOrNull { it.id } ?: 0) + 1
        val color = channelColors[(nextId - 1) % channelColors.size]
        val newPat = PatternModel(id = nextId, name = "Pattern $nextId", colorHex = color, lengthSteps = 16)
        val updated = proj.copy(patterns = proj.patterns + newPat, activePatternId = nextId)
        _uiState.update { it.copy(project = updated) }
        engine.syncSequencer(updated)
    }

    fun setActivePatternLength(steps: Int) {
        val clamped = steps.coerceIn(16, 64)
        updateActivePattern { it.copy(lengthSteps = clamped) }
    }

    fun toggleStep(channelId: Int, stepIndex: Int, forceState: Boolean? = null) {
        val stepStart = stepIndex * DawConstants.TICKS_PER_STEP
        val stepEnd = stepStart + DawConstants.TICKS_PER_STEP
        updateActivePattern { pat ->
            val current = pat.notesByChannel[channelId].orEmpty()
            val exists = current.any { it.startTick in stepStart until stepEnd }
            val shouldBeOn = forceState ?: !exists
            val nextNotes = if (shouldBeOn) {
                if (exists) current else current + MidiNote(
                    id = nextNoteId++,
                    pitch = DawConstants.DEFAULT_NOTE_PITCH,
                    startTick = stepStart,
                    durationTicks = DawConstants.TICKS_PER_STEP,
                    velocity = 0.88f
                )
            } else {
                current.filterNot { it.startTick in stepStart until stepEnd }
            }
            pat.copy(notesByChannel = pat.notesByChannel + (channelId to nextNotes))
        }
    }

    fun setStepVelocity(channelId: Int, stepIndex: Int, velocity: Float) {
        val stepStart = stepIndex * DawConstants.TICKS_PER_STEP
        val stepEnd = stepStart + DawConstants.TICKS_PER_STEP
        val vel = velocity.coerceIn(0.05f, 1.0f)
        updateActivePattern { pat ->
            val current = pat.notesByChannel[channelId].orEmpty()
            val updated = current.map { n ->
                if (n.startTick in stepStart until stepEnd) n.copy(velocity = vel) else n
            }
            pat.copy(notesByChannel = pat.notesByChannel + (channelId to updated))
        }
    }

    // --- Parameter Automation Lanes ---

    fun setAutomationStep(channelId: Int, targetParamId: Int, stepIndex: Int, value: Float) {
        updateActivePattern { pat ->
            val len = pat.lengthSteps
            if (stepIndex !in 0 until len) return@updateActivePattern pat
            val existing = pat.automationFor(channelId, targetParamId)
            val baseValues = if (existing != null && existing.values.size == len) {
                existing.values.toMutableList()
            } else {
                val ch = _uiState.value.project.channels.firstOrNull { it.id == channelId }
                val initVal = when (targetParamId) {
                    -1 -> ch?.volume ?: 0.85f
                    -2 -> ch?.pan ?: 0f
                    else -> ch?.params?.get(targetParamId)
                        ?: PluginCatalog.findById(ch?.pluginId ?: "")?.params?.firstOrNull { it.id == targetParamId }?.defaultValue
                        ?: 0.5f
                }
                MutableList(len) { initVal }
            }
            baseValues[stepIndex] = value
            val newLane = AutomationLane(channelId, targetParamId, baseValues)
            val others = pat.automationLanes.filterNot { it.channelId == channelId && it.targetParamId == targetParamId }
            pat.copy(automationLanes = others + newLane)
        }
    }

    fun clearAutomationLane(channelId: Int, targetParamId: Int) {
        updateActivePattern { pat ->
            pat.copy(
                automationLanes = pat.automationLanes.filterNot {
                    it.channelId == channelId && it.targetParamId == targetParamId
                }
            )
        }
    }

    // --- Studio Presets ---

    fun applyInstrumentPreset(channelId: Int, preset: PluginPreset) {
        val idx = channelIndexById(channelId)
        for ((pId, v) in preset.params) {
            if (idx >= 0) engine.setChannelParam(idx, pId, v)
        }
        updateChannel(channelId) { ch ->
            ch.copy(params = ch.params + preset.params)
        }
        showStatus("Пресет: ${preset.name}")
    }

    fun applyFxPreset(trackIndex: Int, slotIndex: Int, preset: PluginPreset) {
        for ((pId, v) in preset.params) {
            setMixerFxParam(trackIndex, slotIndex, pId, v)
        }
        showStatus("FX пресет: ${preset.name}")
    }

    // --- Microphone Audio Recording ---

    fun startMicRecording() {
        if (_uiState.value.isRecordingMic) return
        val started = micRecorder.start { lvl ->
            _uiState.update { it.copy(micInputLevel = lvl) }
        }
        if (!started) {
            showStatus("Не удалось открыть микрофон (проверьте разрешение)")
            return
        }
        val startMs = System.currentTimeMillis()
        _uiState.update { it.copy(isRecordingMic = true, recordingSeconds = 0f) }
        recordingTimerJob?.cancel()
        recordingTimerJob = viewModelScope.launch {
            while (isActive && _uiState.value.isRecordingMic) {
                val sec = (System.currentTimeMillis() - startMs) / 1000f
                _uiState.update { it.copy(recordingSeconds = sec) }
                delay(100L)
            }
        }
        showStatus("Запись с микрофона... Нажмите REC ещё раз для остановки")
    }

    fun stopMicRecording() {
        if (!_uiState.value.isRecordingMic) return
        recordingTimerJob?.cancel()
        _uiState.update { it.copy(isRecordingMic = false, micInputLevel = 0f) }

        viewModelScope.launch(Dispatchers.IO) {
            val wavBytes = micRecorder.stopAndBuildWav()
            if (wavBytes == null) {
                withContext(Dispatchers.Main) { showStatus("Запись слишком короткая") }
                return@launch
            }
            val proj = _uiState.value.project
            val recCount = proj.channels.count { it.name.startsWith("Mic Rec") } + 1
            val fileName = "mic_rec_${System.currentTimeMillis() % 100000}.wav"
            repository?.saveRecordedWavBytes(proj.id, fileName, wavBytes)

            withContext(Dispatchers.Main) {
                val nextId = (proj.channels.maxOfOrNull { it.id } ?: 0) + 1
                val vocalTrack = 6 // Dedicated Vocal FX Insert Track
                val vocalCh = ChannelModel(
                    id = nextId,
                    name = "Mic Rec $recCount",
                    colorHex = 0xFFEF4444,
                    pluginId = "inst.sampler",
                    mixerTrack = vocalTrack,
                    volume = 1.0f,
                    customSampleFile = fileName
                )
                val updatedChannels = proj.channels + vocalCh
                val chIdx = updatedChannels.lastIndex

                // Pre-patch crisp Vocal FX chain on Track 6 if empty
                val tracks = proj.mixerTracks.toMutableList()
                val curVocalTrack = tracks[vocalTrack]
                if (curVocalTrack.fxSlots.all { it == null }) {
                    val eqParams = PluginCatalog.findById("fx.eq5")!!.defaultParamMap().toMutableMap().apply {
                        put(0, 95f); put(1, -6f); put(9, 3500f); put(10, 3.5f); put(12, 10500f); put(13, 2.8f)
                    }
                    val compParams = PluginCatalog.findById("fx.compressor")!!.defaultParamMap().toMutableMap().apply {
                        put(0, -16f); put(1, 3.5f); put(4, 4.0f)
                    }
                    val revParams = PluginCatalog.findById("fx.reverb")!!.defaultParamMap().toMutableMap().apply {
                        put(0, 0.56f); put(2, 20f); put(4, 0.22f)
                    }
                    tracks[vocalTrack] = curVocalTrack.copy(
                        name = "Vocal",
                        fxSlots = List(DawConstants.MAX_FX_SLOTS) { s ->
                            when (s) {
                                0 -> FxSlotModel(0, "fx.eq5", false, eqParams)
                                1 -> FxSlotModel(1, "fx.compressor", false, compParams)
                                2 -> FxSlotModel(2, "fx.reverb", false, revParams)
                                else -> null
                            }
                        }
                    )
                    engine.addMixerFx(vocalTrack, 0, "fx.eq5")
                    eqParams.forEach { (k, v) -> engine.setMixerFxParam(vocalTrack, 0, k, v) }
                    engine.addMixerFx(vocalTrack, 1, "fx.compressor")
                    compParams.forEach { (k, v) -> engine.setMixerFxParam(vocalTrack, 1, k, v) }
                    engine.addMixerFx(vocalTrack, 2, "fx.reverb")
                    revParams.forEach { (k, v) -> engine.setMixerFxParam(vocalTrack, 2, k, v) }
                }

                // Trigger recorded audio on step 1 of active pattern
                val triggerNote = MidiNote(nextNoteId++, 60, 0, DawConstants.TICKS_PER_STEP, 1.0f)
                val updatedPatterns = proj.patterns.map { p ->
                    if (p.id == proj.activePatternId) {
                        p.copy(notesByChannel = p.notesByChannel + (vocalCh.id to listOf(triggerNote)))
                    } else p
                }

                val nextProj = proj.copy(channels = updatedChannels, patterns = updatedPatterns, mixerTracks = tracks)
                engine.setChannelInstrument(chIdx, vocalCh.id, vocalCh.pluginId, vocalCh.mixerTrack)
                engine.setChannelMix(chIdx, vocalCh.volume, vocalCh.pan, vocalCh.muted, vocalCh.solo)
                engine.loadWavIntoChannel(chIdx, wavBytes)
                val wave = engine.getChannelWaveform(chIdx, 96)
                engine.syncSequencer(nextProj)

                _uiState.update {
                    it.copy(
                        project = nextProj,
                        selectedChannelId = vocalCh.id,
                        samplerWaveform = wave,
                        editorTarget = EditorTarget.Instrument(vocalCh.id)
                    )
                }
                showStatus("Запись сохранена: ${vocalCh.name} (Vocal FX EQ+Comp+Reverb)")
            }
        }
    }

    // --- MIDI (.mid) & FL Studio (.flp) Import ---

    fun importMidiOrFlp(uri: Uri, targetChannelId: Int = _uiState.value.selectedChannelId) {
        val repo = repository ?: return
        viewModelScope.launch(Dispatchers.IO) {
            val read = repo.readUriBytes(uri)
            if (read == null) {
                withContext(Dispatchers.Main) { showStatus("Не удалось прочитать файл") }
                return@launch
            }
            val (name, bytes) = read
            val parsed = when {
                name.endsWith(".flp", ignoreCase = true) || (bytes.size >= 4 && String(bytes, 0, 4) == "FLhd") ->
                    MidiAndFlpImporter.parseFlp(bytes, name.substringBeforeLast('.'))
                else ->
                    MidiAndFlpImporter.parseMidi(bytes, name.substringBeforeLast('.'))
            }

            withContext(Dispatchers.Main) {
                if (parsed == null) {
                    showStatus("Файл не распознан как .mid или .flp")
                    return@withContext
                }
                parsed.bpm?.let { setBpm(it) }
                if (parsed.notes.isNotEmpty()) {
                    updateActivePattern { pat ->
                        pat.copy(
                            lengthSteps = maxOf(pat.lengthSteps, parsed.lengthSteps).coerceAtMost(64),
                            notesByChannel = pat.notesByChannel + (targetChannelId to parsed.notes)
                        )
                    }
                    showStatus("Импорт «${parsed.title}»: ${parsed.notes.size} нот" + (parsed.bpm?.let { ", ${it.toInt()} BPM" } ?: ""))
                } else {
                    showStatus("Импорт «${parsed.title}»: BPM обновлён (ноты не найдены)")
                }
            }
        }
    }

    // --- Piano Roll ---

    fun addOrUpdatePianoNote(channelId: Int, pitch: Int, startTick: Int, durationTicks: Int, velocity: Float = 0.85f) {
        val p = pitch.coerceIn(24, 108)
        val dur = durationTicks.coerceAtLeast(6)
        updateActivePattern { pat ->
            val maxTick = pat.lengthSteps * DawConstants.TICKS_PER_STEP
            val sTick = startTick.coerceIn(0, (maxTick - 6).coerceAtLeast(0))
            val current = pat.notesByChannel[channelId].orEmpty()
            val newNote = MidiNote(nextNoteId++, p, sTick, dur, velocity.coerceIn(0.05f, 1f))
            pat.copy(notesByChannel = pat.notesByChannel + (channelId to (current + newNote)))
        }
        previewNoteOn(p, velocity, channelId)
        viewModelScope.launch {
            delay(140L)
            previewNoteOff(p, channelId)
        }
    }

    fun deletePianoNote(channelId: Int, noteId: Long) {
        updateActivePattern { pat ->
            val current = pat.notesByChannel[channelId].orEmpty()
            pat.copy(notesByChannel = pat.notesByChannel + (channelId to current.filterNot { it.id == noteId }))
        }
    }

    fun updatePianoNote(channelId: Int, note: MidiNote) {
        updateActivePattern { pat ->
            val current = pat.notesByChannel[channelId].orEmpty()
            val next = current.map { if (it.id == note.id) note else it }
            pat.copy(notesByChannel = pat.notesByChannel + (channelId to next))
        }
    }

    fun clearChannelNotesInPattern(channelId: Int) {
        updateActivePattern { pat ->
            pat.copy(notesByChannel = pat.notesByChannel - channelId)
        }
    }

    // --- Playlist ---

    fun togglePlaylistClip(trackIndex: Int, barIndex: Int) {
        val proj = _uiState.value.project
        val existing = proj.playlistClips.firstOrNull {
            it.trackIndex == trackIndex && barIndex in it.startBar until (it.startBar + it.lengthBars)
        }
        val nextClips = if (existing != null) {
            proj.playlistClips.filterNot { it.id == existing.id }
        } else {
            val pat = proj.activePattern()
            val bars = (pat.lengthSteps / 16).coerceAtLeast(1)
            proj.playlistClips + PlaylistClip(
                id = nextClipId++,
                trackIndex = trackIndex,
                patternId = pat.id,
                startBar = barIndex,
                lengthBars = bars
            )
        }
        val updated = proj.copy(playlistClips = nextClips)
        _uiState.update { it.copy(project = updated) }
        engine.syncSequencer(updated)
    }

    // --- Channels & Instruments ---

    fun addChannel(pluginId: String, drumPresetIndex: Int = 0) {
        val proj = _uiState.value.project
        if (proj.channels.size >= 24) {
            showStatus("Достигнут лимит каналов (24)")
            return
        }
        val spec = PluginCatalog.findById(pluginId) ?: return
        val nextId = (proj.channels.maxOfOrNull { it.id } ?: 0) + 1
        val color = channelColors[(nextId - 1) % channelColors.size]
        val mixerTrack = ((nextId - 1) % 16) + 1
        val label = if (pluginId == "inst.sampler") {
            PluginCatalog.builtInDrums.getOrElse(drumPresetIndex) { spec.name }
        } else {
            "${spec.shortName} $nextId"
        }

        val ch = ChannelModel(
            id = nextId,
            name = label,
            colorHex = color,
            pluginId = pluginId,
            mixerTrack = mixerTrack,
            builtInDrumIndex = drumPresetIndex
        )
        val updated = proj.copy(channels = proj.channels + ch)
        val chIdx = updated.channels.lastIndex
        engine.setChannelInstrument(chIdx, ch.id, ch.pluginId, ch.mixerTrack)
        engine.setChannelMix(chIdx, ch.volume, ch.pan, ch.muted, ch.solo)
        if (pluginId == "inst.sampler") {
            engine.loadBuiltInDrum(chIdx, drumPresetIndex)
        }
        _uiState.update { it.copy(project = updated, selectedChannelId = ch.id) }
        engine.syncSequencer(updated)
        showStatus("Добавлен инструмент: ${ch.name}")
    }

    fun removeChannel(channelId: Int) {
        val proj = _uiState.value.project
        if (proj.channels.size <= 1) return
        val updated = proj.copy(
            channels = proj.channels.filterNot { it.id == channelId },
            patterns = proj.patterns.map { it.copy(notesByChannel = it.notesByChannel - channelId) }
        )
        val nextSel = updated.channels.first().id
        val closeEditor = (_uiState.value.editorTarget as? EditorTarget.Instrument)?.channelId == channelId
        _uiState.update {
            it.copy(
                project = updated,
                selectedChannelId = if (it.selectedChannelId == channelId) nextSel else it.selectedChannelId,
                editorTarget = if (closeEditor) null else it.editorTarget
            )
        }
        loadFullProjectIntoEngine(updated)
    }

    fun updateChannelMix(channelId: Int, volume: Float? = null, pan: Float? = null, muted: Boolean? = null, solo: Boolean? = null) {
        updateChannel(channelId) { ch ->
            val next = ch.copy(
                volume = (volume ?: ch.volume).coerceIn(0f, 1.5f),
                pan = (pan ?: ch.pan).coerceIn(-1f, 1f),
                muted = muted ?: ch.muted,
                solo = solo ?: ch.solo
            )
            val idx = channelIndexById(channelId)
            if (idx >= 0) engine.setChannelMix(idx, next.volume, next.pan, next.muted, next.solo)
            next
        }
    }

    fun setChannelMixerTrack(channelId: Int, mixerTrack: Int) {
        val track = mixerTrack.coerceIn(0, DawConstants.NUM_MIXER_TRACKS - 1)
        updateChannel(channelId) { ch ->
            val idx = channelIndexById(channelId)
            if (idx >= 0) engine.setChannelMixerTrack(idx, track)
            ch.copy(mixerTrack = track)
        }
    }

    fun setChannelPluginParam(channelId: Int, paramId: Int, value: Float) {
        val idx = channelIndexById(channelId)
        if (idx >= 0) engine.setChannelParam(idx, paramId, value)
        updateChannel(channelId) { ch ->
            ch.copy(params = ch.params + (paramId to value))
        }
    }

    fun selectBuiltInDrum(channelId: Int, drumIndex: Int) {
        val idx = channelIndexById(channelId)
        if (idx < 0) return
        if (engine.loadBuiltInDrum(idx, drumIndex)) {
            val wave = engine.getChannelWaveform(idx, 96)
            val drumName = PluginCatalog.builtInDrums.getOrElse(drumIndex) { "Drum" }
            updateChannel(channelId) { ch ->
                ch.copy(name = drumName, builtInDrumIndex = drumIndex, customSampleFile = null)
            }
            _uiState.update { it.copy(samplerWaveform = wave) }
            previewNoteOn(60, 0.9f, channelId)
        }
    }

    fun importWavForChannel(channelId: Int, uri: Uri) {
        val repo = repository ?: return
        val projId = _uiState.value.project.id
        viewModelScope.launch(Dispatchers.IO) {
            val imported = repo.importFileIntoProject(projId, uri, "wav")
            if (imported == null) {
                withContext(Dispatchers.Main) { showStatus("Не удалось прочитать .wav файл") }
                return@launch
            }
            val (fileName, bytes) = imported
            val chIdx = channelIndexById(channelId)
            val ok = chIdx >= 0 && engine.loadWavIntoChannel(chIdx, bytes)
            withContext(Dispatchers.Main) {
                if (ok) {
                    val wave = engine.getChannelWaveform(chIdx, 96)
                    updateChannel(channelId) { ch ->
                        ch.copy(name = fileName.substringBeforeLast('.').take(16), customSampleFile = fileName)
                    }
                    _uiState.update { it.copy(samplerWaveform = wave) }
                    previewNoteOn(60, 0.9f, channelId)
                    showStatus("Загружен WAV: $fileName")
                } else {
                    showStatus("Неподдерживаемый формат WAV")
                }
            }
        }
    }

    fun importSf2ForChannel(channelId: Int, uri: Uri) {
        val repo = repository ?: return
        val projId = _uiState.value.project.id
        viewModelScope.launch(Dispatchers.IO) {
            val imported = repo.importFileIntoProject(projId, uri, "sf2")
            if (imported == null) {
                withContext(Dispatchers.Main) { showStatus("Не удалось прочитать .sf2 файл") }
                return@launch
            }
            val (fileName, bytes) = imported
            val chIdx = channelIndexById(channelId)
            val presets = if (chIdx >= 0) engine.loadSf2IntoChannel(chIdx, bytes) else null
            withContext(Dispatchers.Main) {
                if (!presets.isNullOrEmpty()) {
                    updateChannel(channelId) { ch ->
                        ch.copy(
                            name = fileName.substringBeforeLast('.').take(16),
                            sf2File = fileName,
                            sf2PresetIndex = 0,
                            sf2PresetNames = presets
                        )
                    }
                    showStatus("SoundFont загружен: ${presets.size} пресетов")
                } else {
                    showStatus("Ошибка разбора .sf2 SoundFont")
                }
            }
        }
    }

    fun selectSf2Preset(channelId: Int, presetIndex: Int) {
        val idx = channelIndexById(channelId)
        if (idx >= 0) engine.setSf2Preset(idx, presetIndex)
        updateChannel(channelId) { ch -> ch.copy(sf2PresetIndex = presetIndex) }
    }

    // --- Mixer & FX Slots ---

    fun updateMixerTrack(
        trackIndex: Int,
        volume: Float? = null,
        pan: Float? = null,
        stereoWidth: Float? = null,
        muted: Boolean? = null,
        solo: Boolean? = null
    ) {
        _uiState.update { state ->
            val tracks = state.project.mixerTracks.toMutableList()
            val cur = tracks.getOrNull(trackIndex) ?: return@update state
            val next = cur.copy(
                volume = (volume ?: cur.volume).coerceIn(0f, 1.5f),
                pan = (pan ?: cur.pan).coerceIn(-1f, 1f),
                stereoWidth = (stereoWidth ?: cur.stereoWidth).coerceIn(0f, 2f),
                muted = muted ?: cur.muted,
                solo = solo ?: cur.solo
            )
            tracks[trackIndex] = next
            engine.setMixerTrackMix(trackIndex, next.volume, next.pan, next.stereoWidth, next.muted, next.solo)
            state.copy(project = state.project.copy(mixerTracks = tracks))
        }
    }

    fun addMixerFx(trackIndex: Int, slotIndex: Int, pluginId: String) {
        val spec = PluginCatalog.findById(pluginId) ?: return
        if (!engine.addMixerFx(trackIndex, slotIndex, pluginId)) return
        val newSlot = FxSlotModel(slotIndex = slotIndex, pluginId = pluginId, bypassed = false, params = spec.defaultParamMap())
        _uiState.update { state ->
            val tracks = state.project.mixerTracks.toMutableList()
            val cur = tracks.getOrNull(trackIndex) ?: return@update state
            val slots = cur.fxSlots.toMutableList()
            slots[slotIndex] = newSlot
            tracks[trackIndex] = cur.copy(fxSlots = slots)
            state.copy(project = state.project.copy(mixerTracks = tracks))
        }
        openFxEditor(trackIndex, slotIndex)
    }

    fun removeMixerFx(trackIndex: Int, slotIndex: Int) {
        engine.removeMixerFx(trackIndex, slotIndex)
        _uiState.update { state ->
            val tracks = state.project.mixerTracks.toMutableList()
            val cur = tracks.getOrNull(trackIndex) ?: return@update state
            val slots = cur.fxSlots.toMutableList()
            slots[slotIndex] = null
            tracks[trackIndex] = cur.copy(fxSlots = slots)
            val close = (state.editorTarget as? EditorTarget.MixerFx)?.let {
                it.trackIndex == trackIndex && it.slotIndex == slotIndex
            } == true
            state.copy(
                project = state.project.copy(mixerTracks = tracks),
                editorTarget = if (close) null else state.editorTarget
            )
        }
    }

    fun moveMixerFx(trackIndex: Int, fromSlot: Int, toSlot: Int) {
        if (fromSlot !in 0 until DawConstants.MAX_FX_SLOTS || toSlot !in 0 until DawConstants.MAX_FX_SLOTS) return
        if (fromSlot == toSlot) return
        engine.moveMixerFx(trackIndex, fromSlot, toSlot)
        _uiState.update { state ->
            val tracks = state.project.mixerTracks.toMutableList()
            val cur = tracks.getOrNull(trackIndex) ?: return@update state
            val slots = cur.fxSlots.toMutableList()
            val a = slots[fromSlot]?.copy(slotIndex = toSlot)
            val b = slots[toSlot]?.copy(slotIndex = fromSlot)
            slots[fromSlot] = b
            slots[toSlot] = a
            tracks[trackIndex] = cur.copy(fxSlots = slots)
            state.copy(project = state.project.copy(mixerTracks = tracks))
        }
    }

    fun toggleMixerFxBypass(trackIndex: Int, slotIndex: Int) {
        val curSlot = _uiState.value.project.mixerTracks.getOrNull(trackIndex)?.fxSlots?.getOrNull(slotIndex) ?: return
        val nextBypass = !curSlot.bypassed
        engine.setMixerFxBypass(trackIndex, slotIndex, nextBypass)
        _uiState.update { state ->
            val tracks = state.project.mixerTracks.toMutableList()
            val cur = tracks[trackIndex]
            val slots = cur.fxSlots.toMutableList()
            slots[slotIndex] = curSlot.copy(bypassed = nextBypass)
            tracks[trackIndex] = cur.copy(fxSlots = slots)
            state.copy(project = state.project.copy(mixerTracks = tracks))
        }
    }

    fun setMixerFxParam(trackIndex: Int, slotIndex: Int, paramId: Int, value: Float) {
        engine.setMixerFxParam(trackIndex, slotIndex, paramId, value)
        val curSlot = _uiState.value.project.mixerTracks.getOrNull(trackIndex)?.fxSlots?.getOrNull(slotIndex) ?: return
        val eqCurve = if (curSlot.pluginId == "fx.eq5") engine.getEqCurve(trackIndex, slotIndex, 64) else _uiState.value.eqCurveDb
        _uiState.update { state ->
            val tracks = state.project.mixerTracks.toMutableList()
            val cur = tracks[trackIndex]
            val slots = cur.fxSlots.toMutableList()
            slots[slotIndex] = curSlot.copy(params = curSlot.params + (paramId to value))
            tracks[trackIndex] = cur.copy(fxSlots = slots)
            state.copy(project = state.project.copy(mixerTracks = tracks), eqCurveDb = eqCurve)
        }
    }

    // --- Project Save / Load / Export WAV ---

    fun renameProject(newName: String) {
        val clean = newName.trim().ifEmpty { "Untitled" }
        _uiState.update { it.copy(project = it.project.copy(name = clean)) }
    }

    fun newEmptyProject() {
        stopPlayback()
        val fresh = DemoProjectFactory.createEmptyProject()
        _uiState.update { it.copy(project = fresh, selectedChannelId = fresh.channels.first().id, editorTarget = null) }
        loadFullProjectIntoEngine(fresh)
        showStatus("Создан новый проект")
    }

    fun loadDemoProject() {
        stopPlayback()
        val demo = DemoProjectFactory.createStarterProject()
        _uiState.update { it.copy(project = demo, selectedChannelId = demo.channels.first().id, editorTarget = null) }
        loadFullProjectIntoEngine(demo)
        showStatus("Загружен демо-проект")
    }

    fun saveCurrentProject() {
        val repo = repository ?: return
        val proj = _uiState.value.project
        viewModelScope.launch(Dispatchers.IO) {
            val ok = repo.saveProject(proj)
            val list = repo.listSavedProjects()
            withContext(Dispatchers.Main) {
                _uiState.update { it.copy(savedProjects = list) }
                showStatus(if (ok) "Проект «${proj.name}» сохранён" else "Ошибка сохранения")
            }
        }
    }

    fun loadSavedProject(projectId: String) {
        val repo = repository ?: return
        stopPlayback()
        viewModelScope.launch(Dispatchers.IO) {
            val loaded = repo.loadProject(projectId)
            withContext(Dispatchers.Main) {
                if (loaded != null) {
                    _uiState.update {
                        it.copy(
                            project = loaded,
                            selectedChannelId = loaded.channels.firstOrNull()?.id ?: 1,
                            editorTarget = null
                        )
                    }
                    loadFullProjectIntoEngine(loaded)
                    showStatus("Загружен проект «${loaded.name}»")
                } else {
                    showStatus("Не удалось загрузить проект")
                }
            }
        }
    }

    fun refreshSavedProjects() {
        val repo = repository ?: return
        viewModelScope.launch(Dispatchers.IO) {
            val list = repo.listSavedProjects()
            withContext(Dispatchers.Main) {
                _uiState.update { it.copy(savedProjects = list) }
            }
        }
    }

    fun exportWav(songMode: Boolean) {
        val repo = repository ?: return
        val proj = _uiState.value.project
        if (_uiState.value.isExporting) return
        stopPlayback()
        _uiState.update { it.copy(isExporting = true) }

        viewModelScope.launch(Dispatchers.IO) {
            val bars = if (songMode) {
                (proj.playlistClips.maxOfOrNull { it.startBar + it.lengthBars } ?: 4).coerceAtLeast(1)
            } else {
                (proj.activePattern().lengthSteps / 16).coerceAtLeast(1)
            }
            val safeTitle = proj.name.replace(Regex("[^A-Za-z0-9_-]"), "_").ifEmpty { "PocketFL_Mix" }
            val fileName = "${safeTitle}_${System.currentTimeMillis() % 10000}.wav"
            val tempFile = repo.getTempExportFile(fileName)
            val rendered = engine.exportWav(tempFile.absolutePath, bars, songMode)
            val publishedPath = if (rendered) repo.publishWavToMusicFolder(tempFile, fileName) else null
            tempFile.delete()

            withContext(Dispatchers.Main) {
                _uiState.update { it.copy(isExporting = false) }
                if (publishedPath != null) {
                    showStatus("Экспорт WAV готов: $publishedPath")
                } else {
                    showStatus("Ошибка экспорта WAV")
                }
            }
        }
    }

    // --- Internal helpers ---

    private fun channelIndexById(channelId: Int): Int =
        _uiState.value.project.channels.indexOfFirst { it.id == channelId }

    private fun updateChannel(channelId: Int, transform: (ChannelModel) -> ChannelModel) {
        _uiState.update { state ->
            val nextChannels = state.project.channels.map { if (it.id == channelId) transform(it) else it }
            state.copy(project = state.project.copy(channels = nextChannels))
        }
    }

    private fun updateActivePattern(transform: (PatternModel) -> PatternModel) {
        var updatedProject: DawProject? = null
        _uiState.update { state ->
            val activeId = state.project.activePatternId
            val nextPatterns = state.project.patterns.map { if (it.id == activeId) transform(it) else it }
            val proj = state.project.copy(patterns = nextPatterns)
            updatedProject = proj
            state.copy(project = proj)
        }
        updatedProject?.let { engine.syncSequencer(it) }
    }

    private fun loadFullProjectIntoEngine(project: DawProject) {
        engine.clearChannels()
        engine.setBpm(project.bpm)
        engine.setSwing(project.swing)

        project.channels.forEachIndexed { idx, ch ->
            engine.setChannelInstrument(idx, ch.id, ch.pluginId, ch.mixerTrack)
            engine.setChannelMix(idx, ch.volume, ch.pan, ch.muted, ch.solo)
            if (ch.pluginId == "inst.sampler") {
                val customBytes = ch.customSampleFile?.let { repository?.readProjectAssetBytes(project.id, it) }
                if (customBytes != null) {
                    engine.loadWavIntoChannel(idx, customBytes)
                } else {
                    engine.loadBuiltInDrum(idx, ch.builtInDrumIndex)
                }
            } else if (ch.pluginId == "inst.sf2" && ch.sf2File != null) {
                val sf2Bytes = repository?.readProjectAssetBytes(project.id, ch.sf2File)
                if (sf2Bytes != null) {
                    val presets = engine.loadSf2IntoChannel(idx, sf2Bytes)
                    if (!presets.isNullOrEmpty()) {
                        engine.setSf2Preset(idx, ch.sf2PresetIndex)
                        updateChannel(ch.id) { it.copy(sf2PresetNames = presets) }
                    }
                }
            }
            for ((pId, pVal) in ch.params) {
                engine.setChannelParam(idx, pId, pVal)
            }
        }

        for (track in project.mixerTracks) {
            engine.setMixerTrackMix(track.index, track.volume, track.pan, track.stereoWidth, track.muted, track.solo)
            for (slotIdx in 0 until DawConstants.MAX_FX_SLOTS) {
                val slot = track.fxSlots.getOrNull(slotIdx)
                if (slot != null) {
                    engine.addMixerFx(track.index, slotIdx, slot.pluginId)
                    engine.setMixerFxBypass(track.index, slotIdx, slot.bypassed)
                    for ((pId, pVal) in slot.params) {
                        engine.setMixerFxParam(track.index, slotIdx, pId, pVal)
                    }
                } else {
                    engine.removeMixerFx(track.index, slotIdx)
                }
            }
        }

        engine.syncSequencer(project)
    }
}
