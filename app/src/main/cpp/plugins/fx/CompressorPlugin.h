#pragma once

#include "plugins/IAudioPlugin.h"
#include <array>

namespace pocketfl {

class CompressorPlugin final : public IEffectPlugin {
public:
    enum ParamId : int32_t {
        kThresholdDb = 0, // -40..0 dB
        kRatio = 1,       // 1..20
        kAttackMs = 2,    // 0.5..100 ms
        kReleaseMs = 3,   // 20..1000 ms
        kMakeupDb = 4,    // 0..24 dB
        kMix = 5,         // 0..1 (parallel compression)
        kParamCount = 6
    };

    CompressorPlugin();

    const char* getId() const override { return "fx.compressor"; }
    const char* getName() const override { return "Compressor"; }
    void prepare(double sampleRate, int32_t maxBlockSize) override;
    void setParam(int32_t paramId, float value) override;
    float getParam(int32_t paramId) const override;
    std::span<const PluginParamSpec> getParamSpecs() const override;
    void reset() override;
    void process(float* inOutL, float* inOutR, int32_t numFrames) override;

private:
    double sampleRate_ = 48000.0;
    float envDb_ = -96.0f;
    std::array<float, kParamCount> params_{};
};

} // namespace pocketfl
