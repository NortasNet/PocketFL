#include "plugins/fx/ParametricEqPlugin.h"
#include <cmath>
#include <complex>

namespace pocketfl {

namespace {
constexpr PluginParamSpec kEqSpecs[ParametricEqPlugin::kParamCount] = {
    {0,  "B1 Low Freq",  "Hz", 30.0f,   500.0f,   85.0f,   false},
    {1,  "B1 Low Gain",  "dB", -18.0f,  18.0f,    0.0f,    false},
    {2,  "B1 Low Q",     "Q",  0.4f,    4.0f,     0.75f,   false},
    {3,  "B2 LMid Freq", "Hz", 100.0f,  1600.0f,  320.0f,  false},
    {4,  "B2 LMid Gain", "dB", -18.0f,  18.0f,    0.0f,    false},
    {5,  "B2 LMid Q",    "Q",  0.4f,    6.0f,     1.1f,    false},
    {6,  "B3 Mid Freq",  "Hz", 300.0f,  4500.0f,  1200.0f, false},
    {7,  "B3 Mid Gain",  "dB", -18.0f,  18.0f,    0.0f,    false},
    {8,  "B3 Mid Q",     "Q",  0.4f,    6.0f,     1.2f,    false},
    {9,  "B4 HMid Freq", "Hz", 1000.0f, 10000.0f, 3800.0f, false},
    {10, "B4 HMid Gain", "dB", -18.0f,  18.0f,    0.0f,    false},
    {11, "B4 HMid Q",    "Q",  0.4f,    6.0f,     1.2f,    false},
    {12, "B5 High Freq", "Hz", 2500.0f, 16000.0f, 9500.0f, false},
    {13, "B5 High Gain", "dB", -18.0f,  18.0f,    0.0f,    false},
    {14, "B5 High Q",    "Q",  0.4f,    4.0f,     0.75f,   false},
};
} // namespace

ParametricEqPlugin::ParametricEqPlugin() {
    for (const auto& s : kEqSpecs) params_[s.id] = s.defaultVal;
    for (int32_t b = 0; b < kNumBands; ++b) updateBandCoeffs(b);
}

void ParametricEqPlugin::prepare(double sampleRate, int32_t /*maxBlockSize*/) {
    sampleRate_ = std::max(8000.0, sampleRate);
    reset();
    for (int32_t b = 0; b < kNumBands; ++b) updateBandCoeffs(b);
}

void ParametricEqPlugin::reset() {
    for (auto& b : bands_) b.reset();
}

std::span<const PluginParamSpec> ParametricEqPlugin::getParamSpecs() const {
    return kEqSpecs;
}

void ParametricEqPlugin::setParam(int32_t paramId, float value) {
    if (paramId < 0 || paramId >= kParamCount) return;
    const auto& s = kEqSpecs[paramId];
    params_[paramId] = dsp::clampf(value, s.minVal, s.maxVal);
    updateBandCoeffs(paramId / 3);
}

float ParametricEqPlugin::getParam(int32_t paramId) const {
    if (paramId < 0 || paramId >= kParamCount) return 0.0f;
    return params_[paramId];
}

void ParametricEqPlugin::updateBandCoeffs(int32_t band) {
    if (band < 0 || band >= kNumBands) return;
    const double freq = std::clamp(static_cast<double>(params_[band * 3]), 20.0, sampleRate_ * 0.45);
    const double gainDb = static_cast<double>(params_[band * 3 + 1]);
    const double Q = std::max(0.3, static_cast<double>(params_[band * 3 + 2]));

    const double A = std::pow(10.0, gainDb / 40.0);
    const double w0 = kTwoPi * freq / sampleRate_;
    const double cosW = std::cos(w0);
    const double sinW = std::sin(w0);
    const double alpha = sinW / (2.0 * Q);

    double b0 = 1.0, b1 = 0.0, b2 = 0.0, a0 = 1.0, a1 = 0.0, a2 = 0.0;

    if (band == 0) {
        // Low Shelf
        const double twoSqrtAAlpha = 2.0 * std::sqrt(A) * alpha;
        b0 = A * ((A + 1.0) - (A - 1.0) * cosW + twoSqrtAAlpha);
        b1 = 2.0 * A * ((A - 1.0) - (A + 1.0) * cosW);
        b2 = A * ((A + 1.0) - (A - 1.0) * cosW - twoSqrtAAlpha);
        a0 = (A + 1.0) + (A - 1.0) * cosW + twoSqrtAAlpha;
        a1 = -2.0 * ((A - 1.0) + (A + 1.0) * cosW);
        a2 = (A + 1.0) + (A - 1.0) * cosW - twoSqrtAAlpha;
    } else if (band == kNumBands - 1) {
        // High Shelf
        const double twoSqrtAAlpha = 2.0 * std::sqrt(A) * alpha;
        b0 = A * ((A + 1.0) + (A - 1.0) * cosW + twoSqrtAAlpha);
        b1 = -2.0 * A * ((A - 1.0) + (A + 1.0) * cosW);
        b2 = A * ((A + 1.0) + (A - 1.0) * cosW - twoSqrtAAlpha);
        a0 = (A + 1.0) - (A - 1.0) * cosW + twoSqrtAAlpha;
        a1 = 2.0 * ((A - 1.0) - (A + 1.0) * cosW);
        a2 = (A + 1.0) - (A - 1.0) * cosW - twoSqrtAAlpha;
    } else {
        // Peaking Bell
        b0 = 1.0 + alpha * A;
        b1 = -2.0 * cosW;
        b2 = 1.0 - alpha * A;
        a0 = 1.0 + alpha / A;
        a1 = -2.0 * cosW;
        a2 = 1.0 - alpha / A;
    }

    auto& bq = bands_[band];
    const double invA0 = 1.0 / std::max(1e-12, a0);
    bq.b0 = b0 * invA0;
    bq.b1 = b1 * invA0;
    bq.b2 = b2 * invA0;
    bq.a1 = a1 * invA0;
    bq.a2 = a2 * invA0;
}

float ParametricEqPlugin::getMagnitudeDbAt(double freqHz) const {
    const double w = kTwoPi * std::clamp(freqHz, 15.0, sampleRate_ * 0.49) / sampleRate_;
    const std::complex<double> z1(std::cos(-w), std::sin(-w));
    const std::complex<double> z2 = z1 * z1;

    double totalMag = 1.0;
    for (const auto& b : bands_) {
        const auto num = b.b0 + b.b1 * z1 + b.b2 * z2;
        const auto den = 1.0 + b.a1 * z1 + b.a2 * z2;
        const double mag = std::abs(num) / std::max(1e-12, std::abs(den));
        totalMag *= mag;
    }
    return static_cast<float>(20.0 * std::log10(std::max(1e-6, totalMag)));
}

void ParametricEqPlugin::process(float* inOutL, float* inOutR, int32_t numFrames) {
    for (int32_t i = 0; i < numFrames; ++i) {
        float l = inOutL[i];
        float r = inOutR[i];
        for (int32_t b = 0; b < kNumBands; ++b) {
            l = bands_[b].processL(l);
            r = bands_[b].processR(r);
        }
        inOutL[i] = l;
        inOutR[i] = r;
    }
}

} // namespace pocketfl
