package com.pocketfl.daw.model

data class PluginPreset(
    val name: String,
    val params: Map<Int, Float>
)

object PluginPresets {

    private val presetsByPlugin: Map<String, List<PluginPreset>> = mapOf(
        "inst.3xosc" to listOf(
            PluginPreset("Warm Sub Bass", mapOf(0 to 0f, 1 to 1f, 2 to -12f, 3 to 0.7f, 6 to 0.1f, 7 to 0.08f, 8 to 950f, 9 to 0.22f, 10 to 0.005f, 11 to 0.22f, 12 to 0.65f, 13 to 0.14f)),
            PluginPreset("Trap Pluck", mapOf(0 to 2f, 1 to 3f, 2 to 12f, 3 to 0.35f, 6 to 0.1f, 7 to 0.28f, 8 to 3800f, 9 to 0.28f, 10 to 0.002f, 11 to 0.14f, 12 to 0.05f, 13 to 0.12f)),
            PluginPreset("Acid Lead", mapOf(0 to 2f, 1 to 2f, 2 to 0f, 3 to 0.55f, 6 to 0.2f, 7 to 0.32f, 8 to 2400f, 9 to 0.68f, 10 to 0.004f, 11 to 0.25f, 12 to 0.50f, 13 to 0.16f)),
            PluginPreset("Dreamy Pad", mapOf(0 to 1f, 1 to 2f, 2 to 12f, 3 to 0.45f, 4 to 0f, 5 to -12f, 6 to 0.35f, 7 to 0.65f, 8 to 2600f, 9 to 0.15f, 10 to 0.45f, 11 to 0.8f, 12 to 0.82f, 13 to 0.95f))
        ),
        "inst.fmsynth" to listOf(
            PluginPreset("DX E-Piano", mapOf(0 to 1f, 1 to 1.6f, 2 to 7f, 3 to 0.45f, 4 to 0.1f, 5 to 0.55f, 6 to 0.35f, 7 to 0.003f, 8 to 0.9f, 9 to 0.25f, 10 to 0.35f)),
            PluginPreset("Glass Bell", mapOf(0 to 3.5f, 1 to 3.4f, 2 to 6f, 3 to 1.2f, 4 to 0.08f, 5 to 0.65f, 6 to 0.6f, 7 to 0.002f, 8 to 1.2f, 9 to 0.05f, 10 to 0.85f)),
            PluginPreset("Metallic Bass", mapOf(0 to 2f, 1 to 4.8f, 2 to 1f, 3 to 1.4f, 4 to 0.65f, 5 to 0.18f, 6 to 0.2f, 7 to 0.002f, 8 to 0.28f, 9 to 0.40f, 10 to 0.12f)),
            PluginPreset("FM Brass", mapOf(0 to 1f, 1 to 2.8f, 2 to 2f, 3 to 0.9f, 4 to 0.45f, 5 to 0.8f, 6 to 0.45f, 7 to 0.045f, 8 to 0.35f, 9 to 0.72f, 10 to 0.22f))
        ),
        "inst.subsynth" to listOf(
            PluginPreset("Future Supersaw", mapOf(0 to 0.65f, 1 to 0.35f, 2 to 8500f, 3 to 0.18f, 4 to 0.55f, 5 to 4f, 6 to 0.08f, 7 to 0.008f, 8 to 0.35f, 9 to 0.78f, 10 to 0.28f)),
            PluginPreset("Dark Reese Bass", mapOf(0 to 0.55f, 1 to 0.75f, 2 to 720f, 3 to 0.32f, 4 to 0.35f, 5 to 1.2f, 6 to 0.28f, 7 to 0.02f, 8 to 0.5f, 9 to 0.85f, 10 to 0.3f)),
            PluginPreset("Cyber Space Pad", mapOf(0 to 0.85f, 1 to 0.25f, 2 to 2200f, 3 to 0.28f, 4 to 0.45f, 5 to 0.6f, 6 to 0.32f, 7 to 0.55f, 8 to 0.9f, 9 to 0.8f, 10 to 1.1f))
        ),
        "fx.reverb" to listOf(
            PluginPreset("Vocal Plate", mapOf(0 to 0.58f, 1 to 0.28f, 2 to 22f, 3 to 0.9f, 4 to 0.26f)),
            PluginPreset("Huge Hall", mapOf(0 to 0.88f, 1 to 0.42f, 2 to 38f, 3 to 1.0f, 4 to 0.42f)),
            PluginPreset("Tight Room", mapOf(0 to 0.28f, 1 to 0.55f, 2 to 6f, 3 to 0.65f, 4 to 0.18f))
        ),
        "fx.distortion" to listOf(
            PluginPreset("Warm Tape", mapOf(0 to 0f, 1 to 3.2f, 2 to 9500f, 3 to 0.45f, 4 to 0.85f)),
            PluginPreset("808 Crunch", mapOf(0 to 1f, 1 to 9.5f, 2 to 5400f, 3 to 0.72f, 4 to 0.72f)),
            PluginPreset("Lo-Fi Crush", mapOf(0 to 3f, 1 to 11f, 2 to 4800f, 3 to 0.65f, 4 to 0.80f))
        ),
        "fx.eq5" to listOf(
            PluginPreset("Flat Reset", mapOf(1 to 0f, 4 to 0f, 7 to 0f, 10 to 0f, 13 to 0f)),
            PluginPreset("Vocal Presence", mapOf(0 to 95f, 1 to -6f, 4 to -2.5f, 9 to 3500f, 10 to 3.8f, 12 to 10500f, 13 to 3.2f)),
            PluginPreset("808 Punch", mapOf(0 to 65f, 1 to 5.5f, 3 to 280f, 4 to -3.5f, 10 to 1.5f, 13 to 1.5f)),
            PluginPreset("Radio Lo-Fi", mapOf(0 to 320f, 1 to -16f, 6 to 1400f, 7 to 6.5f, 12 to 4200f, 13 to -15f))
        )
    )

    fun forPlugin(pluginId: String): List<PluginPreset> = presetsByPlugin[pluginId].orEmpty()
}
