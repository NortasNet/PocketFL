#include "plugins/fx/ReverbPlugin.h"
#include <algorithm>

namespace pocketfl {

namespace {
constexpr PluginParamSpec kReverbSpecs[] = {
    {ReverbPlugin::kRoomSize, "Room Size",  "%",  0.10f, 0.96f, 0.62f, false},
    {ReverbPlugin::kDamping,  "HF Damping", "%",  0.0f,  0.95f, 0.35f, false},
    {ReverbPlugin::kPreDelay, "Pre-Delay",  "ms", 0.0f,  100.0f, 14.0f, false},
    {ReverbPlugin::kWidth,    "Stereo",     "%",  0.0f,  1.0f,  0.85f, false},
    {ReverbPlugin::kMix,      "Wet Mix",    "%",  0.0f,  1.0f,  0.28f, false},
};

constexpr int kCombTunings[8] = {1116, 1188, 1277, 1356, 1422, 1491, 1557, 1617};
constexpr int kAllpassTunings[4] = {556, 441, 341, 225};
constexpr int kStereoSpread = 23;
} // namespace

ReverbPlugin::ReverbPlugin() {
    for (const auto& s : kReverbSpecs) params_[s.id] = s.defaultVal;
    prepare(48000.0, 512);
}

void ReverbPlugin::prepare(double sampleRate, int32_t /*maxBlockSize*/) {
    sampleRate_ = std::max(8000.0, sampleRate);
    const double scale = sampleRate_ / 44100.0;
    for (int i = 0; i < 8; ++i) {
        combL_[i].init(static_cast<size_t>(kCombTunings[i] * scale));
        combR_[i].init(static_cast<size_t>((kCombTunings[i] + kStereoSpread) * scale));
    }
    for (int i = 0; i < 4; ++i) {
        apL_[i].init(static_cast<size_t>(kAllpassTunings[i] * scale));
        apR_[i].init(static_cast<size_t>((kAllpassTunings[i] + kStereoSpread) * scale));
    }
    preDelayBuf_.assign(static_cast<size_t>(sampleRate_ * 0.12) + 16, 0.0f);
    preDelayIdx_ = 0;
}

void ReverbPlugin::reset() {
    for (auto& c : combL_) c.clear();
    for (auto& c : combR_) c.clear();
    for (auto& a : apL_) a.clear();
    for (auto& a : apR_) a.clear();
    std::fill(preDelayBuf_.begin(), preDelayBuf_.end(), 0.0f);
    preDelayIdx_ = 0;
}

std::span<const PluginParamSpec> ReverbPlugin::getParamSpecs() const {
    return kReverbSpecs;
}

void ReverbPlugin::setParam(int32_t paramId, float value) {
    if (paramId < 0 || paramId >= kParamCount) return;
    const auto& s = kReverbSpecs[paramId];
    params_[paramId] = dsp::clampf(value, s.minVal, s.maxVal);
}

float ReverbPlugin::getParam(int32_t paramId) const {
    if (paramId < 0 || paramId >= kParamCount) return 0.0f;
    return params_[paramId];
}

void ReverbPlugin::process(float* inOutL, float* inOutR, int32_t numFrames) {
    const float fb = 0.28f + params_[kRoomSize] * 0.68f;
    const float damp = params_[kDamping] * 0.65f;
    const float width = params_[kWidth];
    const float wet = params_[kMix];
    const float dry = 1.0f - wet * 0.45f;

    const float wet1 = wet * (width * 0.5f + 0.5f);
    const float wet2 = wet * ((1.0f - width) * 0.5f);

    const size_t preBufLen = preDelayBuf_.size();
    const size_t preDelaySamples = std::min<size_t>(
        preBufLen - 1,
        static_cast<size_t>((params_[kPreDelay] * 0.001) * sampleRate_)
    );

    for (int32_t i = 0; i < numFrames; ++i) {
        const float dryL = inOutL[i];
        const float dryR = inOutR[i];
        const float monoIn = (dryL + dryR) * 0.015f;

        preDelayBuf_[preDelayIdx_] = monoIn;
        const size_t readIdx = (preDelayIdx_ + preBufLen - preDelaySamples) % preBufLen;
        const float delayedIn = preDelayBuf_[readIdx];
        if (++preDelayIdx_ >= preBufLen) preDelayIdx_ = 0;

        float outL = 0.0f;
        float outR = 0.0f;
        for (int c = 0; c < 8; ++c) {
            outL += combL_[c].process(delayedIn, fb, damp);
            outR += combR_[c].process(delayedIn, fb, damp);
        }
        for (int a = 0; a < 4; ++a) {
            outL = apL_[a].process(outL);
            outR = apR_[a].process(outR);
        }

        inOutL[i] = dryL * dry + outL * wet1 + outR * wet2;
        inOutR[i] = dryR * dry + outR * wet1 + outL * wet2;
    }
}

} // namespace pocketfl
