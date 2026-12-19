#pragma once

#include "plugins/IAudioPlugin.h"
#include <array>

namespace pocketfl {

class SubtractiveSynth final : public IInstrumentPlugin {
public:
    enum ParamId : int32_t {
        kUnisonDetune = 0, // 0..1
        kSubMix = 1,       // 0..1
        kCutoff = 2,       // 60..18000 Hz
        kResonance = 3,    // 0..0.92
        kFilterEnvAmt = 4, // 0..1
        kLfoRate = 5,      // 0.1..16 Hz
        kLfoDepth = 6,     // 0..1
        kAttack = 7,
        kDecay = 8,
        kSustain = 9,
        kRelease = 10,
        kParamCount = 11
    };

    SubtractiveSynth();

    const char* getId() const override { return "inst.subsynth"; }
    const char* getName() const override { return "SuperSub Synth"; }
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
        std::array<double, 5> sawPhase{};
        double subPhase = 0.0;
        dsp::AdsrEnvelope ampEnv;
        dsp::SvfFilter filterL;
        dsp::SvfFilter filterR;
    };

    double sampleRate_ = 48000.0;
    uint64_t voiceCounter_ = 0;
    double lfoPhase_ = 0.0;
    std::array<float, kParamCount> params_{};
    std::array<Voice, 12> voices_{};
};

} // namespace pocketfl
