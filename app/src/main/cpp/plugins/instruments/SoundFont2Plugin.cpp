#include "plugins/instruments/SoundFont2Plugin.h"
#include <algorithm>
#include <cmath>

namespace pocketfl {

namespace {
constexpr PluginParamSpec kSf2Specs[] = {
    {SoundFont2Plugin::kFilterCutoff, "LP Cutoff",    "Hz", 100.0f, 20000.0f, 16000.0f, false},
    {SoundFont2Plugin::kFilterRes,    "LP Resonance", "%",  0.0f, 0.85f, 0.08f, false},
    {SoundFont2Plugin::kAttackScale,  "Attack Scale", "x",  0.1f, 4.0f, 1.0f, false},
    {SoundFont2Plugin::kReleaseScale, "Release Scale","x",  0.1f, 4.0f, 1.0f, false},
    {SoundFont2Plugin::kTranspose,    "Transpose",    "st",-24.0f, 24.0f, 0.0f, true},
    {SoundFont2Plugin::kGain,         "Output Gain",  "",   0.0f, 1.5f, 0.90f, false},
};
} // namespace

SoundFont2Plugin::SoundFont2Plugin() {
    for (const auto& s : kSf2Specs) params_[s.id] = s.defaultVal;
    buildFallbackElectricPianoBank();
}

void SoundFont2Plugin::buildFallbackElectricPianoBank() {
    // Built-in warm Rhodes/EP single-cycle looped wavetable bank until user imports a .sf2 file
    bank_ = Sf2Bank{};
    bank_.bankName = "Built-in Starter Bank";
    const uint32_t sr = 44100;
    const double baseFreq = 261.625565; // Middle C4 (MIDI 60)
    const uint32_t period = static_cast<uint32_t>(std::lround(sr / baseFreq));
    const uint32_t totalLen = period * 120;
    bank_.samplePool.resize(totalLen);

    for (uint32_t i = 0; i < totalLen; ++i) {
        const double t = static_cast<double>(i) / sr;
        const double ph = kTwoPi * baseFreq * t;
        const double tine = std::sin(ph * 7.0) * std::exp(-t * 14.0) * 0.22;
        const double body = std::sin(ph) * 0.72 + std::sin(ph * 2.0) * 0.20 + std::sin(ph * 3.0) * 0.08;
        bank_.samplePool[i] = static_cast<float>((body + tine) * 0.75);
    }

    Sf2SampleZone z;
    z.sampleStart = 0;
    z.sampleEnd = totalLen;
    z.loopStart = period * 60;
    z.loopEnd = period * 100;
    z.sampleRate = sr;
    z.rootKey = 60;
    z.keyLow = 0;
    z.keyHigh = 127;
    z.velLow = 0;
    z.velHigh = 127;
    z.sampleMode = 1;
    z.attackSec = 0.004f;
    z.decaySec = 1.4f;
    z.sustainLevel = 0.25f;
    z.releaseSec = 0.35f;
    z.filterCutoffHz = 9500.0f;

    Sf2Preset ep;
    ep.name = "000:000 Built-in E-Piano (Import .sf2)";
    ep.zones.push_back(z);
    bank_.presets.push_back(std::move(ep));
    selectedPreset_ = 0;
}

void SoundFont2Plugin::prepare(double sampleRate, int32_t /*maxBlockSize*/) {
    sampleRate_ = std::max(8000.0, sampleRate);
    allNotesOff();
}

std::span<const PluginParamSpec> SoundFont2Plugin::getParamSpecs() const {
    return kSf2Specs;
}

void SoundFont2Plugin::setParam(int32_t paramId, float value) {
    if (paramId < 0 || paramId >= kParamCount) return;
    const auto& s = kSf2Specs[paramId];
    params_[paramId] = dsp::clampf(value, s.minVal, s.maxVal);
}

float SoundFont2Plugin::getParam(int32_t paramId) const {
    if (paramId < 0 || paramId >= kParamCount) return 0.0f;
    return params_[paramId];
}

bool SoundFont2Plugin::loadSf2FromMemory(const uint8_t* sf2Bytes, size_t sizeBytes) {
    Sf2Bank parsed;
    if (!Sf2Parser::parseFromMemory(sf2Bytes, sizeBytes, parsed)) {
        return false;
    }
    allNotesOff();
    bank_ = std::move(parsed);
    selectedPreset_ = 0;
    return true;
}

void SoundFont2Plugin::selectPreset(int32_t presetIndex) {
    if (bank_.presets.empty()) return;
    allNotesOff();
    selectedPreset_ = std::clamp<int32_t>(presetIndex, 0, static_cast<int32_t>(bank_.presets.size()) - 1);
}

std::vector<std::string> SoundFont2Plugin::getPresetNames() const {
    std::vector<std::string> names;
    names.reserve(bank_.presets.size());
    for (const auto& p : bank_.presets) {
        names.push_back(p.name);
    }
    return names;
}

void SoundFont2Plugin::noteOn(int32_t midiNote, float velocity) {
    if (!bank_.isValid()) return;
    const auto& preset = bank_.presets[static_cast<size_t>(
        std::clamp<int32_t>(selectedPreset_, 0, static_cast<int32_t>(bank_.presets.size()) - 1)
    )];

    const int32_t transposedNote = std::clamp<int32_t>(midiNote + static_cast<int32_t>(std::lround(params_[kTranspose])), 0, 127);
    const int32_t midiVel = std::clamp<int32_t>(static_cast<int32_t>(std::lround(velocity * 127.0f)), 1, 127);

    int spawned = 0;
    for (const auto& zone : preset.zones) {
        if (transposedNote < zone.keyLow || transposedNote > zone.keyHigh) continue;
        if (midiVel < zone.velLow || midiVel > zone.velHigh) continue;

        Voice* chosen = nullptr;
        uint64_t oldest = UINT64_MAX;
        for (auto& v : voices_) {
            if (!v.active) { chosen = &v; break; }
            if (v.age < oldest) { oldest = v.age; chosen = &v; }
        }
        if (!chosen) break;

        const double semitoneDiff = static_cast<double>(transposedNote - zone.rootKey) +
                                    static_cast<double>(zone.pitchCorrectionCents) * 0.01;
        const double pitchRatio = std::pow(2.0, semitoneDiff / 12.0);

        chosen->active = true;
        chosen->midiNote = midiNote;
        chosen->velocity = dsp::clampf(velocity, 0.05f, 1.0f);
        chosen->age = ++voiceCounter_;
        chosen->zone = zone;
        chosen->position = static_cast<double>(zone.sampleStart);
        chosen->rate = (static_cast<double>(zone.sampleRate) / sampleRate_) * pitchRatio;
        chosen->releasing = false;
        chosen->filter.reset();
        chosen->env.setParams(
            sampleRate_,
            std::max(0.002f, zone.attackSec * params_[kAttackScale]),
            zone.decaySec,
            zone.sustainLevel,
            std::max(0.015f, zone.releaseSec * params_[kReleaseScale])
        );
        chosen->env.noteOn();

        if (++spawned >= 2) break; // Allow stereo layer pairs without flooding voices
    }
}

void SoundFont2Plugin::noteOff(int32_t midiNote) {
    for (auto& v : voices_) {
        if (v.active && v.midiNote == midiNote) {
            v.releasing = true;
            v.env.noteOff();
        }
    }
}

void SoundFont2Plugin::allNotesOff() {
    for (auto& v : voices_) {
        v.active = false;
        v.env.reset();
        v.filter.reset();
    }
}

void SoundFont2Plugin::process(float* outL, float* outR, int32_t numFrames) {
    if (bank_.samplePool.empty()) return;

    const float globalCut = params_[kFilterCutoff];
    const float globalRes = params_[kFilterRes];
    const float outGain = params_[kGain] * 0.65f;
    const size_t poolSize = bank_.samplePool.size();

    for (auto& v : voices_) {
        if (!v.active) continue;

        const auto& z = v.zone;
        const bool loopActive = (z.sampleMode == 1 || (z.sampleMode == 3 && !v.releasing)) &&
                                (z.loopEnd > z.loopStart + 2);
        const double loopLen = static_cast<double>(z.loopEnd - z.loopStart);
        const float effCut = std::min(globalCut, z.filterCutoffHz);
        const float panAngle = (dsp::clampf(z.pan, -1.0f, 1.0f) + 1.0f) * 0.25f * static_cast<float>(kPi);
        const float panL = std::cos(panAngle) * 1.41421356f;
        const float panR = std::sin(panAngle) * 1.41421356f;

        for (int32_t i = 0; i < numFrames; ++i) {
            const float env = v.env.next();
            if (!v.env.isActive()) {
                v.active = false;
                break;
            }

            if (loopActive && v.position >= static_cast<double>(z.loopEnd)) {
                v.position = static_cast<double>(z.loopStart) + std::fmod(v.position - static_cast<double>(z.loopStart), loopLen);
            }
            if (v.position >= static_cast<double>(z.sampleEnd - 1) || v.position >= static_cast<double>(poolSize - 1)) {
                v.active = false;
                break;
            }

            const size_t idx0 = static_cast<size_t>(v.position);
            const size_t idx1 = std::min(idx0 + 1, poolSize - 1);
            const float frac = static_cast<float>(v.position - static_cast<double>(idx0));
            float s = bank_.samplePool[idx0] + (bank_.samplePool[idx1] - bank_.samplePool[idx0]) * frac;

            if (effCut < 18500.0f) {
                s = v.filter.processLowpass(s, effCut, globalRes, sampleRate_);
            }

            const float g = s * env * v.velocity * z.attenuationGain * outGain;
            outL[i] += g * panL;
            outR[i] += g * panR;

            v.position += v.rate;
        }
    }
}

} // namespace pocketfl
