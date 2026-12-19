package com.pocketfl.daw.audio

import com.pocketfl.daw.model.DawConstants
import com.pocketfl.daw.model.DawProject

class NativeAudioBridge : AudioEngineClient {

    companion object {
        init {
            System.loadLibrary("pocketfl_engine")
        }
    }

    private var handle: Long = nativeCreate()
    private val telemetryScratch = FloatArray(36)
    private val scopeScratch = FloatArray(64)
    private val spectrumScratch = FloatArray(32)

    override fun start(): Boolean = if (handle != 0L) nativeStart(handle) else false

    override fun stop() {
        if (handle != 0L) nativeStop(handle)
    }

    override fun release() {
        if (handle != 0L) {
            nativeStop(handle)
            nativeDestroy(handle)
            handle = 0L
        }
    }

    override fun setPlaying(playing: Boolean) {
        if (handle != 0L) nativeSetPlaying(handle, playing)
    }

    override fun setSongMode(songMode: Boolean) {
        if (handle != 0L) nativeSetSongMode(handle, songMode)
    }

    override fun setBpm(bpm: Float) {
        if (handle != 0L) nativeSetBpm(handle, bpm)
    }

    override fun setSwing(swing: Float) {
        if (handle != 0L) nativeSetSwing(handle, swing)
    }

    override fun setMetronome(enabled: Boolean) {
        if (handle != 0L) nativeSetMetronome(handle, enabled)
    }

    override fun seekTick(tick: Double) {
        if (handle != 0L) nativeSeekTick(handle, tick)
    }

    override fun previewNoteOn(channelIndex: Int, midiNote: Int, velocity: Float) {
        if (handle != 0L) nativePreviewNoteOn(handle, channelIndex, midiNote, velocity)
    }

    override fun previewNoteOff(channelIndex: Int, midiNote: Int) {
        if (handle != 0L) nativePreviewNoteOff(handle, channelIndex, midiNote)
    }

    override fun allNotesOff() {
        if (handle != 0L) nativeAllNotesOff(handle)
    }

    override fun clearChannels() {
        if (handle != 0L) nativeClearChannels(handle)
    }

    override fun setChannelInstrument(channelIndex: Int, channelId: Int, pluginId: String, mixerTrack: Int): Boolean =
        handle != 0L && nativeSetChannelInstrument(handle, channelIndex, channelId, pluginId, mixerTrack)

    override fun removeChannel(channelIndex: Int) {
        if (handle != 0L) nativeRemoveChannel(handle, channelIndex)
    }

    override fun setChannelMixerTrack(channelIndex: Int, mixerTrack: Int) {
        if (handle != 0L) nativeSetChannelMixerTrack(handle, channelIndex, mixerTrack)
    }

    override fun setChannelMix(channelIndex: Int, volume: Float, pan: Float, muted: Boolean, solo: Boolean) {
        if (handle != 0L) nativeSetChannelMix(handle, channelIndex, volume, pan, muted, solo)
    }

    override fun setChannelParam(channelIndex: Int, paramId: Int, value: Float) {
        if (handle != 0L) nativeSetChannelParam(handle, channelIndex, paramId, value)
    }

    override fun loadWavIntoChannel(channelIndex: Int, wavBytes: ByteArray): Boolean =
        handle != 0L && nativeLoadWavIntoChannel(handle, channelIndex, wavBytes)

    override fun loadBuiltInDrum(channelIndex: Int, drumPresetIndex: Int): Boolean =
        handle != 0L && nativeLoadBuiltInDrum(handle, channelIndex, drumPresetIndex)

    override fun loadSf2IntoChannel(channelIndex: Int, sf2Bytes: ByteArray): List<String>? =
        if (handle != 0L) nativeLoadSf2IntoChannel(handle, channelIndex, sf2Bytes)?.toList() else null

    override fun setSf2Preset(channelIndex: Int, presetIndex: Int) {
        if (handle != 0L) nativeSetSf2Preset(handle, channelIndex, presetIndex)
    }

    override fun getChannelWaveform(channelIndex: Int, numPoints: Int): FloatArray =
        if (handle != 0L) nativeGetChannelWaveform(handle, channelIndex, numPoints) else FloatArray(0)

    override fun setMixerTrackMix(
        trackIndex: Int,
        volume: Float,
        pan: Float,
        stereoWidth: Float,
        muted: Boolean,
        solo: Boolean
    ) {
        if (handle != 0L) nativeSetMixerTrackMix(handle, trackIndex, volume, pan, stereoWidth, muted, solo)
    }

    override fun addMixerFx(trackIndex: Int, slotIndex: Int, pluginId: String): Boolean =
        handle != 0L && nativeAddMixerFx(handle, trackIndex, slotIndex, pluginId)

    override fun removeMixerFx(trackIndex: Int, slotIndex: Int) {
        if (handle != 0L) nativeRemoveMixerFx(handle, trackIndex, slotIndex)
    }

    override fun moveMixerFx(trackIndex: Int, fromSlot: Int, toSlot: Int) {
        if (handle != 0L) nativeMoveMixerFx(handle, trackIndex, fromSlot, toSlot)
    }

    override fun setMixerFxBypass(trackIndex: Int, slotIndex: Int, bypassed: Boolean) {
        if (handle != 0L) nativeSetMixerFxBypass(handle, trackIndex, slotIndex, bypassed)
    }

    override fun setMixerFxParam(trackIndex: Int, slotIndex: Int, paramId: Int, value: Float) {
        if (handle != 0L) nativeSetMixerFxParam(handle, trackIndex, slotIndex, paramId, value)
    }

    override fun getEqCurve(trackIndex: Int, slotIndex: Int, numPoints: Int): FloatArray =
        if (handle != 0L) nativeGetEqCurve(handle, trackIndex, slotIndex, numPoints) else FloatArray(0)

    override fun syncSequencer(project: DawProject) {
        if (handle == 0L) return
        val channelIdToIdx = project.channels.mapIndexed { idx, ch -> ch.id to idx }.toMap()

        val patternIds = IntArray(project.patterns.size) { project.patterns[it].id }
        val patternLengths = IntArray(project.patterns.size) { project.patterns[it].lengthSteps * DawConstants.TICKS_PER_STEP }

        val nPat = ArrayList<Int>(128)
        val nCh = ArrayList<Int>(128)
        val nPitch = ArrayList<Int>(128)
        val nStart = ArrayList<Int>(128)
        val nDur = ArrayList<Int>(128)
        val nVel = ArrayList<Float>(128)

        for (pat in project.patterns) {
            for ((chId, notes) in pat.notesByChannel) {
                val chIdx = channelIdToIdx[chId] ?: continue
                for (note in notes) {
                    nPat.add(pat.id)
                    nCh.add(chIdx)
                    nPitch.add(note.pitch)
                    nStart.add(note.startTick)
                    nDur.add(note.durationTicks)
                    nVel.add(note.velocity)
                }
            }
        }

        val maxClipEndBar = project.playlistClips.maxOfOrNull { it.startBar + it.lengthBars } ?: 4
        val songLengthTicks = maxOf(4, maxClipEndBar) * DawConstants.TICKS_PER_BAR

        val cPat = IntArray(project.playlistClips.size) { project.playlistClips[it].patternId }
        val cStart = IntArray(project.playlistClips.size) { project.playlistClips[it].startBar * DawConstants.TICKS_PER_BAR }
        val cLen = IntArray(project.playlistClips.size) { project.playlistClips[it].lengthBars * DawConstants.TICKS_PER_BAR }

        val aPat = ArrayList<Int>()
        val aCh = ArrayList<Int>()
        val aParam = ArrayList<Int>()
        val aCounts = ArrayList<Int>()
        val aVals = ArrayList<Float>()
        for (pat in project.patterns) {
            for (lane in pat.automationLanes) {
                val chIdx = channelIdToIdx[lane.channelId] ?: continue
                if (lane.values.isEmpty()) continue
                aPat.add(pat.id)
                aCh.add(chIdx)
                aParam.add(lane.targetParamId)
                aCounts.add(lane.values.size)
                for (v in lane.values) aVals.add(v)
            }
        }

        nativeUpdateSequencer(
            handle,
            project.activePatternId,
            songLengthTicks,
            patternIds,
            patternLengths,
            nPat.toIntArray(),
            nCh.toIntArray(),
            nPitch.toIntArray(),
            nStart.toIntArray(),
            nDur.toIntArray(),
            nVel.toFloatArray(),
            cPat,
            cStart,
            cLen,
            aPat.toIntArray(),
            aCh.toIntArray(),
            aParam.toIntArray(),
            aCounts.toIntArray(),
            aVals.toFloatArray()
        )
    }

    override fun pollTelemetry(): AudioTelemetry {
        if (handle == 0L) return AudioTelemetry()
        nativePollTelemetry(handle, telemetryScratch)
        nativeGetScopeAndSpectrum(handle, scopeScratch, spectrumScratch)
        val pL = FloatArray(17) { telemetryScratch[2 + it] }
        val pR = FloatArray(17) { telemetryScratch[19 + it] }
        return AudioTelemetry(
            playheadTick = telemetryScratch[0],
            cpuLoadPercent = telemetryScratch[1],
            peakL = pL,
            peakR = pR,
            scope = scopeScratch.copyOf(),
            spectrum = spectrumScratch.copyOf()
        )
    }

    override fun exportWav(outputPath: String, numBars: Int, songMode: Boolean): Boolean =
        handle != 0L && nativeExportWav(handle, outputPath, numBars, songMode)

    private external fun nativeCreate(): Long
    private external fun nativeDestroy(handle: Long)
    private external fun nativeStart(handle: Long): Boolean
    private external fun nativeStop(handle: Long)
    private external fun nativeSetPlaying(handle: Long, playing: Boolean)
    private external fun nativeSetSongMode(handle: Long, songMode: Boolean)
    private external fun nativeSetBpm(handle: Long, bpm: Float)
    private external fun nativeSetSwing(handle: Long, swing: Float)
    private external fun nativeSetMetronome(handle: Long, enabled: Boolean)
    private external fun nativeSeekTick(handle: Long, tick: Double)
    private external fun nativePreviewNoteOn(handle: Long, channelIndex: Int, midiNote: Int, velocity: Float)
    private external fun nativePreviewNoteOff(handle: Long, channelIndex: Int, midiNote: Int)
    private external fun nativeAllNotesOff(handle: Long)
    private external fun nativeClearChannels(handle: Long)
    private external fun nativeSetChannelInstrument(handle: Long, channelIndex: Int, channelId: Int, pluginId: String, mixerTrack: Int): Boolean
    private external fun nativeRemoveChannel(handle: Long, channelIndex: Int)
    private external fun nativeSetChannelMixerTrack(handle: Long, channelIndex: Int, mixerTrack: Int)
    private external fun nativeSetChannelMix(handle: Long, channelIndex: Int, volume: Float, pan: Float, muted: Boolean, solo: Boolean)
    private external fun nativeSetChannelParam(handle: Long, channelIndex: Int, paramId: Int, value: Float)
    private external fun nativeLoadWavIntoChannel(handle: Long, channelIndex: Int, wavBytes: ByteArray): Boolean
    private external fun nativeLoadBuiltInDrum(handle: Long, channelIndex: Int, drumPresetIndex: Int): Boolean
    private external fun nativeLoadSf2IntoChannel(handle: Long, channelIndex: Int, sf2Bytes: ByteArray): Array<String>?
    private external fun nativeSetSf2Preset(handle: Long, channelIndex: Int, presetIndex: Int)
    private external fun nativeGetChannelWaveform(handle: Long, channelIndex: Int, numPoints: Int): FloatArray
    private external fun nativeSetMixerTrackMix(handle: Long, trackIndex: Int, volume: Float, pan: Float, stereoWidth: Float, muted: Boolean, solo: Boolean)
    private external fun nativeAddMixerFx(handle: Long, trackIndex: Int, slotIndex: Int, pluginId: String): Boolean
    private external fun nativeRemoveMixerFx(handle: Long, trackIndex: Int, slotIndex: Int)
    private external fun nativeMoveMixerFx(handle: Long, trackIndex: Int, fromSlot: Int, toSlot: Int)
    private external fun nativeSetMixerFxBypass(handle: Long, trackIndex: Int, slotIndex: Int, bypassed: Boolean)
    private external fun nativeSetMixerFxParam(handle: Long, trackIndex: Int, slotIndex: Int, paramId: Int, value: Float)
    private external fun nativeGetEqCurve(handle: Long, trackIndex: Int, slotIndex: Int, numPoints: Int): FloatArray
    private external fun nativeUpdateSequencer(
        handle: Long,
        activePatternId: Int,
        songLengthTicks: Int,
        patternIds: IntArray,
        patternLengths: IntArray,
        notePatternIds: IntArray,
        noteChannels: IntArray,
        notePitches: IntArray,
        noteStarts: IntArray,
        noteDurations: IntArray,
        noteVelocities: FloatArray,
        clipPatternIds: IntArray,
        clipStarts: IntArray,
        clipLengths: IntArray,
        autoPatternIds: IntArray,
        autoChannels: IntArray,
        autoParamIds: IntArray,
        autoStepCounts: IntArray,
        autoValuesFlat: FloatArray
    )
    private external fun nativeGetScopeAndSpectrum(handle: Long, outScope64: FloatArray, outSpectrum32: FloatArray)
    private external fun nativePollTelemetry(handle: Long, outBuffer: FloatArray)
    private external fun nativeExportWav(handle: Long, outputPath: String, numBars: Int, songMode: Boolean): Boolean
}
