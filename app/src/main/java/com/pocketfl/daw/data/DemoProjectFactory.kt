package com.pocketfl.daw.data

import com.pocketfl.daw.model.ChannelModel
import com.pocketfl.daw.model.DawConstants
import com.pocketfl.daw.model.DawProject
import com.pocketfl.daw.model.FxSlotModel
import com.pocketfl.daw.model.MidiNote
import com.pocketfl.daw.model.MixerTrackModel
import com.pocketfl.daw.model.PatternModel
import com.pocketfl.daw.model.PlaylistClip
import com.pocketfl.daw.model.PluginCatalog

object DemoProjectFactory {

    fun createStarterProject(): DawProject {
        var noteIdCounter = 100L
        fun stepNotes(steps: List<Int>, pitch: Int = 60, vel: Float = 0.88f): List<MidiNote> =
            steps.map { step ->
                MidiNote(
                    id = noteIdCounter++,
                    pitch = pitch,
                    startTick = step * DawConstants.TICKS_PER_STEP,
                    durationTicks = DawConstants.TICKS_PER_STEP,
                    velocity = vel
                )
            }

        val chKick = ChannelModel(
            id = 1,
            name = "808 Kick",
            colorHex = 0xFFFF7A1A,
            pluginId = "inst.sampler",
            mixerTrack = 1,
            volume = 0.92f,
            builtInDrumIndex = 0
        )
        val chSnare = ChannelModel(
            id = 2,
            name = "Trap Snare",
            colorHex = 0xFFEF4444,
            pluginId = "inst.sampler",
            mixerTrack = 2,
            volume = 0.82f,
            builtInDrumIndex = 1
        )
        val chHat = ChannelModel(
            id = 3,
            name = "Closed Hat",
            colorHex = 0xFF3DDC84,
            pluginId = "inst.sampler",
            mixerTrack = 3,
            volume = 0.65f,
            builtInDrumIndex = 3
        )
        val chBass = ChannelModel(
            id = 4,
            name = "3xOsc Bass",
            colorHex = 0xFF38BDF8,
            pluginId = "inst.3xosc",
            mixerTrack = 4,
            volume = 0.78f,
            params = PluginCatalog.findById("inst.3xosc")!!.defaultParamMap().toMutableMap().apply {
                put(0, 2f) // Saw
                put(1, 0f) // Sine sub
                put(2, -12f)
                put(3, 0.75f)
                put(8, 1250f) // Warm bass cutoff
                put(9, 0.24f)
                put(11, 0.18f)
                put(12, 0.55f)
                put(13, 0.12f)
            }
        )
        val chLead = ChannelModel(
            id = 5,
            name = "FM Bell Lead",
            colorHex = 0xFFA855F7,
            pluginId = "inst.fmsynth",
            mixerTrack = 5,
            volume = 0.72f,
            params = PluginCatalog.findById("inst.fmsynth")!!.defaultParamMap().toMutableMap().apply {
                put(0, 2f)
                put(1, 2.2f)
                put(2, 4f)
                put(3, 0.6f)
                put(5, 0.28f)
                put(8, 0.30f)
                put(9, 0.35f)
                put(10, 0.30f)
            }
        )

        // Pattern 1: Main Beat + Bassline
        val bassNotesP1 = listOf(
            MidiNote(noteIdCounter++, 45, 0 * 24, 48, 0.90f),  // A2
            MidiNote(noteIdCounter++, 45, 3 * 24, 24, 0.82f),  // A2
            MidiNote(noteIdCounter++, 48, 6 * 24, 48, 0.88f),  // C3
            MidiNote(noteIdCounter++, 50, 10 * 24, 48, 0.86f), // D3
            MidiNote(noteIdCounter++, 48, 14 * 24, 48, 0.84f)  // C3
        )
        val leadNotesP1 = listOf(
            MidiNote(noteIdCounter++, 69, 0 * 24, 36, 0.78f),  // A4
            MidiNote(noteIdCounter++, 72, 2 * 24, 36, 0.82f),  // C5
            MidiNote(noteIdCounter++, 76, 4 * 24, 48, 0.85f),  // E5
            MidiNote(noteIdCounter++, 74, 8 * 24, 36, 0.80f),  // D5
            MidiNote(noteIdCounter++, 72, 10 * 24, 36, 0.78f), // C5
            MidiNote(noteIdCounter++, 67, 12 * 24, 48, 0.76f)  // G4
        )

        val pattern1 = PatternModel(
            id = 1,
            name = "Pattern 1 (Main)",
            colorHex = 0xFFFF7A1A,
            lengthSteps = 16,
            notesByChannel = mapOf(
                1 to stepNotes(listOf(0, 3, 8, 10), 60, 0.95f),
                2 to stepNotes(listOf(4, 12), 60, 0.90f),
                3 to stepNotes(listOf(0, 2, 4, 6, 8, 10, 11, 12, 14, 15), 60, 0.70f),
                4 to bassNotesP1,
                5 to leadNotesP1
            )
        )

        // Pattern 2: Breakdown / Hook
        val leadNotesP2 = listOf(
            MidiNote(noteIdCounter++, 76, 0 * 24, 48, 0.86f),
            MidiNote(noteIdCounter++, 79, 4 * 24, 48, 0.88f),
            MidiNote(noteIdCounter++, 81, 8 * 24, 72, 0.90f),
            MidiNote(noteIdCounter++, 76, 12 * 24, 72, 0.82f)
        )
        val pattern2 = PatternModel(
            id = 2,
            name = "Pattern 2 (Hook)",
            colorHex = 0xFFA855F7,
            lengthSteps = 16,
            notesByChannel = mapOf(
                1 to stepNotes(listOf(0, 6, 8, 14), 60, 0.95f),
                2 to stepNotes(listOf(4, 12, 15), 60, 0.90f),
                3 to stepNotes(listOf(0, 1, 2, 4, 6, 8, 9, 10, 12, 14), 60, 0.68f),
                4 to bassNotesP1,
                5 to leadNotesP2
            )
        )

        val mixerTracks = MutableList(DawConstants.NUM_MIXER_TRACKS) { idx ->
            val name = when (idx) {
                0 -> "Master"
                1 -> "Kick"
                2 -> "Snare"
                3 -> "Hats"
                4 -> "Bass"
                5 -> "Lead"
                else -> "Insert $idx"
            }
            MixerTrackModel(index = idx, name = name)
        }

        // Pre-patch useful FL-style FX on Mixer so users can inspect/tweak immediately
        val masterEqParams = PluginCatalog.findById("fx.eq5")!!.defaultParamMap().toMutableMap().apply {
            put(1, 1.5f)  // Subtle low punch
            put(13, 1.8f) // Subtle air
        }
        mixerTracks[0] = mixerTracks[0].copy(
            fxSlots = List(DawConstants.MAX_FX_SLOTS) { slot ->
                when (slot) {
                    0 -> FxSlotModel(0, "fx.eq5", false, masterEqParams)
                    1 -> FxSlotModel(1, "fx.compressor", false, PluginCatalog.findById("fx.compressor")!!.defaultParamMap().toMutableMap().apply {
                        put(0, -10f); put(1, 2.5f); put(4, 1.5f)
                    })
                    else -> null
                }
            }
        )
        mixerTracks[5] = mixerTracks[5].copy(
            fxSlots = List(DawConstants.MAX_FX_SLOTS) { slot ->
                when (slot) {
                    0 -> FxSlotModel(0, "fx.delay", false, PluginCatalog.findById("fx.delay")!!.defaultParamMap())
                    1 -> FxSlotModel(1, "fx.reverb", false, PluginCatalog.findById("fx.reverb")!!.defaultParamMap())
                    else -> null
                }
            }
        )

        val clips = listOf(
            PlaylistClip(1L, 0, 1, 0, 1),
            PlaylistClip(2L, 0, 1, 1, 1),
            PlaylistClip(3L, 1, 2, 2, 1),
            PlaylistClip(4L, 1, 2, 3, 1)
        )

        return DawProject(
            id = "starter_beat",
            name = "Midnight Trap 128",
            bpm = 128f,
            swing = 0.08f,
            activePatternId = 1,
            channels = listOf(chKick, chSnare, chHat, chBass, chLead),
            patterns = listOf(pattern1, pattern2),
            playlistClips = clips,
            mixerTracks = mixerTracks
        )
    }

    fun createEmptyProject(name: String = "New Beat"): DawProject {
        val chKick = ChannelModel(1, "808 Kick", 0xFFFF7A1A, "inst.sampler", 1, builtInDrumIndex = 0)
        val chSnare = ChannelModel(2, "Snare", 0xFFEF4444, "inst.sampler", 2, builtInDrumIndex = 1)
        val chHat = ChannelModel(3, "Hi-Hat", 0xFF3DDC84, "inst.sampler", 3, builtInDrumIndex = 3)
        val chSynth = ChannelModel(4, "3xOsc", 0xFF38BDF8, "inst.3xosc", 4)
        return DawProject(
            id = "proj_${System.currentTimeMillis()}",
            name = name,
            bpm = 128f,
            swing = 0f,
            activePatternId = 1,
            channels = listOf(chKick, chSnare, chHat, chSynth),
            patterns = listOf(PatternModel(1, "Pattern 1", 0xFFFF7A1A, 16)),
            playlistClips = listOf(PlaylistClip(1L, 0, 1, 0, 1))
        )
    }
}
