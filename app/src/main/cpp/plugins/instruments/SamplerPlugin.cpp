#include "plugins/instruments/SamplerPlugin.h"
#include <algorithm>
#include <cmath>

namespace pocketfl {

namespace {
constexpr PluginParamSpec kSamplerSpecs[] = {
    {SamplerPlugin::kPitchSemis, "Pitch",      "st", -24.0f, 24.0f, 0.0f, true},
    {SamplerPlugin::kFineTune,   "Fine Tune",  "ct", -100.0f, 100.0f, 0.0f, false},
    {SamplerPlugin::kStartTrim,  "Start Trim", "%",   0.0f, 0.90f, 0.0f, false},
    {SamplerPlugin::kEndTrim,    "End Trim",   "%",   0.10f, 1.0f, 1.0f, false},
    {SamplerPlugin::kOneShot,    "One-Shot",   "",    0.0f, 1.0f, 1.0f, true},
    {SamplerPlugin::kReverse,    "Reverse",    "",    0.0f, 1.0f, 0.0f, true},
    {SamplerPlugin::kCutoff,     "Lowpass",    "Hz",  120.0f, 20000.0f, 20000.0f, false},
    {SamplerPlugin::kHighpass,   "Highpass",   "Hz",  20.0f, 4000.0f, 20.0f, false},
    {SamplerPlugin::kAttack,     "Attack",     "s",   0.001f, 1.0f, 0.001f, false},
    {SamplerPlugin::kDecay,      "Decay",      "s",   0.01f, 2.0f, 0.40f, false},
    {SamplerPlugin::kSustain,    "Sustain",    "%",   0.0f, 1.0f, 1.0f, false},
    {SamplerPlugin::kRelease,    "Release",    "s",   0.005f, 2.0f, 0.08f, false},
};
} // namespace

SamplerPlugin::SamplerPlugin() {
    for (const auto& s : kSamplerSpecs) params_[s.id] = s.defaultVal;
    loadBuiltInDrum(0); // Default 808 Kick
}

void SamplerPlugin::prepare(double sampleRate, int32_t /*maxBlockSize*/) {
    sampleRate_ = std::max(8000.0, sampleRate);
    allNotesOff();
}

std::span<const PluginParamSpec> SamplerPlugin::getParamSpecs() const {
    return kSamplerSpecs;
}

void SamplerPlugin::setParam(int32_t paramId, float value) {
    if (paramId < 0 || paramId >= kParamCount) return;
    const auto& s = kSamplerSpecs[paramId];
    params_[paramId] = dsp::clampf(value, s.minVal, s.maxVal);
}

float SamplerPlugin::getParam(int32_t paramId) const {
    if (paramId < 0 || paramId >= kParamCount) return 0.0f;
    return params_[paramId];
}

bool SamplerPlugin::loadWavFromMemory(const uint8_t* wavBytes, size_t sizeBytes) {
    AudioSampleBuffer loaded;
    if (!WavLoader::loadFromMemory(wavBytes, sizeBytes, loaded)) return false;
    allNotesOff();
    sample_ = std::move(loaded);
    return true;
}

bool SamplerPlugin::loadBuiltInDrum(int32_t presetIndex) {
    allNotesOff();
    const uint32_t sr = 48000;
    sample_.sampleRate = sr;
    dsp::FastNoise rng;
    rng.state = 0x51A7BEEFu + static_cast<uint32_t>(presetIndex * 997);

    auto alloc = [&](double durationSec) {
        const size_t n = static_cast<size_t>(std::max(1024.0, durationSec * sr));
        sample_.left.assign(n, 0.0f);
        sample_.right.assign(n, 0.0f);
        return n;
    };

    switch (presetIndex) {
        case 0: { // 808 Punchy Kick
            const size_t n = alloc(0.45);
            double phase = 0.0;
            for (size_t i = 0; i < n; ++i) {
                const double t = static_cast<double>(i) / sr;
                const double freq = 46.0 + 175.0 * std::exp(-t * 36.0);
                phase += kTwoPi * freq / sr;
                const float amp = static_cast<float>(std::exp(-t * 7.5));
                const float click = static_cast<float>(std::exp(-t * 280.0)) * 0.45f * rng.next();
                const float s = dsp::softClip((static_cast<float>(std::sin(phase)) * amp + click) * 1.35f) * 0.92f;
                sample_.left[i] = s;
                sample_.right[i] = s;
            }
            break;
        }
        case 1: { // Punchy Snare
            const size_t n = alloc(0.28);
            double phase = 0.0;
            dsp::SvfFilter hp;
            for (size_t i = 0; i < n; ++i) {
                const double t = static_cast<double>(i) / sr;
                const double freq = 170.0 + 95.0 * std::exp(-t * 45.0);
                phase += kTwoPi * freq / sr;
                const float body = static_cast<float>(std::sin(phase) * std::exp(-t * 18.0)) * 0.65f;
                const float noise = hp.processHighpass(rng.next(), 1100.0f, 0.1f, sr) * static_cast<float>(std::exp(-t * 15.0)) * 0.72f;
                const float s = dsp::softClip((body + noise) * 1.25f) * 0.88f;
                sample_.left[i] = s;
                sample_.right[i] = s * 0.98f;
            }
            break;
        }
        case 2: { // Trap Clap (multi-burst)
            const size_t n = alloc(0.32);
            dsp::SvfFilter hpL, hpR, lpL, lpR;
            for (size_t i = 0; i < n; ++i) {
                const double t = static_cast<double>(i) / sr;
                float env = 0.0f;
                if (t < 0.036) {
                    const double mod = std::fmod(t, 0.012);
                    env = static_cast<float>(std::exp(-mod * 220.0));
                } else {
                    env = static_cast<float>(std::exp(-(t - 0.036) * 14.0));
                }
                const float nL = lpL.processLowpass(hpL.processHighpass(rng.next(), 900.0f, 0.2f, sr), 6500.0f, 0.1f, sr);
                const float nR = lpR.processLowpass(hpR.processHighpass(rng.next(), 950.0f, 0.2f, sr), 6200.0f, 0.1f, sr);
                sample_.left[i] = dsp::softClip(nL * env * 1.6f) * 0.85f;
                sample_.right[i] = dsp::softClip(nR * env * 1.6f) * 0.85f;
            }
            break;
        }
        case 3: { // Closed Hi-Hat
            const size_t n = alloc(0.09);
            dsp::SvfFilter hp;
            for (size_t i = 0; i < n; ++i) {
                const double t = static_cast<double>(i) / sr;
                const float env = static_cast<float>(std::exp(-t * 52.0));
                const float metallic = static_cast<float>(
                    std::sin(kTwoPi * 3140.0 * t) + std::sin(kTwoPi * 4720.0 * t) + std::sin(kTwoPi * 6890.0 * t)
                ) * 0.18f;
                const float s = hp.processHighpass(rng.next() + metallic, 6500.0f, 0.15f, sr) * env * 0.85f;
                sample_.left[i] = s;
                sample_.right[i] = s;
            }
            break;
        }
        case 4: { // Open Hi-Hat
            const size_t n = alloc(0.42);
            dsp::SvfFilter hpL, hpR;
            for (size_t i = 0; i < n; ++i) {
                const double t = static_cast<double>(i) / sr;
                const float env = static_cast<float>(std::exp(-t * 7.8));
                const float metallic = static_cast<float>(
                    std::sin(kTwoPi * 3120.0 * t) + std::sin(kTwoPi * 5410.0 * t) + std::sin(kTwoPi * 7820.0 * t)
                ) * 0.20f;
                sample_.left[i] = hpL.processHighpass(rng.next() + metallic, 5800.0f, 0.2f, sr) * env * 0.78f;
                sample_.right[i] = hpR.processHighpass(rng.next() + metallic, 6000.0f, 0.2f, sr) * env * 0.78f;
            }
            break;
        }
        case 5: { // 808 Sub Bass (tuned to C5 root = 60 -> 65.41 Hz C2 fundamental)
            const size_t n = alloc(0.95);
            double phase = 0.0;
            for (size_t i = 0; i < n; ++i) {
                const double t = static_cast<double>(i) / sr;
                const double freq = 65.406 + 42.0 * std::exp(-t * 48.0);
                phase += kTwoPi * freq / sr;
                const float amp = static_cast<float>(std::exp(-t * 2.1));
                const float raw = static_cast<float>(std::sin(phase)) * 0.85f + static_cast<float>(std::sin(phase * 2.0)) * 0.18f;
                const float s = dsp::softClip(raw * 1.45f) * amp * 0.88f;
                sample_.left[i] = s;
                sample_.right[i] = s;
            }
            break;
        }
        default: { // Rim / Perc
            const size_t n = alloc(0.14);
            double ph1 = 0.0, ph2 = 0.0;
            for (size_t i = 0; i < n; ++i) {
                const double t = static_cast<double>(i) / sr;
                ph1 += kTwoPi * (490.0 + 180.0 * std::exp(-t * 90.0)) / sr;
                ph2 += kTwoPi * 1680.0 / sr;
                const float env = static_cast<float>(std::exp(-t * 34.0));
                const float s = dsp::softClip((static_cast<float>(std::sin(ph1)) * 0.75f + static_cast<float>(std::sin(ph2)) * 0.35f) * 1.3f) * env * 0.85f;
                sample_.left[i] = s;
                sample_.right[i] = s;
            }
            break;
        }
    }
    return true;
}

std::vector<float> SamplerPlugin::getWaveformPeaks(int32_t numPoints) const {
    std::vector<float> peaks(static_cast<size_t>(std::max(0, numPoints)), 0.0f);
    if (sample_.empty() || numPoints <= 0) return peaks;

    const size_t total = sample_.numFrames();
    const double bucketSize = static_cast<double>(total) / static_cast<double>(numPoints);
    for (int32_t i = 0; i < numPoints; ++i) {
        const size_t s = static_cast<size_t>(i * bucketSize);
        const size_t e = std::min(total, std::max(s + 1, static_cast<size_t>((i + 1) * bucketSize)));
        float maxAbs = 0.0f;
        for (size_t k = s; k < e; ++k) {
            maxAbs = std::max(maxAbs, std::max(std::fabs(sample_.left[k]), std::fabs(sample_.right[k])));
        }
        peaks[static_cast<size_t>(i)] = maxAbs;
    }
    return peaks;
}

void SamplerPlugin::noteOn(int32_t midiNote, float velocity) {
    if (sample_.empty()) return;

    Voice* chosen = nullptr;
    uint64_t oldest = UINT64_MAX;
    for (auto& v : voices_) {
        if (!v.active) { chosen = &v; break; }
        if (v.age < oldest) { oldest = v.age; chosen = &v; }
    }
    if (!chosen) return;

    const double total = static_cast<double>(sample_.numFrames());
    const double trimStart = dsp::clampf(params_[kStartTrim], 0.0f, 0.92f) * total;
    const double trimEnd = std::max(trimStart + 32.0, dsp::clampf(params_[kEndTrim], 0.08f, 1.0f) * total);

    const double pitchOffsetSemis = static_cast<double>(midiNote - 60) +
                                    static_cast<double>(params_[kPitchSemis]) +
                                    static_cast<double>(params_[kFineTune]) * 0.01;
    const double pitchFactor = std::pow(2.0, pitchOffsetSemis / 12.0);
    const double baseRate = (static_cast<double>(sample_.sampleRate) / sampleRate_) * pitchFactor;

    chosen->active = true;
    chosen->midiNote = midiNote;
    chosen->velocity = dsp::clampf(velocity, 0.05f, 1.0f);
    chosen->age = ++voiceCounter_;
    chosen->reverse = params_[kReverse] >= 0.5f;
    chosen->oneShot = params_[kOneShot] >= 0.5f;
    chosen->position = chosen->reverse ? (trimEnd - 1.0) : trimStart;
    chosen->rate = baseRate;
    chosen->lpL.reset();
    chosen->lpR.reset();
    chosen->hpL.reset();
    chosen->hpR.reset();
    chosen->env.setParams(sampleRate_, params_[kAttack], params_[kDecay], params_[kSustain], params_[kRelease]);
    chosen->env.noteOn();
}

void SamplerPlugin::noteOff(int32_t midiNote) {
    for (auto& v : voices_) {
        if (v.active && v.midiNote == midiNote && !v.oneShot) {
            v.env.noteOff();
        }
    }
}

void SamplerPlugin::allNotesOff() {
    for (auto& v : voices_) {
        v.active = false;
        v.env.reset();
    }
}

void SamplerPlugin::process(float* outL, float* outR, int32_t numFrames) {
    if (sample_.empty()) return;

    const size_t total = sample_.numFrames();
    const double trimStart = dsp::clampf(params_[kStartTrim], 0.0f, 0.92f) * static_cast<double>(total);
    const double trimEnd = std::max(trimStart + 32.0, dsp::clampf(params_[kEndTrim], 0.08f, 1.0f) * static_cast<double>(total));
    const float lpCut = params_[kCutoff];
    const float hpCut = params_[kHighpass];
    const bool useLp = lpCut < 19500.0f;
    const bool useHp = hpCut > 25.0f;

    for (auto& v : voices_) {
        if (!v.active) continue;
        if (!v.oneShot) {
            v.env.setParams(sampleRate_, params_[kAttack], params_[kDecay], params_[kSustain], params_[kRelease]);
        }

        for (int32_t i = 0; i < numFrames; ++i) {
            if (v.position < trimStart || v.position >= trimEnd - 1.0 || v.position >= static_cast<double>(total - 1)) {
                v.active = false;
                break;
            }

            const float envGain = v.oneShot ? 1.0f : v.env.next();
            if (!v.oneShot && !v.env.isActive()) {
                v.active = false;
                break;
            }

            const size_t idx0 = static_cast<size_t>(v.position);
            const size_t idx1 = std::min(idx0 + 1, total - 1);
            const float frac = static_cast<float>(v.position - static_cast<double>(idx0));

            float sL = sample_.left[idx0] + (sample_.left[idx1] - sample_.left[idx0]) * frac;
            float sR = sample_.right[idx0] + (sample_.right[idx1] - sample_.right[idx0]) * frac;

            if (useLp) {
                sL = v.lpL.processLowpass(sL, lpCut, 0.1f, sampleRate_);
                sR = v.lpR.processLowpass(sR, lpCut, 0.1f, sampleRate_);
            }
            if (useHp) {
                sL = v.hpL.processHighpass(sL, hpCut, 0.1f, sampleRate_);
                sR = v.hpR.processHighpass(sR, hpCut, 0.1f, sampleRate_);
            }

            const float g = v.velocity * envGain * 0.85f;
            outL[i] += sL * g;
            outR[i] += sR * g;

            v.position += v.reverse ? -v.rate : v.rate;
        }
    }
}

} // namespace pocketfl
