package com.pocketfl.daw

import com.pocketfl.daw.audio.MicRecorder
import com.pocketfl.daw.audio.NoOpAudioEngineClient
import com.pocketfl.daw.data.DemoProjectFactory
import com.pocketfl.daw.data.MidiAndFlpImporter
import com.pocketfl.daw.data.ProjectSerializer
import com.pocketfl.daw.model.PluginCatalog
import com.pocketfl.daw.model.PluginPresets
import com.pocketfl.daw.viewmodel.DawViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PocketFlUnitTest {

    @Test
    fun projectSerializer_roundTrip_preservesAllDawData() {
        val original = DemoProjectFactory.createStarterProject()
        val json = ProjectSerializer.toJsonString(original)
        val restored = ProjectSerializer.fromJsonString(json)

        assertEquals(original.id, restored.id)
        assertEquals(original.name, restored.name)
        assertEquals(original.bpm, restored.bpm, 0.001f)
        assertEquals(original.swing, restored.swing, 0.001f)
        assertEquals(original.activePatternId, restored.activePatternId)
        assertEquals(original.channels.size, restored.channels.size)
        assertEquals(original.patterns.size, restored.patterns.size)
        assertEquals(original.playlistClips.size, restored.playlistClips.size)

        // Verify channel plugin params & routing preserved
        val origBass = original.channels.first { it.pluginId == "inst.3xosc" }
        val restBass = restored.channels.first { it.pluginId == "inst.3xosc" }
        assertEquals(origBass.mixerTrack, restBass.mixerTrack)
        assertEquals(origBass.params[8]!!, restBass.params[8]!!, 0.01f)

        // Verify mixer FX slots preserved
        val masterFx = restored.mixerTracks[0].fxSlots
        assertEquals("fx.eq5", masterFx[0]?.pluginId)
        assertEquals("fx.compressor", masterFx[1]?.pluginId)
        assertEquals(1.5f, masterFx[0]?.params?.get(1) ?: 0f, 0.01f)

        // Verify notes in pattern 1 preserved
        val origNotes = original.patterns[0].notesByChannel[4].orEmpty()
        val restNotes = restored.patterns[0].notesByChannel[4].orEmpty()
        assertEquals(origNotes.size, restNotes.size)
        assertEquals(origNotes.first().pitch, restNotes.first().pitch)
    }

    @Test
    fun pluginCatalog_hasAllRequiredInstrumentsAndEffects() {
        val instIds = PluginCatalog.instruments.map { it.id }.toSet()
        assertTrue(instIds.containsAll(listOf("inst.3xosc", "inst.fmsynth", "inst.subsynth", "inst.sampler", "inst.sf2")))

        val fxIds = PluginCatalog.effects.map { it.id }.toSet()
        assertTrue(fxIds.containsAll(listOf("fx.eq5", "fx.reverb", "fx.delay", "fx.compressor", "fx.distortion", "fx.chorus")))
    }

    @Test
    fun viewModel_stepSequencerAndMixerFxWorkflow() {
        val vm = DawViewModel(NoOpAudioEngineClient(), repository = null, enableTelemetryLoop = false)

        // Toggle step on channel 1
        val patBefore = vm.uiState.value.project.activePattern()
        val hadStep1 = patBefore.stepNoteAt(1, 1) != null
        vm.toggleStep(1, 1)
        val hasStep1After = vm.uiState.value.project.activePattern().stepNoteAt(1, 1) != null
        assertEquals(!hadStep1, hasStep1After)

        // Add SoundFont2 instrument channel
        val countBefore = vm.uiState.value.project.channels.size
        vm.addChannel("inst.sf2")
        assertEquals(countBefore + 1, vm.uiState.value.project.channels.size)
        assertEquals("inst.sf2", vm.uiState.value.project.channels.last().pluginId)

        // Add, bypass, reorder, and remove FX slot on Mixer Insert 1
        vm.addMixerFx(1, 0, "fx.distortion")
        assertEquals("fx.distortion", vm.uiState.value.project.mixerTracks[1].fxSlots[0]?.pluginId)

        vm.toggleMixerFxBypass(1, 0)
        assertTrue(vm.uiState.value.project.mixerTracks[1].fxSlots[0]!!.bypassed)

        vm.moveMixerFx(1, 0, 1)
        assertNull(vm.uiState.value.project.mixerTracks[1].fxSlots[0])
        assertNotNull(vm.uiState.value.project.mixerTracks[1].fxSlots[1])

        vm.removeMixerFx(1, 1)
        assertNull(vm.uiState.value.project.mixerTracks[1].fxSlots[1])

        // Playlist clip toggle
        val clipsBefore = vm.uiState.value.project.playlistClips.size
        vm.togglePlaylistClip(trackIndex = 4, barIndex = 2)
        assertEquals(clipsBefore + 1, vm.uiState.value.project.playlistClips.size)
        vm.togglePlaylistClip(trackIndex = 4, barIndex = 2)
        assertEquals(clipsBefore, vm.uiState.value.project.playlistClips.size)

        // Transport PAT/SONG
        vm.setSongMode(true)
        assertTrue(vm.uiState.value.isSongMode)
        vm.setSongMode(false)
        assertFalse(vm.uiState.value.isSongMode)

        // Parameter Automation Lane + Preset application
        vm.setAutomationStep(channelId = 4, targetParamId = 8, stepIndex = 0, value = 1200f)
        vm.setAutomationStep(channelId = 4, targetParamId = 8, stepIndex = 8, value = 7200f)
        val autoLane = vm.uiState.value.project.activePattern().automationFor(4, 8)
        assertNotNull(autoLane)
        assertEquals(1200f, autoLane!!.values[0], 0.1f)
        assertEquals(7200f, autoLane.values[8], 0.1f)

        val preset = PluginPresets.forPlugin("inst.3xosc").first()
        vm.applyInstrumentPreset(4, preset)
        assertEquals(preset.params[8]!!, vm.uiState.value.project.channels.first { it.id == 4 }.params[8]!!, 0.1f)
    }

    @Test
    fun micRecorder_encodesValidRiffWaveBytes() {
        val samples = ShortArray(4800) { i -> (kotlin.math.sin(i * 0.05) * 16000).toInt().toShort() }
        val wav = MicRecorder.encodePcm16MonoToWav(listOf(samples), samples.size, 48000, 1.0f)
        assertEquals(44 + samples.size * 2, wav.size)
        assertEquals("RIFF", String(wav, 0, 4))
        assertEquals("WAVE", String(wav, 8, 4))
    }

    @Test
    fun midiImporter_parsesSmfNotesAndTempo() {
        // Minimal valid SMF Type 0 MIDI: 96 PPQ, 120 BPM tempo meta, C4 note on @0, note off @96
        val midi = byteArrayOf(
            'M'.code.toByte(), 'T'.code.toByte(), 'h'.code.toByte(), 'd'.code.toByte(),
            0, 0, 0, 6, 0, 0, 0, 1, 0, 96,
            'M'.code.toByte(), 'T'.code.toByte(), 'r'.code.toByte(), 'k'.code.toByte(),
            0, 0, 0, 19,
            0x00, 0xFF.toByte(), 0x51, 0x03, 0x07, 0xA1.toByte(), 0x20, // 500,000 us = 120 BPM
            0x00, 0x90.toByte(), 60, 100,                               // NoteOn C4
            0x60, 0x80.toByte(), 60, 0,                                 // NoteOff C4 @96
            0x00, 0xFF.toByte(), 0x2F, 0x00                             // End of Track
        )
        val parsed = MidiAndFlpImporter.parseMidi(midi, "TestMidi")
        assertNotNull(parsed)
        assertEquals(120f, parsed!!.bpm!!, 0.5f)
        assertEquals(1, parsed.notes.size)
        assertEquals(60, parsed.notes[0].pitch)
        assertEquals(96, parsed.notes[0].durationTicks)
    }
}
