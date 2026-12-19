#pragma once

#include "plugins/IAudioPlugin.h"
#include <array>

namespace pocketfl {

class ParametricEqPlugin final : public IEffectPlugin {
public:
    // 5 bands x 3 params (Freq, Gain dB, Q) = 15 params
    static constexpr int32_t kNumBands = 5;
    static constexpr int32_t kParamCount = kNumBands * 3;

    ParametricEqPlugin();

    const char* getId() const override { return "fx.eq5"; }
    const char* getName() const override { return "Parametric EQ 2"; }
    void prepare(double sampleRate, int32_t maxBlockSize) override;
    void setParam(int32_t paramId, float value) override;
    float getParam(int32_t paramId) const override;
    std::span<const PluginParamSpec> getParamSpecs() const override;
    void reset() override;
    void process(float* inOutL, float* inOutR, int32_t numFrames) override;

    float getMagnitudeDbAt(double freqHz) const;

private:
    struct Biquad {
        double b0 = 1.0, b1 = 0.0, b2 = 0.0;
        double a1 = 0.0, a2 = 0.0;
        double z1L = 0.0, z2L = 0.0;
        double z1R = 0.0, z2R = 0.0;

        void reset() { z1L = z2L = z1R = z2R = 0.0; }
        float processL(float x) {
            const double y = b0 * x + z1L;
            z1L = b1 * x - a1 * y + z2L;
            z2L = b2 * x - a2 * y;
            if (std::fabs(z1L) < 1e-24) z1L = 0.0;
            if (std::fabs(z2L) < 1e-24) z2L = 0.0;
            return static_cast<float>(y);
        }
        float processR(float x) {
            const double y = b0 * x + z1R;
            z1R = b1 * x - a1 * y + z2R;
            z2R = b2 * x - a2 * y;
            if (std::fabs(z1R) < 1e-24) z1R = 0.0;
            if (std::fabs(z2R) < 1e-24) z2R = 0.0;
            return static_cast<float>(y);
        }
    };

    void updateBandCoeffs(int32_t band);

    double sampleRate_ = 48000.0;
    std::array<float, kParamCount> params_{};
    std::array<Biquad, kNumBands> bands_{};
};

} // namespace pocketfl
