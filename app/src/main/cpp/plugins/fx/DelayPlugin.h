#pragma once

#include "plugins/IAudioPlugin.h"
#include <array>
#include <vector>

namespace pocketfl {

class DelayPlugin final : public IEffectPlugin {
public:
    enum ParamId : int32_t {
        kTimeMs = 0,    // 20..1200 ms (used when Sync = 0)
        kSyncDiv = 1,   // 0=Free, 1=1/16, 2=1/8, 3=1/8D, 4=1/4, 5=1/2
        kFeedback = 2,  // 0..0.90
        kPingPong = 3,  // 0=Stereo, 1=PingPong
        kToneLp = 4,    // 600..16000 Hz
        kMix = 5,       // 0..1
        kParamCount = 6
    };

    DelayPlugin();

    const char* getId() const override { return "fx.delay"; }
    const char* getName() const override { return "Stereo Delay"; }
    void prepare(double sampleRate, int32_t maxBlockSize) override;
    void setTempoBpm(float bpm) override { bpm_ = dsp::clampf(bpm, 40.0f, 240.0f); }
    void setParam(int32_t paramId, float value) override;
    float getParam(int32_t paramId) const override;
    std::span<const PluginParamSpec> getParamSpecs() const override;
    void reset() override;
    void process(float* inOutL, float* inOutR, int32_t numFrames) override;

private:
    double sampleRate_ = 48000.0;
    float bpm_ = 128.0f;
    std::array<float, kParamCount> params_{};
    std::vector<float> bufL_;
    std::vector<float> bufR_;
    size_t writeIdx_ = 0;
    dsp::SvfFilter lpL_;
    dsp::SvfFilter lpR_;
};

} // namespace pocketfl
