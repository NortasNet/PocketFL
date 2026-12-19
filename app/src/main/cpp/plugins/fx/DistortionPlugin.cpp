#include "plugins/fx/DistortionPlugin.h"
#include <cmath>

namespace pocketfl {

namespace {
constexpr PluginParamSpec kDistSpecs[] = {
    {DistortionPlugin::kMode,   "Mode",    "",   0.0f,   3.0f,     0.0f,    true},
    {DistortionPlugin::kDrive,  "Drive",   "x",  1.0f,   24.0f,    4.5f,    false},
    {DistortionPlugin::kToneLp, "Tone LP", "Hz", 600.0f, 18000.0f, 8500.0f, false},
    {DistortionPlugin::kMix,    "Mix",     "%",  0.0f,   1.0f,     0.65f,   false},
    {DistortionPlugin::kOutput, "Output",  "",   0.0f,   1.5f,     0.80f,   false},
};
} // namespace

DistortionPlugin::DistortionPlugin() {
    for (const auto& s : kDistSpecs) params_[s.id] = s.defaultVal;
}

void DistortionPlugin::prepare(double sampleRate, int32_t /*maxBlockSize*/) {
    sampleRate_ = std::max(8000.0, sampleRate);
    reset();
}

void DistortionPlugin::reset() {
    lpL_.reset();
    lpR_.reset();
    holdCounter_ = 0;
    heldL_ = 0.0f;
    heldR_ = 0.0f;
}

std::span<const PluginParamSpec> DistortionPlugin::getParamSpecs() const {
    return kDistSpecs;
}

void DistortionPlugin::setParam(int32_t paramId, float value) {
    if (paramId < 0 || paramId >= kParamCount) return;
    const auto& s = kDistSpecs[paramId];
    params_[paramId] = dsp::clampf(value, s.minVal, s.maxVal);
}

float DistortionPlugin::getParam(int32_t paramId) const {
    if (paramId < 0 || paramId >= kParamCount) return 0.0f;
    return params_[paramId];
}

float DistortionPlugin::shape(float x, int mode, float drive) {
    const float d = x * drive;
    switch (mode) {
        case 0: // Warm tanh soft clip
            return std::tanh(d);
        case 1: // Hard clip
            return dsp::clampf(d, -0.85f, 0.85f);
        case 2: // Sine wavefolder
            return std::sin(d * 1.4f);
        default: { // Bitcrush quantize
            const float bits = std::max(2.0f, 12.0f - (drive - 1.0f) * 0.42f);
            const float steps = std::pow(2.0f, bits);
            return std::round(dsp::clampf(x, -1.0f, 1.0f) * steps) / steps;
        }
    }
}

void DistortionPlugin::process(float* inOutL, float* inOutR, int32_t numFrames) {
    const int mode = static_cast<int>(std::lround(params_[kMode]));
    const float drive = params_[kDrive];
    const float tone = params_[kToneLp];
    const float mix = params_[kMix];
    const float outGain = params_[kOutput];
    const int downsample = (mode == 3) ? std::max(1, static_cast<int>(drive * 0.5f)) : 1;

    for (int32_t i = 0; i < numFrames; ++i) {
        const float dryL = inOutL[i];
        const float dryR = inOutR[i];

        float wL = 0.0f, wR = 0.0f;
        if (mode == 3) {
            if (holdCounter_ <= 0) {
                heldL_ = shape(dryL, mode, drive);
                heldR_ = shape(dryR, mode, drive);
                holdCounter_ = downsample;
            }
            --holdCounter_;
            wL = heldL_;
            wR = heldR_;
        } else {
            wL = shape(dryL, mode, drive);
            wR = shape(dryR, mode, drive);
        }

        wL = lpL_.processLowpass(wL, tone, 0.1f, sampleRate_) * outGain;
        wR = lpR_.processLowpass(wR, tone, 0.1f, sampleRate_) * outGain;

        inOutL[i] = dryL * (1.0f - mix) + wL * mix;
        inOutR[i] = dryR * (1.0f - mix) + wR * mix;
    }
}

} // namespace pocketfl
