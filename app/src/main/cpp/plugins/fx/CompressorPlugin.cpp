#include "plugins/fx/CompressorPlugin.h"
#include <algorithm>
#include <cmath>

namespace pocketfl {

namespace {
constexpr PluginParamSpec kCompSpecs[] = {
    {CompressorPlugin::kThresholdDb, "Threshold", "dB", -40.0f, 0.0f,   -14.0f, false},
    {CompressorPlugin::kRatio,       "Ratio",     ":1",  1.0f,  20.0f,   4.0f,  false},
    {CompressorPlugin::kAttackMs,    "Attack",    "ms",  0.5f,  100.0f,  8.0f,  false},
    {CompressorPlugin::kReleaseMs,   "Release",   "ms",  20.0f, 1000.0f, 120.0f,false},
    {CompressorPlugin::kMakeupDb,    "Makeup",    "dB",  0.0f,  24.0f,   3.0f,  false},
    {CompressorPlugin::kMix,         "Mix",       "%",   0.0f,  1.0f,    1.0f,  false},
};
} // namespace

CompressorPlugin::CompressorPlugin() {
    for (const auto& s : kCompSpecs) params_[s.id] = s.defaultVal;
}

void CompressorPlugin::prepare(double sampleRate, int32_t /*maxBlockSize*/) {
    sampleRate_ = std::max(8000.0, sampleRate);
    reset();
}

void CompressorPlugin::reset() {
    envDb_ = -96.0f;
}

std::span<const PluginParamSpec> CompressorPlugin::getParamSpecs() const {
    return kCompSpecs;
}

void CompressorPlugin::setParam(int32_t paramId, float value) {
    if (paramId < 0 || paramId >= kParamCount) return;
    const auto& s = kCompSpecs[paramId];
    params_[paramId] = dsp::clampf(value, s.minVal, s.maxVal);
}

float CompressorPlugin::getParam(int32_t paramId) const {
    if (paramId < 0 || paramId >= kParamCount) return 0.0f;
    return params_[paramId];
}

void CompressorPlugin::process(float* inOutL, float* inOutR, int32_t numFrames) {
    const float thresh = params_[kThresholdDb];
    const float ratio = std::max(1.0f, params_[kRatio]);
    const float attCoeff = std::exp(-1.0f / static_cast<float>(std::max(1.0, params_[kAttackMs] * 0.001 * sampleRate_)));
    const float relCoeff = std::exp(-1.0f / static_cast<float>(std::max(1.0, params_[kReleaseMs] * 0.001 * sampleRate_)));
    const float makeup = dsp::dbToGain(params_[kMakeupDb]);
    const float mix = params_[kMix];
    constexpr float kKnee = 6.0f;

    for (int32_t i = 0; i < numFrames; ++i) {
        const float dryL = inOutL[i];
        const float dryR = inOutR[i];
        const float detector = std::max(std::fabs(dryL), std::fabs(dryR));
        const float inDb = 20.0f * std::log10(std::max(1e-5f, detector));

        const float coeff = (inDb > envDb_) ? attCoeff : relCoeff;
        envDb_ = coeff * envDb_ + (1.0f - coeff) * inDb;

        float overDb = envDb_ - thresh;
        float gainReductionDb = 0.0f;
        if (overDb > kKnee * 0.5f) {
            gainReductionDb = overDb * (1.0f - 1.0f / ratio);
        } else if (overDb > -kKnee * 0.5f) {
            const float x = overDb + kKnee * 0.5f;
            gainReductionDb = (1.0f - 1.0f / ratio) * (x * x) / (2.0f * kKnee);
        }

        const float gain = dsp::dbToGain(-gainReductionDb) * makeup;
        const float wetL = dryL * gain;
        const float wetR = dryR * gain;
        inOutL[i] = dryL * (1.0f - mix) + wetL * mix;
        inOutR[i] = dryR * (1.0f - mix) + wetR * mix;
    }
}

} // namespace pocketfl
