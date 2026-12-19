#pragma once

#include "plugins/IAudioPlugin.h"
#include <array>

namespace pocketfl {

class DistortionPlugin final : public IEffectPlugin {
public:
    enum ParamId : int32_t {
        kMode = 0,   // 0=Soft, 1=Hard, 2=Wavefold, 3=Bitcrush
        kDrive = 1,  // 1..24
        kToneLp = 2, // 600..18000 Hz
        kMix = 3,    // 0..1
        kOutput = 4, // 0..1.5
        kParamCount = 5
    };

    DistortionPlugin();

    const char* getId() const override { return "fx.distortion"; }
    const char* getName() const override { return "Fast Dist"; }
    void prepare(double sampleRate, int32_t maxBlockSize) override;
    void setParam(int32_t paramId, float value) override;
    float getParam(int32_t paramId) const override;
    std::span<const PluginParamSpec> getParamSpecs() const override;
    void reset() override;
    void process(float* inOutL, float* inOutR, int32_t numFrames) override;

private:
    float shape(float x, int mode, float drive);

    double sampleRate_ = 48000.0;
    std::array<float, kParamCount> params_{};
    dsp::SvfFilter lpL_;
    dsp::SvfFilter lpR_;
    int holdCounter_ = 0;
    float heldL_ = 0.0f;
    float heldR_ = 0.0f;
};

} // namespace pocketfl
