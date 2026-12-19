#pragma once

#include "plugins/IAudioPlugin.h"
#include "utils/WavLoader.h"
#include <array>
#include <vector>

namespace pocketfl {

class SamplerPlugin final : public IInstrumentPlugin {
public:
    enum ParamId : int32_t {
        kPitchSemis = 0,   // -24..+24 st
        kFineTune = 1,     // -100..+100 cents
        kStartTrim = 2,    // 0..0.95
        kEndTrim = 3,      // 0.05..1.0
        kOneShot = 4,      // 0=ADSR, 1=OneShot
        kReverse = 5,      // 0=Forward, 1=Reverse
        kCutoff = 6,       // 120..20000 Hz
        kHighpass = 7,     // 20..4000 Hz
        kAttack = 8,       // 0.001..1.0 s
        kDecay = 9,        // 0.01..2.0 s
        kSustain = 10,     // 0..1
        kRelease = 11,     // 0.005..2.0 s
        kParamCount = 12
    };

    // Built-in starter drum presets
    // 0=808 Kick, 1=Punchy Snare, 2=Trap Clap, 3=Closed Hat, 4=Open Hat, 5=808 Sub Bass, 6=Rim Perc
    SamplerPlugin();

    const char* getId() const override { return "inst.sampler"; }
    const char* getName() const override { return "Drum Sampler"; }
    void prepare(double sampleRate, int32_t maxBlockSize) override;
    void noteOn(int32_t midiNote, float velocity) override;
    void noteOff(int32_t midiNote) override;
    void allNotesOff() override;
    void setParam(int32_t paramId, float value) override;
    float getParam(int32_t paramId) const override;
    std::span<const PluginParamSpec> getParamSpecs() const override;
    void process(float* outL, float* outR, int32_t numFrames) override;

    bool loadWavFromMemory(const uint8_t* wavBytes, size_t sizeBytes);
    bool loadBuiltInDrum(int32_t presetIndex);
    std::vector<float> getWaveformPeaks(int32_t numPoints) const;

private:
    struct Voice {
        bool active = false;
        int32_t midiNote = 60;
        float velocity = 1.0f;
        uint64_t age = 0;
        double position = 0.0;
        double rate = 1.0;
        bool reverse = false;
        bool oneShot = true;
        dsp::AdsrEnvelope env;
        dsp::SvfFilter lpL, lpR;
        dsp::SvfFilter hpL, hpR;
    };

    double sampleRate_ = 48000.0;
    uint64_t voiceCounter_ = 0;
    AudioSampleBuffer sample_;
    std::array<float, kParamCount> params_{};
    std::array<Voice, 12> voices_{};
};

} // namespace pocketfl
