#pragma once

#include "plugins/IAudioPlugin.h"
#include <array>

namespace pocketfl {

class ThreeOscSynth final : public IInstrumentPlugin {
public:
    enum ParamId : int32_t {
        kOsc1Wave = 0,     // 0=Sine, 1=Tri, 2=Saw, 3=Square, 4=Noise
        kOsc2Wave = 1,
        kOsc2Coarse = 2,   // -24..+24 st
        kOsc2Mix = 3,      // 0..1
        kOsc3Wave = 4,
        kOsc3Coarse = 5,   // -24..+24 st
        kOsc3Mix = 6,      // 0..1
        kDetune = 7,       // 0..1 stereo detune
        kCutoff = 8,       // 80..18000 Hz
        kResonance = 9,    // 0..0.92
        kAttack = 10,      // 0.002..2.0 s
        kDecay = 11,       // 0.01..2.0 s
        kSustain = 12,     // 0..1
        kRelease = 13,     // 0.01..3.0 s
        kParamCount = 14
    };

    ThreeOscSynth();

    const char* getId() const override { return "inst.3xosc"; }
    const char* getName() const override { return "3xOsc"; }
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
        double ph1L = 0.0, ph1R = 0.0;
        double ph2L = 0.0, ph2R = 0.0;
        double ph3 = 0.0;
        dsp::AdsrEnvelope ampEnv;
        dsp::SvfFilter filterL;
        dsp::SvfFilter filterR;
    };

    float sampleWave(int wave, double phase, double inc);

    double sampleRate_ = 48000.0;
    uint64_t voiceCounter_ = 0;
    std::array<float, kParamCount> params_{};
    std::array<Voice, 16> voices_{};
    dsp::FastNoise noise_;
};

} // namespace pocketfl
