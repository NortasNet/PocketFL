#include "plugins/fx/ChorusPlugin.h"
#include <algorithm>
#include <cmath>

namespace pocketfl {

namespace {
constexpr PluginParamSpec kChorusSpecs[] = {
    {ChorusPlugin::kRateHz,   "LFO Rate", "Hz", 0.1f, 8.0f,  1.2f,  false},
    {ChorusPlugin::kDepthMs,  "Depth",    "ms", 0.5f, 12.0f, 4.5f,  false},
    {ChorusPlugin::kFeedback, "Feedback", "%",  0.0f, 0.72f, 0.18f, false},
    {ChorusPlugin::kMix,      "Wet Mix",  "%",  0.0f, 1.0f,  0.40f, false},
};
} // namespace

ChorusPlugin::ChorusPlugin() {
    for (const auto& s : kChorusSpecs) params_[s.id] = s.defaultVal;
    prepare(48000.0, 512);
}

void ChorusPlugin::prepare(double sampleRate, int32_t /*maxBlockSize*/) {
    sampleRate_ = std::max(8000.0, sampleRate);
    const size_t len = static_cast<size_t>(sampleRate_ * 0.06) + 64;
    bufL_.assign(len, 0.0f);
    bufR_.assign(len, 0.0f);
    writeIdx_ = 0;
    lfoPhase_ = 0.0;
}

void ChorusPlugin::reset() {
    std::fill(bufL_.begin(), bufL_.end(), 0.0f);
    std::fill(bufR_.begin(), bufR_.end(), 0.0f);
    writeIdx_ = 0;
    lfoPhase_ = 0.0;
}

std::span<const PluginParamSpec> ChorusPlugin::getParamSpecs() const {
    return kChorusSpecs;
}

void ChorusPlugin::setParam(int32_t paramId, float value) {
    if (paramId < 0 || paramId >= kParamCount) return;
    const auto& s = kChorusSpecs[paramId];
    params_[paramId] = dsp::clampf(value, s.minVal, s.maxVal);
}

float ChorusPlugin::getParam(int32_t paramId) const {
    if (paramId < 0 || paramId >= kParamCount) return 0.0f;
    return params_[paramId];
}

void ChorusPlugin::process(float* inOutL, float* inOutR, int32_t numFrames) {
    const double lfoInc = kTwoPi * static_cast<double>(params_[kRateHz]) / sampleRate_;
    const double baseDelaySamp = sampleRate_ * 0.012;
    const double depthSamp = static_cast<double>(params_[kDepthMs]) * 0.001 * sampleRate_;
    const float fb = params_[kFeedback];
    const float wet = params_[kMix];
    const size_t len = bufL_.size();

    auto readFrac = [&](const std::vector<float>& buf, double delay) -> float {
        double rPos = static_cast<double>(writeIdx_) - delay;
        while (rPos < 0.0) rPos += static_cast<double>(len);
        const size_t i0 = static_cast<size_t>(rPos) % len;
        const size_t i1 = (i0 + 1) % len;
        const float frac = static_cast<float>(rPos - std::floor(rPos));
        return buf[i0] + (buf[i1] - buf[i0]) * frac;
    };

    for (int32_t i = 0; i < numFrames; ++i) {
        const double modL = (std::sin(lfoPhase_) * 0.5 + 0.5) * depthSamp;
        const double modR = (std::cos(lfoPhase_) * 0.5 + 0.5) * depthSamp;
        lfoPhase_ += lfoInc;
        if (lfoPhase_ >= kTwoPi) lfoPhase_ -= kTwoPi;

        const float dL = readFrac(bufL_, baseDelaySamp + modL);
        const float dR = readFrac(bufR_, baseDelaySamp + modR);

        const float dryL = inOutL[i];
        const float dryR = inOutR[i];

        bufL_[writeIdx_] = dsp::flushDenormal(dryL + dL * fb);
        bufR_[writeIdx_] = dsp::flushDenormal(dryR + dR * fb);
        if (++writeIdx_ >= len) writeIdx_ = 0;

        inOutL[i] = dryL * (1.0f - wet * 0.4f) + dL * wet;
        inOutR[i] = dryR * (1.0f - wet * 0.4f) + dR * wet;
    }
}

} // namespace pocketfl
