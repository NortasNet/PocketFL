#include "plugins/instruments/ThreeOscSynth.h"
#include <cmath>

namespace pocketfl {

namespace {
constexpr PluginParamSpec kThreeOscSpecs[] = {
    {ThreeOscSynth::kOsc1Wave,   "Osc 1 Wave",   "",    0.0f, 4.0f, 2.0f, true},
    {ThreeOscSynth::kOsc2Wave,   "Osc 2 Wave",   "",    0.0f, 4.0f, 3.0f, true},
    {ThreeOscSynth::kOsc2Coarse, "Osc 2 Pitch",  "st", -24.0f, 24.0f, -12.0f, true},
    {ThreeOscSynth::kOsc2Mix,    "Osc 2 Mix",    "%",   0.0f, 1.0f, 0.45f, false},
    {ThreeOscSynth::kOsc3Wave,   "Osc 3 Wave",   "",    0.0f, 4.0f, 0.0f, true},
    {ThreeOscSynth::kOsc3Coarse, "Osc 3 Pitch",  "st", -24.0f, 24.0f, 0.0f, true},
    {ThreeOscSynth::kOsc3Mix,    "Osc 3 Mix",    "%",   0.0f, 1.0f, 0.25f, false},
    {ThreeOscSynth::kDetune,     "Stereo Detune","%",   0.0f, 1.0f, 0.18f, false},
    {ThreeOscSynth::kCutoff,     "Filter Cutoff","Hz",  80.0f, 18000.0f, 6500.0f, false},
    {ThreeOscSynth::kResonance,  "Filter Res",   "%",   0.0f, 0.90f, 0.15f, false},
    {ThreeOscSynth::kAttack,     "Attack",       "s",   0.002f, 2.0f, 0.008f, false},
    {ThreeOscSynth::kDecay,      "Decay",        "s",   0.01f, 2.0f, 0.22f, false},
    {ThreeOscSynth::kSustain,    "Sustain",      "%",   0.0f, 1.0f, 0.65f, false},
    {ThreeOscSynth::kRelease,    "Release",      "s",   0.01f, 3.0f, 0.18f, false},
};
} // namespace

ThreeOscSynth::ThreeOscSynth() {
    for (const auto& s : kThreeOscSpecs) {
        params_[s.id] = s.defaultVal;
    }
}

void ThreeOscSynth::prepare(double sampleRate, int32_t /*maxBlockSize*/) {
    sampleRate_ = std::max(8000.0, sampleRate);
    allNotesOff();
}

std::span<const PluginParamSpec> ThreeOscSynth::getParamSpecs() const {
    return kThreeOscSpecs;
}

void ThreeOscSynth::setParam(int32_t paramId, float value) {
    if (paramId < 0 || paramId >= kParamCount) return;
    const auto& s = kThreeOscSpecs[paramId];
    params_[paramId] = dsp::clampf(value, s.minVal, s.maxVal);
}

float ThreeOscSynth::getParam(int32_t paramId) const {
    if (paramId < 0 || paramId >= kParamCount) return 0.0f;
    return params_[paramId];
}

void ThreeOscSynth::noteOn(int32_t midiNote, float velocity) {
    Voice* chosen = nullptr;
    uint64_t oldestAge = UINT64_MAX;
    for (auto& v : voices_) {
        if (!v.active) {
            chosen = &v;
            break;
        }
        if (v.age < oldestAge) {
            oldestAge = v.age;
            chosen = &v;
        }
    }
    if (!chosen) return;

    chosen->active = true;
    chosen->midiNote = midiNote;
    chosen->velocity = dsp::clampf(velocity, 0.05f, 1.0f);
    chosen->age = ++voiceCounter_;
    chosen->ph1L = 0.0;
    chosen->ph1R = 0.13;
    chosen->ph2L = 0.27;
    chosen->ph2R = 0.41;
    chosen->ph3 = 0.0;
    chosen->filterL.reset();
    chosen->filterR.reset();
    chosen->ampEnv.setParams(sampleRate_, params_[kAttack], params_[kDecay], params_[kSustain], params_[kRelease]);
    chosen->ampEnv.noteOn();
}

void ThreeOscSynth::noteOff(int32_t midiNote) {
    for (auto& v : voices_) {
        if (v.active && v.midiNote == midiNote) {
            v.ampEnv.noteOff();
        }
    }
}

void ThreeOscSynth::allNotesOff() {
    for (auto& v : voices_) {
        v.active = false;
        v.ampEnv.reset();
        v.filterL.reset();
        v.filterR.reset();
    }
}

float ThreeOscSynth::sampleWave(int wave, double phase, double inc) {
    switch (wave) {
        case 0: // Sine
            return static_cast<float>(std::sin(phase * kTwoPi));
        case 1: // Triangle
            return static_cast<float>(4.0 * std::fabs(phase - 0.5) - 1.0);
        case 2: { // PolyBLEP Saw
            float s = static_cast<float>(2.0 * phase - 1.0);
            s -= dsp::polyBlep(phase, inc);
            return s;
        }
        case 3: { // PolyBLEP Square
            float s = (phase < 0.5) ? 1.0f : -1.0f;
            s += dsp::polyBlep(phase, inc);
            s -= dsp::polyBlep(std::fmod(phase + 0.5, 1.0), inc);
            return s;
        }
        default: // Noise
            return noise_.next();
    }
}

void ThreeOscSynth::process(float* outL, float* outR, int32_t numFrames) {
    const int w1 = static_cast<int>(std::lround(params_[kOsc1Wave]));
    const int w2 = static_cast<int>(std::lround(params_[kOsc2Wave]));
    const int w3 = static_cast<int>(std::lround(params_[kOsc3Wave]));
    const double coarse2 = static_cast<double>(params_[kOsc2Coarse]);
    const double coarse3 = static_cast<double>(params_[kOsc3Coarse]);
    const float mix2 = params_[kOsc2Mix];
    const float mix3 = params_[kOsc3Mix];
    const double detuneRatio = 1.0 + static_cast<double>(params_[kDetune]) * 0.012;
    const float cutoff = params_[kCutoff];
    const float res = params_[kResonance];

    const float norm = 0.34f / (1.0f + mix2 + mix3);

    for (auto& v : voices_) {
        if (!v.active) continue;

        v.ampEnv.setParams(sampleRate_, params_[kAttack], params_[kDecay], params_[kSustain], params_[kRelease]);
        const double f1 = dsp::midiToFreq(v.midiNote);
        const double f2 = dsp::midiToFreq(v.midiNote + coarse2);
        const double f3 = dsp::midiToFreq(v.midiNote + coarse3);

        const double inc1L = f1 / sampleRate_;
        const double inc1R = (f1 * detuneRatio) / sampleRate_;
        const double inc2L = (f2 / detuneRatio) / sampleRate_;
        const double inc2R = f2 / sampleRate_;
        const double inc3 = f3 / sampleRate_;

        for (int32_t i = 0; i < numFrames; ++i) {
            const float env = v.ampEnv.next();
            if (!v.ampEnv.isActive()) {
                v.active = false;
                break;
            }

            const float o1L = sampleWave(w1, v.ph1L, inc1L);
            const float o1R = sampleWave(w1, v.ph1R, inc1R);
            const float o2L = sampleWave(w2, v.ph2L, inc2L) * mix2;
            const float o2R = sampleWave(w2, v.ph2R, inc2R) * mix2;
            const float o3 = sampleWave(w3, v.ph3, inc3) * mix3;

            const float rawL = (o1L + o2L + o3) * norm * v.velocity;
            const float rawR = (o1R + o2R + o3) * norm * v.velocity;

            const float dynCut = dsp::clampf(cutoff * (0.45f + 0.55f * env), 60.0f, 19000.0f);
            outL[i] += v.filterL.processLowpass(rawL, dynCut, res, sampleRate_) * env;
            outR[i] += v.filterR.processLowpass(rawR, dynCut, res, sampleRate_) * env;

            v.ph1L += inc1L; if (v.ph1L >= 1.0) v.ph1L -= 1.0;
            v.ph1R += inc1R; if (v.ph1R >= 1.0) v.ph1R -= 1.0;
            v.ph2L += inc2L; if (v.ph2L >= 1.0) v.ph2L -= 1.0;
            v.ph2R += inc2R; if (v.ph2R >= 1.0) v.ph2R -= 1.0;
            v.ph3 += inc3; if (v.ph3 >= 1.0) v.ph3 -= 1.0;
        }
    }
}

} // namespace pocketfl
