#pragma once

#include "plugins/IAudioPlugin.h"
#include <array>
#include <vector>

namespace pocketfl {

class ReverbPlugin final : public IEffectPlugin {
public:
    enum ParamId : int32_t {
        kRoomSize = 0, // 0.1..0.98
        kDamping = 1,  // 0..1
        kPreDelay = 2, // 0..100 ms
        kWidth = 3,    // 0..1
        kMix = 4,      // 0..1
        kParamCount = 5
    };

    ReverbPlugin();

    const char* getId() const override { return "fx.reverb"; }
    const char* getName() const override { return "Fruity Reverb"; }
    void prepare(double sampleRate, int32_t maxBlockSize) override;
    void setParam(int32_t paramId, float value) override;
    float getParam(int32_t paramId) const override;
    std::span<const PluginParamSpec> getParamSpecs() const override;
    void reset() override;
    void process(float* inOutL, float* inOutR, int32_t numFrames) override;

private:
    struct Comb {
        std::vector<float> buf;
        size_t idx = 0;
        float filterStore = 0.0f;

        void init(size_t len) {
            buf.assign(std::max<size_t>(16, len), 0.0f);
            idx = 0;
            filterStore = 0.0f;
        }
        void clear() {
            std::fill(buf.begin(), buf.end(), 0.0f);
            filterStore = 0.0f;
        }
        float process(float in, float fb, float damp) {
            const float out = buf[idx];
            filterStore = dsp::flushDenormal(out * (1.0f - damp) + filterStore * damp);
            buf[idx] = dsp::flushDenormal(in + filterStore * fb);
            if (++idx >= buf.size()) idx = 0;
            return out;
        }
    };

    struct Allpass {
        std::vector<float> buf;
        size_t idx = 0;

        void init(size_t len) {
            buf.assign(std::max<size_t>(8, len), 0.0f);
            idx = 0;
        }
        void clear() { std::fill(buf.begin(), buf.end(), 0.0f); }
        float process(float in) {
            const float bufOut = buf[idx];
            const float out = -in + bufOut;
            buf[idx] = dsp::flushDenormal(in + bufOut * 0.5f);
            if (++idx >= buf.size()) idx = 0;
            return out;
        }
    };

    double sampleRate_ = 48000.0;
    std::array<float, kParamCount> params_{};
    std::array<Comb, 8> combL_{};
    std::array<Comb, 8> combR_{};
    std::array<Allpass, 4> apL_{};
    std::array<Allpass, 4> apR_{};
    std::vector<float> preDelayBuf_;
    size_t preDelayIdx_ = 0;
};

} // namespace pocketfl
