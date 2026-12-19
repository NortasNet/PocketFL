package com.pocketfl.daw.audio

import com.pocketfl.daw.model.DawProject

data class AudioTelemetry(
    val playheadTick: Float = 0f,
    val cpuLoadPercent: Float = 0f,
    val peakL: FloatArray = FloatArray(17),
    val peakR: FloatArray = FloatArray(17),
    val scope: FloatArray = FloatArray(64),
    val spectrum: FloatArray = FloatArray(32)
)

interface AudioEngineClient {
    fun start(): Boolean
    fun stop()
    fun release()

    fun setPlaying(playing: Boolean)
    fun setSongMode(songMode: Boolean)
    fun setBpm(bpm: Float)
    fun setSwing(swing: Float)
    fun setMetronome(enabled: Boolean)
    fun seekTick(tick: Double)

    fun previewNoteOn(channelIndex: Int, midiNote: Int, velocity: Float)
    fun previewNoteOff(channelIndex: Int, midiNote: Int)
    fun allNotesOff()

    fun clearChannels()
    fun setChannelInstrument(channelIndex: Int, channelId: Int, pluginId: String, mixerTrack: Int): Boolean
    fun removeChannel(channelIndex: Int)
    fun setChannelMixerTrack(channelIndex: Int, mixerTrack: Int)
    fun setChannelMix(channelIndex: Int, volume: Float, pan: Float, muted: Boolean, solo: Boolean)
    fun setChannelParam(channelIndex: Int, paramId: Int, value: Float)
    fun loadWavIntoChannel(channelIndex: Int, wavBytes: ByteArray): Boolean
    fun loadBuiltInDrum(channelIndex: Int, drumPresetIndex: Int): Boolean
    fun loadSf2IntoChannel(channelIndex: Int, sf2Bytes: ByteArray): List<String>?
    fun setSf2Preset(channelIndex: Int, presetIndex: Int)
    fun getChannelWaveform(channelIndex: Int, numPoints: Int): FloatArray

    fun setMixerTrackMix(trackIndex: Int, volume: Float, pan: Float, stereoWidth: Float, muted: Boolean, solo: Boolean)
    fun addMixerFx(trackIndex: Int, slotIndex: Int, pluginId: String): Boolean
    fun removeMixerFx(trackIndex: Int, slotIndex: Int)
    fun moveMixerFx(trackIndex: Int, fromSlot: Int, toSlot: Int)
    fun setMixerFxBypass(trackIndex: Int, slotIndex: Int, bypassed: Boolean)
    fun setMixerFxParam(trackIndex: Int, slotIndex: Int, paramId: Int, value: Float)
    fun getEqCurve(trackIndex: Int, slotIndex: Int, numPoints: Int): FloatArray

    fun syncSequencer(project: DawProject)
    fun pollTelemetry(): AudioTelemetry
    fun exportWav(outputPath: String, numBars: Int, songMode: Boolean): Boolean
}

class NoOpAudioEngineClient : AudioEngineClient {
    override fun start(): Boolean = true
    override fun stop() {}
    override fun release() {}
    override fun setPlaying(playing: Boolean) {}
    override fun setSongMode(songMode: Boolean) {}
    override fun setBpm(bpm: Float) {}
    override fun setSwing(swing: Float) {}
    override fun setMetronome(enabled: Boolean) {}
    override fun seekTick(tick: Double) {}
    override fun previewNoteOn(channelIndex: Int, midiNote: Int, velocity: Float) {}
    override fun previewNoteOff(channelIndex: Int, midiNote: Int) {}
    override fun allNotesOff() {}
    override fun clearChannels() {}
    override fun setChannelInstrument(channelIndex: Int, channelId: Int, pluginId: String, mixerTrack: Int): Boolean = true
    override fun removeChannel(channelIndex: Int) {}
    override fun setChannelMixerTrack(channelIndex: Int, mixerTrack: Int) {}
    override fun setChannelMix(channelIndex: Int, volume: Float, pan: Float, muted: Boolean, solo: Boolean) {}
    override fun setChannelParam(channelIndex: Int, paramId: Int, value: Float) {}
    override fun loadWavIntoChannel(channelIndex: Int, wavBytes: ByteArray): Boolean = true
    override fun loadBuiltInDrum(channelIndex: Int, drumPresetIndex: Int): Boolean = true
    override fun loadSf2IntoChannel(channelIndex: Int, sf2Bytes: ByteArray): List<String> = listOf("Mock Preset")
    override fun setSf2Preset(channelIndex: Int, presetIndex: Int) {}
    override fun getChannelWaveform(channelIndex: Int, numPoints: Int): FloatArray = FloatArray(numPoints)
    override fun setMixerTrackMix(trackIndex: Int, volume: Float, pan: Float, stereoWidth: Float, muted: Boolean, solo: Boolean) {}
    override fun addMixerFx(trackIndex: Int, slotIndex: Int, pluginId: String): Boolean = true
    override fun removeMixerFx(trackIndex: Int, slotIndex: Int) {}
    override fun moveMixerFx(trackIndex: Int, fromSlot: Int, toSlot: Int) {}
    override fun setMixerFxBypass(trackIndex: Int, slotIndex: Int, bypassed: Boolean) {}
    override fun setMixerFxParam(trackIndex: Int, slotIndex: Int, paramId: Int, value: Float) {}
    override fun getEqCurve(trackIndex: Int, slotIndex: Int, numPoints: Int): FloatArray = FloatArray(numPoints)
    override fun syncSequencer(project: DawProject) {}
    override fun pollTelemetry(): AudioTelemetry = AudioTelemetry()
    override fun exportWav(outputPath: String, numBars: Int, songMode: Boolean): Boolean = true
}
