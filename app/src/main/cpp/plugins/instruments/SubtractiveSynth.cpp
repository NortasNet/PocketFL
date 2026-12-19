#include "plugins/instruments/SubtractiveSynth.h"
#include <cmath>

namespace pocketfl {

namespace {
constexpr PluginParamSpec kSubSpecs[] = {
    {SubtractiveSynth::kUnisonDetune, "Supersaw Detune", "%",  0.0f, 1.0f, 0.42f, false},
    {SubtractiveSynth::kSubMix,       "Sub Osc (-1 Oct)","%",  0.0f, 1.0f, 0.35f, false},
    {SubtractiveSynth::kCutoff,       "LP Cutoff",       "Hz", 60.0f, 18000.0f, 3800.0f, false},
    {SubtractiveSynth::kResonance,    "LP Resonance",    "%",  0.0f, 0.90f, 0.25f, false},
    {SubtractiveSynth::kFilterEnvAmt, "Filter Env",      "%",  0.0f, 1.0f, 0.55f, false},
    {SubtractiveSynth::kLfoRate,      "LFO Rate",        "Hz", 0.1f, 16.0f, 3.2f, false},
    {SubtractiveSynth::kLfoDepth,     "LFO -> Cutoff",   "%",  0.0f, 1.0f, 0.12f, false},
    {SubtractiveSynth::kAttack,       "Attack",          "s",  0.002f, 2.0f, 0.015f, false},
    {SubtractiveSynth::kDecay,        "Decay",           "s",  0.01f, 2.5f, 0.35f, false},
    {SubtractiveSynth::kSustain,      "Sustain",         "%",  0.0f, 1.0f, 0.70f, false},
    {SubtractiveSynth::kRelease,      "Release",         "s",  0.01f, 3.0f, 0.35f, false},
};

constexpr double kDetuneOffsets[5] = {-1.0, -0.45, 0.0, 0.45, 1.0};
constexpr float kPanL[5] = {0.92f, 0.72f, 0.5f, 0.28f, 0.08f};
constexpr float kPanR[5] = {0.08f, 0.28f, 0.5f, 0.72f, 0.92f};
} // namespace

SubtractiveSynth::SubtractiveSynth() {
    for (const auto& s : kSubSpecs) params_[s.id] = s.defaultVal;
}

void SubtractiveSynth::prepare(double sampleRate, int32_t /*maxBlockSize*/) {
    sampleRate_ = std::max(8000.0, sampleRate);
    allNotesOff();
}

std::span<const PluginParamSpec> SubtractiveSynth::getParamSpecs() const {
    return kSubSpecs;
}

void SubtractiveSynth::setParam(int32_t paramId, float value) {
    if (paramId < 0 || paramId >= kParamCount) return;
    const auto& s = kSubSpecs[paramId];
    params_[paramId] = dsp::clampf(value, s.minVal, s.maxVal);
}

float SubtractiveSynth::getParam(int32_t paramId) const {
    if (paramId < 0 || paramId >= kParamCount) return 0.0f;
    return params_[paramId];
}

void SubtractiveSynth::noteOn(int32_t midiNote, float velocity) {
    Voice* chosen = nullptr;
    uint64_t oldest = UINT64_MAX;
    for (auto& v : voices_) {
        if (!v.active) { chosen = &v; break; }
        if (v.age < oldest) { oldest = v.age; chosen = &v; }
    }
    if (!chosen) return;

    chosen->active = true;
    chosen->midiNote = midiNote;
    chosen->velocity = dsp::clampf(velocity, 0.05f, 1.0f);
    chosen->age = ++voiceCounter_;
    for (int k = 0; k < 5; ++k) chosen->sawPhase[k] = 0.17 * k;
    chosen->subPhase = 0.0;
    chosen->filterL.reset();
    chosen->filterR.reset();
    chosen->ampEnv.setParams(sampleRate_, params_[kAttack], params_[kDecay], params_[kSustain], params_[kRelease]);
    chosen->ampEnv.noteOn();
}

void SubtractiveSynth::noteOff(int32_t midiNote) {
    for (auto& v : voices_) {
        if (v.active && v.midiNote == midiNote) v.ampEnv.noteOff();
    }
}

void SubtractiveSynth::allNotesOff() {
    for (auto& v : voices_) {
        v.active = false;
        v.ampEnv.reset();
        v.filterL.reset();
        v.filterR.reset();
    }
}

void SubtractiveSynth::process(float* outL, float* outR, int32_t numFrames) {
    const double detuneSpan = static_cast<double>(params_[kUnisonDetune]) * 0.024;
    const float subMix = params_[kSubMix];
    const float baseCut = params_[kCutoff];
    const float res = params_[kResonance];
    const float fEnvAmt = params_[kFilterEnvAmt];
    const double lfoInc = kTwoPi * static_cast<double>(params_[kLfoRate]) / sampleRate_;
    const float lfoDepth = params_[kLfoDepth];

    for (auto& v : voices_) {
        if (!v.active) continue;
        v.ampEnv.setParams(sampleRate_, params_[kAttack], params_[kDecay], params_[kSustain], params_[kRelease]);

        const double baseFreq = dsp::midiToFreq(v.midiNote);
        const double subInc = (baseFreq * 0.5) / sampleRate_;
        double localLfo = lfoPhase_;

        for (int32_t i = 0; i < numFrames; ++i) {
            const float env = v.ampEnv.next();
            if (!v.ampEnv.isActive()) {
                v.active = false;
                break;
            }

            float sumL = 0.0f;
            float sumR = 0.0f;
            for (int k = 0; k < 5; ++k) {
                const double f = baseFreq * (1.0 + kDetuneOffsets[k] * detuneSpan);
                const double inc = f / sampleRate_;
                float saw = static_cast<float>(2.0 * v.sawPhase[k] - 1.0);
                saw -= dsp::polyBlep(v.sawPhase[k], inc);
                sumL += saw * kPanL[k];
                sumR += saw * kPanR[k];
                v.sawPhase[k] += inc;
                if (v.sawPhase[k] >= 1.0) v.sawPhase[k] -= 1.0;
            }

            const float sub = static_cast<float>(std::sin(v.subPhase * kTwoPi)) * subMix;
            v.subPhase += subInc;
            if (v.subPhase >= 1.0) v.subPhase -= 1.0;

            const float rawL = (sumL * 0.36f + sub * 0.35f) * v.velocity * 0.34f;
            const float rawR = (sumR * 0.36f + sub * 0.35f) * v.velocity * 0.34f;

            const float lfoMod = 1.0f + static_cast<float>(std::sin(localLfo)) * lfoDepth * 0.65f;
            localLfo += lfoInc;
            const float dynCut = dsp::clampf(baseCut * (1.0f + fEnvAmt * env * 2.4f) * lfoMod, 50.0f, 19000.0f);

            outL[i] += v.filterL.processLowpass(rawL, dynCut, res, sampleRate_) * env;
            outR[i] += v.filterR.processLowpass(rawR, dynCut, res, sampleRate_) * env;
        }
    }

    lfoPhase_ = std::fmod(lfoPhase_ + lfoInc * numFrames, kTwoPi);
}

} // namespace pocketfl
