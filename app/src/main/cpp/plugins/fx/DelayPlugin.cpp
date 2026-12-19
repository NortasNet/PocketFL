#include "plugins/fx/DelayPlugin.h"
#include <algorithm>
#include <cmath>

namespace pocketfl {

namespace {
constexpr PluginParamSpec kDelaySpecs[] = {
    {DelayPlugin::kTimeMs,   "Time",      "ms", 20.0f,  1200.0f, 350.0f, false},
    {DelayPlugin::kSyncDiv,  "BPM Sync",  "",   0.0f,   5.0f,    3.0f,   true},
    {DelayPlugin::kFeedback, "Feedback",  "%",  0.0f,   0.88f,   0.42f,  false},
    {DelayPlugin::kPingPong, "Ping-Pong", "",   0.0f,   1.0f,    1.0f,   true},
    {DelayPlugin::kToneLp,   "Tone LP",   "Hz", 600.0f, 16000.0f, 5200.0f, false},
    {DelayPlugin::kMix,      "Wet Mix",   "%",  0.0f,   1.0f,    0.26f,  false},
};
} // namespace

DelayPlugin::DelayPlugin() {
    for (const auto& s : kDelaySpecs) params_[s.id] = s.defaultVal;
    prepare(48000.0, 512);
}

void DelayPlugin::prepare(double sampleRate, int32_t /*maxBlockSize*/) {
    sampleRate_ = std::max(8000.0, sampleRate);
    const size_t maxSamples = static_cast<size_t>(sampleRate_ * 2.2) + 64;
    bufL_.assign(maxSamples, 0.0f);
    bufR_.assign(maxSamples, 0.0f);
    writeIdx_ = 0;
    lpL_.reset();
    lpR_.reset();
}

void DelayPlugin::reset() {
    std::fill(bufL_.begin(), bufL_.end(), 0.0f);
    std::fill(bufR_.begin(), bufR_.end(), 0.0f);
    writeIdx_ = 0;
    lpL_.reset();
    lpR_.reset();
}

std::span<const PluginParamSpec> DelayPlugin::getParamSpecs() const {
    return kDelaySpecs;
}

void DelayPlugin::setParam(int32_t paramId, float value) {
    if (paramId < 0 || paramId >= kParamCount) return;
    const auto& s = kDelaySpecs[paramId];
    params_[paramId] = dsp::clampf(value, s.minVal, s.maxVal);
}

float DelayPlugin::getParam(int32_t paramId) const {
    if (paramId < 0 || paramId >= kParamCount) return 0.0f;
    return params_[paramId];
}

void DelayPlugin::process(float* inOutL, float* inOutR, int32_t numFrames) {
    const int sync = static_cast<int>(std::lround(params_[kSyncDiv]));
    double delaySec = static_cast<double>(params_[kTimeMs]) * 0.001;
    if (sync > 0) {
        const double beatSec = 60.0 / static_cast<double>(bpm_);
        switch (sync) {
            case 1: delaySec = beatSec * 0.25; break; // 1/16
            case 2: delaySec = beatSec * 0.50; break; // 1/8
            case 3: delaySec = beatSec * 0.75; break; // 1/8 dotted
            case 4: delaySec = beatSec * 1.00; break; // 1/4
            default: delaySec = beatSec * 2.00; break; // 1/2
        }
    }

    const size_t bufLen = bufL_.size();
    const size_t delaySamples = std::clamp<size_t>(
        static_cast<size_t>(delaySec * sampleRate_),
        16,
        bufLen - 2
    );

    const float fb = params_[kFeedback];
    const bool pingPong = params_[kPingPong] >= 0.5f;
    const float toneLp = params_[kToneLp];
    const float wet = params_[kMix];

    for (int32_t i = 0; i < numFrames; ++i) {
        const size_t readIdx = (writeIdx_ + bufLen - delaySamples) % bufLen;
        const float delL = lpL_.processLowpass(bufL_[readIdx], toneLp, 0.08f, sampleRate_);
        const float delR = lpR_.processLowpass(bufR_[readIdx], toneLp, 0.08f, sampleRate_);

        const float dryL = inOutL[i];
        const float dryR = inOutR[i];

        if (pingPong) {
            bufL_[writeIdx_] = dsp::flushDenormal((dryL + dryR) * 0.5f + delR * fb);
            bufR_[writeIdx_] = dsp::flushDenormal(delL * fb);
        } else {
            bufL_[writeIdx_] = dsp::flushDenormal(dryL + delL * fb);
            bufR_[writeIdx_] = dsp::flushDenormal(dryR + delR * fb);
        }

        inOutL[i] = dryL + delL * wet;
        inOutR[i] = dryR + delR * wet;

        if (++writeIdx_ >= bufLen) writeIdx_ = 0;
    }
}

} // namespace pocketfl
