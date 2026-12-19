#pragma once

#include "plugins/IAudioPlugin.h"
#include <array>
#include <vector>

namespace pocketfl {

class ChorusPlugin final : public IEffectPlugin {
public:
    enum ParamId : int32_t {
        kRateHz = 0,   // 0.1..8.0 Hz
        kDepthMs = 1,  // 0.5..12.0 ms
        kFeedback = 2, // 0..0.75
        kMix = 3,      // 0..1
        kParamCount = 4
    };

    ChorusPlugin();

    const char* getId() const override { return "fx.chorus"; }
    const char* getName() const override { return "Stereo Chorus"; }
    void prepare(double sampleRate, int32_t maxBlockSize) override;
    void setParam(int32_t paramId, float value) override;
    float getParam(int32_t paramId) const override;
    std::span<const PluginParamSpec> getParamSpecs() const override;
    void reset() override;
    void process(float* inOutL, float* inOutR, int32_t numFrames) override;

private:
    double sampleRate_ = 48000.0;
    double lfoPhase_ = 0.0;
    std::array<float, kParamCount> params_{};
    std::vector<float> bufL_;
    std::vector<float> bufR_;
    size_t writeIdx_ = 0;
};

} // namespace pocketfl
