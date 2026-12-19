#pragma once

#include "plugins/IAudioPlugin.h"
#include "utils/Sf2Parser.h"
#include <array>
#include <string>
#include <vector>

namespace pocketfl {

class SoundFont2Plugin final : public IInstrumentPlugin {
public:
    enum ParamId : int32_t {
        kFilterCutoff = 0, // 100..20000 Hz (global override)
        kFilterRes = 1,    // 0..0.85
        kAttackScale = 2,  // 0.1..4.0x
        kReleaseScale = 3, // 0.1..4.0x
        kTranspose = 4,    // -24..+24 st
        kGain = 5,         // 0..1.5
        kParamCount = 6
    };

    SoundFont2Plugin();

    const char* getId() const override { return "inst.sf2"; }
    const char* getName() const override { return "SoundFont2 Player"; }
    void prepare(double sampleRate, int32_t maxBlockSize) override;
    void noteOn(int32_t midiNote, float velocity) override;
    void noteOff(int32_t midiNote) override;
    void allNotesOff() override;
    void setParam(int32_t paramId, float value) override;
    float getParam(int32_t paramId) const override;
    std::span<const PluginParamSpec> getParamSpecs() const override;
    void process(float* outL, float* outR, int32_t numFrames) override;

    bool loadSf2FromMemory(const uint8_t* sf2Bytes, size_t sizeBytes);
    void selectPreset(int32_t presetIndex);
    std::vector<std::string> getPresetNames() const;
    int32_t getSelectedPresetIndex() const { return selectedPreset_; }

private:
    struct Voice {
        bool active = false;
        int32_t midiNote = 60;
        float velocity = 1.0f;
        uint64_t age = 0;
        double position = 0.0;
        double rate = 1.0;
        bool releasing = false;
        Sf2SampleZone zone{};
        dsp::AdsrEnvelope env;
        dsp::SvfFilter filter;
    };

    void buildFallbackElectricPianoBank();

    double sampleRate_ = 48000.0;
    uint64_t voiceCounter_ = 0;
    Sf2Bank bank_;
    int32_t selectedPreset_ = 0;
    std::array<float, kParamCount> params_{};
    std::array<Voice, 24> voices_{};
};

} // namespace pocketfl
