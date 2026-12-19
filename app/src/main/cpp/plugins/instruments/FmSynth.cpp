#include "plugins/instruments/FmSynth.h"
#include <cmath>

namespace pocketfl {

namespace {
constexpr PluginParamSpec kFmSpecs[] = {
    {FmSynth::kMod1Ratio,    "Mod 1 Ratio",   "x", 0.5f, 8.0f, 2.0f, false},
    {FmSynth::kMod1Index,    "Mod 1 Index",   "",  0.0f, 8.0f, 2.4f, false},
    {FmSynth::kMod2Ratio,    "Mod 2 Ratio",   "x", 0.5f, 8.0f, 3.0f, false},
    {FmSynth::kMod2Index,    "Mod 2 Index",   "",  0.0f, 6.0f, 0.8f, false},
    {FmSynth::kFeedback,     "Op Feedback",   "",  0.0f, 1.4f, 0.2f, false},
    {FmSynth::kModDecay,     "Mod Decay",     "s", 0.02f, 3.0f, 0.35f, false},
    {FmSynth::kStereoSpread, "Stereo Width",  "%", 0.0f, 1.0f, 0.35f, false},
    {FmSynth::kAttack,       "Attack",        "s", 0.002f, 1.5f, 0.005f, false},
    {FmSynth::kDecay,        "Decay",         "s", 0.01f, 2.5f, 0.35f, false},
    {FmSynth::kSustain,      "Sustain",       "%", 0.0f, 1.0f, 0.45f, false},
    {FmSynth::kRelease,      "Release",       "s", 0.01f, 3.0f, 0.25f, false},
};
} // namespace

FmSynth::FmSynth() {
    for (const auto& s : kFmSpecs) params_[s.id] = s.defaultVal;
}

void FmSynth::prepare(double sampleRate, int32_t /*maxBlockSize*/) {
    sampleRate_ = std::max(8000.0, sampleRate);
    allNotesOff();
}

std::span<const PluginParamSpec> FmSynth::getParamSpecs() const {
    return kFmSpecs;
}

void FmSynth::setParam(int32_t paramId, float value) {
    if (paramId < 0 || paramId >= kParamCount) return;
    const auto& s = kFmSpecs[paramId];
    params_[paramId] = dsp::clampf(value, s.minVal, s.maxVal);
}

float FmSynth::getParam(int32_t paramId) const {
    if (paramId < 0 || paramId >= kParamCount) return 0.0f;
    return params_[paramId];
}

void FmSynth::noteOn(int32_t midiNote, float velocity) {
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
    chosen->carPhaseL = 0.0;
    chosen->carPhaseR = 0.0;
    chosen->mod1Phase = 0.0;
    chosen->mod2Phase = 0.0;
    chosen->lastMod1 = 0.0f;
    chosen->modEnv = 1.0f;
    chosen->ampEnv.setParams(sampleRate_, params_[kAttack], params_[kDecay], params_[kSustain], params_[kRelease]);
    chosen->ampEnv.noteOn();
}

void FmSynth::noteOff(int32_t midiNote) {
    for (auto& v : voices_) {
        if (v.active && v.midiNote == midiNote) v.ampEnv.noteOff();
    }
}

void FmSynth::allNotesOff() {
    for (auto& v : voices_) {
        v.active = false;
        v.ampEnv.reset();
    }
}

void FmSynth::process(float* outL, float* outR, int32_t numFrames) {
    const double r1 = std::max(0.25, std::round(params_[kMod1Ratio] * 2.0) * 0.5);
    const double r2 = std::max(0.25, std::round(params_[kMod2Ratio] * 2.0) * 0.5);
    const float idx1 = params_[kMod1Index];
    const float idx2 = params_[kMod2Index];
    const float fb = params_[kFeedback];
    const float modDecayCoeff = std::exp(-1.0f / static_cast<float>(std::max(0.01, params_[kModDecay] * sampleRate_)));
    const double spreadDetune = 1.0 + static_cast<double>(params_[kStereoSpread]) * 0.005;

    for (auto& v : voices_) {
        if (!v.active) continue;
        v.ampEnv.setParams(sampleRate_, params_[kAttack], params_[kDecay], params_[kSustain], params_[kRelease]);

        const double baseFreq = dsp::midiToFreq(v.midiNote);
        const double incCarL = kTwoPi * baseFreq / sampleRate_;
        const double incCarR = kTwoPi * (baseFreq * spreadDetune) / sampleRate_;
        const double incM1 = kTwoPi * (baseFreq * r1) / sampleRate_;
        const double incM2 = kTwoPi * (baseFreq * r2) / sampleRate_;

        for (int32_t i = 0; i < numFrames; ++i) {
            const float env = v.ampEnv.next();
            if (!v.ampEnv.isActive()) {
                v.active = false;
                break;
            }
            v.modEnv = std::max(0.05f, v.modEnv * modDecayCoeff);

            const float m2 = static_cast<float>(std::sin(v.mod2Phase)) * idx2 * v.modEnv;
            const float m1 = static_cast<float>(std::sin(v.mod1Phase + fb * v.lastMod1 + m2));
            v.lastMod1 = m1;

            const float pm = m1 * idx1 * v.modEnv * v.velocity;
            const float sL = static_cast<float>(std::sin(v.carPhaseL + pm)) * env * v.velocity * 0.34f;
            const float sR = static_cast<float>(std::sin(v.carPhaseR - pm * 0.92f)) * env * v.velocity * 0.34f;

            outL[i] += sL;
            outR[i] += sR;

            v.carPhaseL += incCarL; if (v.carPhaseL >= kTwoPi) v.carPhaseL -= kTwoPi;
            v.carPhaseR += incCarR; if (v.carPhaseR >= kTwoPi) v.carPhaseR -= kTwoPi;
            v.mod1Phase += incM1;   if (v.mod1Phase >= kTwoPi) v.mod1Phase -= kTwoPi;
            v.mod2Phase += incM2;   if (v.mod2Phase >= kTwoPi) v.mod2Phase -= kTwoPi;
        }
    }
}

} // namespace pocketfl
