package com.pocketfl.daw.model

object DawConstants {
    const val PPQ = 96
    const val TICKS_PER_STEP = 24
    const val TICKS_PER_BAR = 384
    const val NUM_MIXER_TRACKS = 17 // 0 = Master, 1..16 = Inserts
    const val MAX_FX_SLOTS = 8
    const val PLAYLIST_TRACK_COUNT = 10
    const val DEFAULT_NOTE_PITCH = 60 // C5 in FL Studio naming (MIDI 60)
}

enum class DawTab(val label: String) {
    CHANNEL_RACK("Rack"),
    PIANO_ROLL("Piano Roll"),
    PLAYLIST("Playlist"),
    MIXER("Mixer")
}

data class MidiNote(
    val id: Long,
    val pitch: Int,
    val startTick: Int,
    val durationTicks: Int = DawConstants.TICKS_PER_STEP,
    val velocity: Float = 0.85f
)

data class ChannelModel(
    val id: Int,
    val name: String,
    val colorHex: Long,
    val pluginId: String,
    val mixerTrack: Int = 1,
    val volume: Float = 0.85f,
    val pan: Float = 0f,
    val muted: Boolean = false,
    val solo: Boolean = false,
    val params: Map<Int, Float> = PluginCatalog.findById(pluginId)?.defaultParamMap() ?: emptyMap(),
    val builtInDrumIndex: Int = 0, // Used when pluginId == "inst.sampler" and customSampleName == null
    val customSampleFile: String? = null, // Relative filename inside project samples/ folder
    val sf2File: String? = null,
    val sf2PresetIndex: Int = 0,
    val sf2PresetNames: List<String> = emptyList()
)

data class AutomationLane(
    val channelId: Int,
    val targetParamId: Int, // -1 = Channel Volume, -2 = Channel Pan, >= 0 = Plugin Param ID
    val values: List<Float> // One value per step (0..lengthSteps-1)
)

data class PatternModel(
    val id: Int,
    val name: String,
    val colorHex: Long,
    val lengthSteps: Int = 16,
    val notesByChannel: Map<Int, List<MidiNote>> = emptyMap(),
    val automationLanes: List<AutomationLane> = emptyList()
) {
    fun stepNoteAt(channelId: Int, stepIndex: Int): MidiNote? {
        val tick = stepIndex * DawConstants.TICKS_PER_STEP
        return notesByChannel[channelId]?.firstOrNull {
            it.startTick in tick until (tick + DawConstants.TICKS_PER_STEP)
        }
    }

    fun automationFor(channelId: Int, targetParamId: Int): AutomationLane? =
        automationLanes.firstOrNull { it.channelId == channelId && it.targetParamId == targetParamId }
}

data class PlaylistClip(
    val id: Long,
    val trackIndex: Int,
    val patternId: Int,
    val startBar: Int,
    val lengthBars: Int = 1
)

data class FxSlotModel(
    val slotIndex: Int,
    val pluginId: String,
    val bypassed: Boolean = false,
    val params: Map<Int, Float> = PluginCatalog.findById(pluginId)?.defaultParamMap() ?: emptyMap()
)

data class MixerTrackModel(
    val index: Int, // 0 = Master, 1..16 = Insert
    val name: String,
    val volume: Float = if (index == 0) 0.90f else 0.85f,
    val pan: Float = 0f,
    val stereoWidth: Float = 1f,
    val muted: Boolean = false,
    val solo: Boolean = false,
    val fxSlots: List<FxSlotModel?> = List(DawConstants.MAX_FX_SLOTS) { null }
)

data class DawProject(
    val id: String,
    val name: String,
    val bpm: Float = 128f,
    val swing: Float = 0.08f,
    val activePatternId: Int = 1,
    val channels: List<ChannelModel> = emptyList(),
    val patterns: List<PatternModel> = emptyList(),
    val playlistClips: List<PlaylistClip> = emptyList(),
    val mixerTracks: List<MixerTrackModel> = List(DawConstants.NUM_MIXER_TRACKS) { idx ->
        MixerTrackModel(
            index = idx,
            name = if (idx == 0) "Master" else "Insert $idx"
        )
    }
) {
    fun activePattern(): PatternModel =
        patterns.firstOrNull { it.id == activePatternId } ?: patterns.first()
}
