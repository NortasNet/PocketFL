#pragma once

#include "plugins/IAudioPlugin.h"
#include <array>

namespace pocketfl {

class FmSynth final : public IInstrumentPlugin {
public:
    enum ParamId : int32_t {
        kMod1Ratio = 0,    // 0.5..8.0
        kMod1Index = 1,    // 0..8.0
        kMod2Ratio = 2,    // 0.5..8.0
        kMod2Index = 3,    // 0..6.0
        kFeedback = 4,     // 0..1.5
        kModDecay = 5,     // 0.02..3.0 s
        kStereoSpread = 6, // 0..1
        kAttack = 7,
        kDecay = 8,
        kSustain = 9,
        kRelease = 10,
        kParamCount = 11
    };

    FmSynth();

    const char* getId() const override { return "inst.fmsynth"; }
    const char* getName() const override { return "FM Sytrus"; }
    void prepare(double sampleRate, int32_t maxBlockSize) override;
    void noteOn(int32_t midiNote, float velocity) override;
    void noteOff(int32_t midiNote) override;
    void allNotesOff() override;
    void setParam(int32_t paramId, float value) override;
    float getParam(int32_t paramId) const override;
    std::span<const PluginParamSpec> getParamSpecs() const override;
    void process(float* outL, float* outR, int32_t numFrames) override;

private:
    struct Voice {
        bool active = false;
        int32_t midiNote = 60;
        float velocity = 1.0f;
        uint64_t age = 0;
        double carPhaseL = 0.0, carPhaseR = 0.0;
        double mod1Phase = 0.0, mod2Phase = 0.0;
        float lastMod1 = 0.0f;
        float modEnv = 1.0f;
        dsp::AdsrEnvelope ampEnv;
    };

    double sampleRate_ = 48000.0;
    uint64_t voiceCounter_ = 0;
    std::array<float, kParamCount> params_{};
    std::array<Voice, 16> voices_{};
};

} // namespace pocketfl
