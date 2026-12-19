#pragma once

#include <algorithm>
#include <cmath>
#include <cstdint>
#include <span>
#include <string>
#include <vector>

namespace pocketfl {

constexpr double kPi = 3.14159265358979323846;
constexpr double kTwoPi = 6.28318530717958647692;

struct PluginParamSpec {
    int32_t id;
    const char* name;
    const char* unit;
    float minVal;
    float maxVal;
    float defaultVal;
    bool isStepped = false;
};

class IInstrumentPlugin {
public:
    virtual ~IInstrumentPlugin() = default;
    virtual const char* getId() const = 0;
    virtual const char* getName() const = 0;
    virtual void prepare(double sampleRate, int32_t maxBlockSize) = 0;
    virtual void noteOn(int32_t midiNote, float velocity) = 0;
    virtual void noteOff(int32_t midiNote) = 0;
    virtual void allNotesOff() = 0;
    virtual void setParam(int32_t paramId, float value) = 0;
    virtual float getParam(int32_t paramId) const = 0;
    virtual std::span<const PluginParamSpec> getParamSpecs() const = 0;
    virtual void process(float* outL, float* outR, int32_t numFrames) = 0;
};

class IEffectPlugin {
public:
    virtual ~IEffectPlugin() = default;
    virtual const char* getId() const = 0;
    virtual const char* getName() const = 0;
    virtual void prepare(double sampleRate, int32_t maxBlockSize) = 0;
    virtual void setParam(int32_t paramId, float value) = 0;
    virtual float getParam(int32_t paramId) const = 0;
    virtual std::span<const PluginParamSpec> getParamSpecs() const = 0;
    virtual void setTempoBpm(float /*bpm*/) {}
    virtual void reset() = 0;
    virtual void process(float* inOutL, float* inOutR, int32_t numFrames) = 0;
};

namespace dsp {

inline float clampf(float v, float lo, float hi) {
    return std::max(lo, std::min(hi, v));
}

inline double midiToFreq(double midiNote) {
    return 440.0 * std::pow(2.0, (midiNote - 69.0) / 12.0);
}

inline float dbToGain(float db) {
    return std::pow(10.0f, db * 0.05f);
}

inline float flushDenormal(float x) {
    return (std::fabs(x) < 1e-20f) ? 0.0f : x;
}

inline float sanitizeSample(float x) {
    if (!std::isfinite(x)) return 0.0f;
    return clampf(x, -8.0f, 8.0f);
}

inline float polyBlep(double t, double dt) {
    if (dt <= 0.0) return 0.0f;
    if (t < dt) {
        double x = t / dt;
        return static_cast<float>(x + x - x * x - 1.0);
    }
    if (t > 1.0 - dt) {
        double x = (t - 1.0) / dt;
        return static_cast<float>(x * x + x + x + 1.0);
    }
    return 0.0f;
}

inline float softClip(float x) {
    return std::tanh(x);
}

// Fast linear ADSR envelope (per-voice)
struct AdsrEnvelope {
    enum class Stage { Idle, Attack, Decay, Sustain, Release };

    Stage stage = Stage::Idle;
    float level = 0.0f;
    float attackRate = 0.005f;
    float decayRate = 0.001f;
    float sustainLevel = 0.7f;
    float releaseRate = 0.002f;

    void setParams(double sampleRate, float attackSec, float decaySec, float sustain, float releaseSec) {
        const float sr = static_cast<float>(std::max(8000.0, sampleRate));
        attackRate = 1.0f / std::max(1.0f, attackSec * sr);
        decayRate = 1.0f / std::max(1.0f, decaySec * sr);
        sustainLevel = clampf(sustain, 0.0f, 1.0f);
        releaseRate = 1.0f / std::max(1.0f, releaseSec * sr);
    }

    void noteOn() {
        stage = Stage::Attack;
    }

    void noteOff() {
        if (stage != Stage::Idle) {
            stage = Stage::Release;
        }
    }

    void reset() {
        stage = Stage::Idle;
        level = 0.0f;
    }

    bool isActive() const {
        return stage != Stage::Idle;
    }

    float next() {
        switch (stage) {
            case Stage::Idle:
                return 0.0f;
            case Stage::Attack:
                level += attackRate;
                if (level >= 1.0f) {
                    level = 1.0f;
                    stage = Stage::Decay;
                }
                return level;
            case Stage::Decay:
                level -= decayRate * (1.0f - sustainLevel + 0.0001f);
                if (level <= sustainLevel) {
                    level = sustainLevel;
                    stage = Stage::Sustain;
                }
                return level;
            case Stage::Sustain:
                level = sustainLevel;
                return level;
            case Stage::Release:
                level -= releaseRate * std::max(0.15f, level);
                if (level <= 0.0005f) {
                    level = 0.0f;
                    stage = Stage::Idle;
                }
                return level;
        }
        return 0.0f;
    }
};

// Cytomic / Chamberlin TPT State Variable Filter (stable across audio range)
struct SvfFilter {
    float ic1eq = 0.0f;
    float ic2eq = 0.0f;

    void reset() {
        ic1eq = 0.0f;
        ic2eq = 0.0f;
    }

    float processLowpass(float input, float cutoffHz, float resonance, double sampleRate) {
        const float fc = clampf(cutoffHz, 25.0f, static_cast<float>(sampleRate * 0.44));
        const float g = std::tan(static_cast<float>(kPi) * fc / static_cast<float>(sampleRate));
        const float k = 2.0f - 1.92f * clampf(resonance, 0.0f, 0.98f);
        const float a1 = 1.0f / (1.0f + g * (g + k));
        const float a2 = g * a1;
        const float a3 = g * a2;

        const float v3 = input - ic2eq;
        const float v1 = a1 * ic1eq + a2 * v3;
        const float v2 = ic2eq + a2 * ic1eq + a3 * v3;
        ic1eq = flushDenormal(2.0f * v1 - ic1eq);
        ic2eq = flushDenormal(2.0f * v2 - ic2eq);
        return v2;
    }

    float processHighpass(float input, float cutoffHz, float resonance, double sampleRate) {
        const float fc = clampf(cutoffHz, 20.0f, static_cast<float>(sampleRate * 0.44));
        const float g = std::tan(static_cast<float>(kPi) * fc / static_cast<float>(sampleRate));
        const float k = 2.0f - 1.90f * clampf(resonance, 0.0f, 0.95f);
        const float a1 = 1.0f / (1.0f + g * (g + k));
        const float a2 = g * a1;
        const float a3 = g * a2;

        const float v3 = input - ic2eq;
        const float v1 = a1 * ic1eq + a2 * v3;
        const float v2 = ic2eq + a2 * ic1eq + a3 * v3;
        ic1eq = flushDenormal(2.0f * v1 - ic1eq);
        ic2eq = flushDenormal(2.0f * v2 - ic2eq);
        return input - k * v1 - v2;
    }
};

// Simple xorshift PRNG for noise oscillator / drum synthesis
struct FastNoise {
    uint32_t state = 0x12345678u;

    float next() {
        uint32_t x = state;
        x ^= x << 13;
        x ^= x >> 17;
        x ^= x << 5;
        state = x;
        return static_cast<float>(static_cast<int32_t>(x)) * (1.0f / 2147483648.0f);
    }
};

} // namespace dsp
} // namespace pocketfl
