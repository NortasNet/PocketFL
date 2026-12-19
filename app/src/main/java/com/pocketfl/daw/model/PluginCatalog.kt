package com.pocketfl.daw.model

data class ParamSpec(
    val id: Int,
    val name: String,
    val unit: String,
    val min: Float,
    val max: Float,
    val defaultValue: Float,
    val isStepped: Boolean = false,
    val stepLabels: List<String> = emptyList(),
    val group: String = "Main"
)

data class PluginSpec(
    val id: String,
    val name: String,
    val shortName: String,
    val description: String,
    val isInstrument: Boolean,
    val accentColorHex: Long,
    val params: List<ParamSpec>
) {
    fun defaultParamMap(): Map<Int, Float> = params.associate { it.id to it.defaultValue }
}

object PluginCatalog {

    val builtInDrums = listOf(
        "808 Punchy Kick",
        "Punchy Snare",
        "Trap Clap",
        "Closed Hi-Hat",
        "Open Hi-Hat",
        "808 Sub Bass",
        "Rim / Perc"
    )

    private val waveLabels = listOf("Sine", "Tri", "Saw", "Sqr", "Noise")
    private val syncLabels = listOf("Free", "1/16", "1/8", "1/8D", "1/4", "1/2")
    private val distLabels = listOf("Soft", "Hard", "Fold", "Crush")
    private val offOnLabels = listOf("Off", "On")

    val instruments: List<PluginSpec> = listOf(
        PluginSpec(
            id = "inst.3xosc",
            name = "3xOsc",
            shortName = "3xOsc",
            description = "Classic 3-oscillator FL synth with PolyBLEP & resonant filter",
            isInstrument = true,
            accentColorHex = 0xFFFF7A1A,
            params = listOf(
                ParamSpec(0, "Osc 1 Wave", "", 0f, 4f, 2f, true, waveLabels, "Oscillators"),
                ParamSpec(1, "Osc 2 Wave", "", 0f, 4f, 3f, true, waveLabels, "Oscillators"),
                ParamSpec(2, "Osc 2 Pitch", "st", -24f, 24f, -12f, true, group = "Oscillators"),
                ParamSpec(3, "Osc 2 Mix", "%", 0f, 1f, 0.45f, group = "Oscillators"),
                ParamSpec(4, "Osc 3 Wave", "", 0f, 4f, 0f, true, waveLabels, "Oscillators"),
                ParamSpec(5, "Osc 3 Pitch", "st", -24f, 24f, 0f, true, group = "Oscillators"),
                ParamSpec(6, "Osc 3 Mix", "%", 0f, 1f, 0.25f, group = "Oscillators"),
                ParamSpec(7, "Detune", "%", 0f, 1f, 0.18f, group = "Oscillators"),
                ParamSpec(8, "Cutoff", "Hz", 80f, 18000f, 6500f, group = "Filter"),
                ParamSpec(9, "Resonance", "%", 0f, 0.90f, 0.15f, group = "Filter"),
                ParamSpec(10, "Attack", "s", 0.002f, 2f, 0.008f, group = "Envelope"),
                ParamSpec(11, "Decay", "s", 0.01f, 2f, 0.22f, group = "Envelope"),
                ParamSpec(12, "Sustain", "%", 0f, 1f, 0.65f, group = "Envelope"),
                ParamSpec(13, "Release", "s", 0.01f, 3f, 0.18f, group = "Envelope")
            )
        ),
        PluginSpec(
            id = "inst.fmsynth",
            name = "FM Sytrus",
            shortName = "Sytrus",
            description = "Multi-operator FM synth for bells, bass, e-pianos & leads",
            isInstrument = true,
            accentColorHex = 0xFF38BDF8,
            params = listOf(
                ParamSpec(0, "Mod 1 Ratio", "x", 0.5f, 8f, 2f, group = "Operators"),
                ParamSpec(1, "Mod 1 Index", "", 0f, 8f, 2.4f, group = "Operators"),
                ParamSpec(2, "Mod 2 Ratio", "x", 0.5f, 8f, 3f, group = "Operators"),
                ParamSpec(3, "Mod 2 Index", "", 0f, 6f, 0.8f, group = "Operators"),
                ParamSpec(4, "Feedback", "", 0f, 1.4f, 0.2f, group = "Operators"),
                ParamSpec(5, "Mod Decay", "s", 0.02f, 3f, 0.35f, group = "Operators"),
                ParamSpec(6, "Width", "%", 0f, 1f, 0.35f, group = "Operators"),
                ParamSpec(7, "Attack", "s", 0.002f, 1.5f, 0.005f, group = "Envelope"),
                ParamSpec(8, "Decay", "s", 0.01f, 2.5f, 0.35f, group = "Envelope"),
                ParamSpec(9, "Sustain", "%", 0f, 1f, 0.45f, group = "Envelope"),
                ParamSpec(10, "Release", "s", 0.01f, 3f, 0.25f, group = "Envelope")
            )
        ),
        PluginSpec(
            id = "inst.subsynth",
            name = "SuperSub Synth",
            shortName = "SuperSub",
            description = "5-voice Supersaw + Sub-oscillator with LFO resonant filter",
            isInstrument = true,
            accentColorHex = 0xFFA855F7,
            params = listOf(
                ParamSpec(0, "Unison", "%", 0f, 1f, 0.42f, group = "Oscillators"),
                ParamSpec(1, "Sub Osc", "%", 0f, 1f, 0.35f, group = "Oscillators"),
                ParamSpec(2, "Cutoff", "Hz", 60f, 18000f, 3800f, group = "Filter & LFO"),
                ParamSpec(3, "Resonance", "%", 0f, 0.90f, 0.25f, group = "Filter & LFO"),
                ParamSpec(4, "Filter Env", "%", 0f, 1f, 0.55f, group = "Filter & LFO"),
                ParamSpec(5, "LFO Rate", "Hz", 0.1f, 16f, 3.2f, group = "Filter & LFO"),
                ParamSpec(6, "LFO Depth", "%", 0f, 1f, 0.12f, group = "Filter & LFO"),
                ParamSpec(7, "Attack", "s", 0.002f, 2f, 0.015f, group = "Envelope"),
                ParamSpec(8, "Decay", "s", 0.01f, 2.5f, 0.35f, group = "Envelope"),
                ParamSpec(9, "Sustain", "%", 0f, 1f, 0.70f, group = "Envelope"),
                ParamSpec(10, "Release", "s", 0.01f, 3f, 0.35f, group = "Envelope")
            )
        ),
        PluginSpec(
            id = "inst.sampler",
            name = "Drum Sampler",
            shortName = "Sampler",
            description = "Plays custom .wav files or built-in 808/909 studio drums",
            isInstrument = true,
            accentColorHex = 0xFF3DDC84,
            params = listOf(
                ParamSpec(0, "Pitch", "st", -24f, 24f, 0f, true, group = "Sample"),
                ParamSpec(1, "Fine", "ct", -100f, 100f, 0f, group = "Sample"),
                ParamSpec(2, "Start", "%", 0f, 0.90f, 0f, group = "Sample"),
                ParamSpec(3, "End", "%", 0.10f, 1f, 1f, group = "Sample"),
                ParamSpec(4, "One-Shot", "", 0f, 1f, 1f, true, offOnLabels, "Sample"),
                ParamSpec(5, "Reverse", "", 0f, 1f, 0f, true, offOnLabels, "Sample"),
                ParamSpec(6, "Lowpass", "Hz", 120f, 20000f, 20000f, group = "Filter"),
                ParamSpec(7, "Highpass", "Hz", 20f, 4000f, 20f, group = "Filter"),
                ParamSpec(8, "Attack", "s", 0.001f, 1f, 0.001f, group = "Envelope"),
                ParamSpec(9, "Decay", "s", 0.01f, 2f, 0.40f, group = "Envelope"),
                ParamSpec(10, "Sustain", "%", 0f, 1f, 1f, group = "Envelope"),
                ParamSpec(11, "Release", "s", 0.005f, 2f, 0.08f, group = "Envelope")
            )
        ),
        PluginSpec(
            id = "inst.sf2",
            name = "SoundFont2 Player",
            shortName = "SF2",
            description = "Loads .sf2 SoundFont banks with multi-preset polyphonic playback",
            isInstrument = true,
            accentColorHex = 0xFFFACC15,
            params = listOf(
                ParamSpec(0, "Cutoff", "Hz", 100f, 20000f, 16000f, group = "Tone"),
                ParamSpec(1, "Resonance", "%", 0f, 0.85f, 0.08f, group = "Tone"),
                ParamSpec(2, "Atk Scale", "x", 0.1f, 4f, 1f, group = "Envelope"),
                ParamSpec(3, "Rel Scale", "x", 0.1f, 4f, 1f, group = "Envelope"),
                ParamSpec(4, "Transpose", "st", -24f, 24f, 0f, true, group = "Tone"),
                ParamSpec(5, "Gain", "", 0f, 1.5f, 0.90f, group = "Tone")
            )
        )
    )

    val effects: List<PluginSpec> = listOf(
        PluginSpec(
            id = "fx.eq5",
            name = "Parametric EQ 2",
            shortName = "PEQ2",
            description = "5-band parametric EQ with live frequency response graph",
            isInstrument = false,
            accentColorHex = 0xFF38BDF8,
            params = listOf(
                ParamSpec(0, "B1 Freq", "Hz", 30f, 500f, 85f, group = "Band 1 (Low)"),
                ParamSpec(1, "B1 Gain", "dB", -18f, 18f, 0f, group = "Band 1 (Low)"),
                ParamSpec(2, "B1 Q", "Q", 0.4f, 4f, 0.75f, group = "Band 1 (Low)"),
                ParamSpec(3, "B2 Freq", "Hz", 100f, 1600f, 320f, group = "Band 2 (LMid)"),
                ParamSpec(4, "B2 Gain", "dB", -18f, 18f, 0f, group = "Band 2 (LMid)"),
                ParamSpec(5, "B2 Q", "Q", 0.4f, 6f, 1.1f, group = "Band 2 (LMid)"),
                ParamSpec(6, "B3 Freq", "Hz", 300f, 4500f, 1200f, group = "Band 3 (Mid)"),
                ParamSpec(7, "B3 Gain", "dB", -18f, 18f, 0f, group = "Band 3 (Mid)"),
                ParamSpec(8, "B3 Q", "Q", 0.4f, 6f, 1.2f, group = "Band 3 (Mid)"),
                ParamSpec(9, "B4 Freq", "Hz", 1000f, 10000f, 3800f, group = "Band 4 (HMid)"),
                ParamSpec(10, "B4 Gain", "dB", -18f, 18f, 0f, group = "Band 4 (HMid)"),
                ParamSpec(11, "B4 Q", "Q", 0.4f, 6f, 1.2f, group = "Band 4 (HMid)"),
                ParamSpec(12, "B5 Freq", "Hz", 2500f, 16000f, 9500f, group = "Band 5 (High)"),
                ParamSpec(13, "B5 Gain", "dB", -18f, 18f, 0f, group = "Band 5 (High)"),
                ParamSpec(14, "B5 Q", "Q", 0.4f, 4f, 0.75f, group = "Band 5 (High)")
            )
        ),
        PluginSpec(
            id = "fx.reverb",
            name = "Fruity Reverb",
            shortName = "Reverb",
            description = "Lush stereo algorithmic room & hall reverb",
            isInstrument = false,
            accentColorHex = 0xFFA855F7,
            params = listOf(
                ParamSpec(0, "Room Size", "%", 0.10f, 0.96f, 0.62f, group = "Space"),
                ParamSpec(1, "Damping", "%", 0f, 0.95f, 0.35f, group = "Space"),
                ParamSpec(2, "Pre-Delay", "ms", 0f, 100f, 14f, group = "Space"),
                ParamSpec(3, "Stereo", "%", 0f, 1f, 0.85f, group = "Output"),
                ParamSpec(4, "Wet Mix", "%", 0f, 1f, 0.28f, group = "Output")
            )
        ),
        PluginSpec(
            id = "fx.delay",
            name = "Stereo Delay",
            shortName = "Delay",
            description = "BPM-synced stereo / ping-pong delay with feedback filter",
            isInstrument = false,
            accentColorHex = 0xFF2DD4BF,
            params = listOf(
                ParamSpec(0, "Time", "ms", 20f, 1200f, 350f, group = "Timing"),
                ParamSpec(1, "BPM Sync", "", 0f, 5f, 3f, true, syncLabels, "Timing"),
                ParamSpec(2, "Feedback", "%", 0f, 0.88f, 0.42f, group = "Tone"),
                ParamSpec(3, "Ping-Pong", "", 0f, 1f, 1f, true, offOnLabels, "Timing"),
                ParamSpec(4, "Tone LP", "Hz", 600f, 16000f, 5200f, group = "Tone"),
                ParamSpec(5, "Wet Mix", "%", 0f, 1f, 0.26f, group = "Tone")
            )
        ),
        PluginSpec(
            id = "fx.compressor",
            name = "Compressor",
            shortName = "Comp",
            description = "Soft-knee dynamic compressor with parallel mix",
            isInstrument = false,
            accentColorHex = 0xFFFF7A1A,
            params = listOf(
                ParamSpec(0, "Threshold", "dB", -40f, 0f, -14f, group = "Dynamics"),
                ParamSpec(1, "Ratio", ":1", 1f, 20f, 4f, group = "Dynamics"),
                ParamSpec(2, "Attack", "ms", 0.5f, 100f, 8f, group = "Timing"),
                ParamSpec(3, "Release", "ms", 20f, 1000f, 120f, group = "Timing"),
                ParamSpec(4, "Makeup", "dB", 0f, 24f, 3f, group = "Output"),
                ParamSpec(5, "Mix", "%", 0f, 1f, 1f, group = "Output")
            )
        ),
        PluginSpec(
            id = "fx.distortion",
            name = "Fast Dist",
            shortName = "Dist",
            description = "Soft/Hard/Wavefold/Bitcrush saturation & distortion",
            isInstrument = false,
            accentColorHex = 0xFFEF4444,
            params = listOf(
                ParamSpec(0, "Mode", "", 0f, 3f, 0f, true, distLabels, "Drive"),
                ParamSpec(1, "Drive", "x", 1f, 24f, 4.5f, group = "Drive"),
                ParamSpec(2, "Tone LP", "Hz", 600f, 18000f, 8500f, group = "Tone"),
                ParamSpec(3, "Mix", "%", 0f, 1f, 0.65f, group = "Output"),
                ParamSpec(4, "Output", "", 0f, 1.5f, 0.80f, group = "Output")
            )
        ),
        PluginSpec(
            id = "fx.chorus",
            name = "Stereo Chorus",
            shortName = "Chorus",
            description = "Dual-LFO modulated stereo widener & chorus",
            isInstrument = false,
            accentColorHex = 0xFFF472B6,
            params = listOf(
                ParamSpec(0, "Rate", "Hz", 0.1f, 8f, 1.2f, group = "Mod"),
                ParamSpec(1, "Depth", "ms", 0.5f, 12f, 4.5f, group = "Mod"),
                ParamSpec(2, "Feedback", "%", 0f, 0.72f, 0.18f, group = "Output"),
                ParamSpec(3, "Mix", "%", 0f, 1f, 0.40f, group = "Output")
            )
        )
    )

    fun findById(id: String): PluginSpec? =
        instruments.firstOrNull { it.id == id } ?: effects.firstOrNull { it.id == id }
}
