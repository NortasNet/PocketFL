#include "plugins/PluginRegistry.h"

#include "plugins/instruments/ThreeOscSynth.h"
#include "plugins/instruments/FmSynth.h"
#include "plugins/instruments/SubtractiveSynth.h"
#include "plugins/instruments/SamplerPlugin.h"
#include "plugins/instruments/SoundFont2Plugin.h"

#include "plugins/fx/ParametricEqPlugin.h"
#include "plugins/fx/ReverbPlugin.h"
#include "plugins/fx/DelayPlugin.h"
#include "plugins/fx/CompressorPlugin.h"
#include "plugins/fx/DistortionPlugin.h"
#include "plugins/fx/ChorusPlugin.h"

namespace pocketfl {

std::unique_ptr<IInstrumentPlugin> PluginRegistry::createInstrument(const std::string& pluginId) {
    if (pluginId == "inst.3xosc") return std::make_unique<ThreeOscSynth>();
    if (pluginId == "inst.fmsynth") return std::make_unique<FmSynth>();
    if (pluginId == "inst.subsynth") return std::make_unique<SubtractiveSynth>();
    if (pluginId == "inst.sampler") return std::make_unique<SamplerPlugin>();
    if (pluginId == "inst.sf2") return std::make_unique<SoundFont2Plugin>();
    return nullptr;
}

std::unique_ptr<IEffectPlugin> PluginRegistry::createEffect(const std::string& pluginId) {
    if (pluginId == "fx.eq5") return std::make_unique<ParametricEqPlugin>();
    if (pluginId == "fx.reverb") return std::make_unique<ReverbPlugin>();
    if (pluginId == "fx.delay") return std::make_unique<DelayPlugin>();
    if (pluginId == "fx.compressor") return std::make_unique<CompressorPlugin>();
    if (pluginId == "fx.distortion") return std::make_unique<DistortionPlugin>();
    if (pluginId == "fx.chorus") return std::make_unique<ChorusPlugin>();
    return nullptr;
}

std::vector<PluginMetaInfo> PluginRegistry::listAllPlugins() {
    return {
        {"inst.3xosc", "3xOsc", true},
        {"inst.fmsynth", "FM Sytrus", true},
        {"inst.subsynth", "SuperSub Synth", true},
        {"inst.sampler", "Drum Sampler", true},
        {"inst.sf2", "SoundFont2 Player", true},
        {"fx.eq5", "Parametric EQ 2", false},
        {"fx.reverb", "Fruity Reverb", false},
        {"fx.delay", "Stereo Delay", false},
        {"fx.compressor", "Compressor", false},
        {"fx.distortion", "Fast Dist", false},
        {"fx.chorus", "Stereo Chorus", false}
    };
}

} // namespace pocketfl
