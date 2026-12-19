#pragma once

#include "plugins/IAudioPlugin.h"

#include <array>
#include <atomic>
#include <cstdint>
#include <memory>
#include <string>
#include <vector>

namespace pocketfl {

constexpr int32_t kNumMixerTracks = 17; // 0 = Master, 1..16 = Inserts
constexpr int32_t kMaxFxSlots = 8;
constexpr int32_t kMaxAudioBlockSize = 2048;

struct FxSlot {
    std::unique_ptr<IEffectPlugin> plugin;
    std::string pluginId;
    bool bypassed = false;
};

struct MixerTrack {
    float volume = 0.85f;
    float pan = 0.0f;
    float stereoWidth = 1.0f;
    bool muted = false;
    bool solo = false;
    std::array<FxSlot, kMaxFxSlots> fxSlots{};

    // Pre-allocated scratch buffers (never allocate on audio thread)
    std::array<float, kMaxAudioBlockSize> bufL{};
    std::array<float, kMaxAudioBlockSize> bufR{};
};

class MixerEngine {
public:
    MixerEngine();

    void prepare(double sampleRate, int32_t maxBlockSize);
    void setTempoBpm(float bpm);
    void resetAllFx();

    void clearTrackBuffers(int32_t numFrames);
    void addToTrack(int32_t trackIndex, const float* inL, const float* inR, int32_t numFrames);

    // Processes inserts 1..16 -> sums into Master (0) -> processes Master -> writes interleaved output
    void mixToOutput(float* outInterleaved, int32_t numFrames);

    // Track controls
    void setTrackVolume(int32_t trackIndex, float volume);
    void setTrackPan(int32_t trackIndex, float pan);
    void setTrackStereoWidth(int32_t trackIndex, float width);
    void setTrackMuted(int32_t trackIndex, bool muted);
    void setTrackSolo(int32_t trackIndex, bool solo);

    // FX slot management (called under graphMutex_)
    bool setFxPlugin(int32_t trackIndex, int32_t slotIndex, const std::string& pluginId, std::unique_ptr<IEffectPlugin> plugin);
    void removeFxPlugin(int32_t trackIndex, int32_t slotIndex);
    void moveFxPlugin(int32_t trackIndex, int32_t fromSlot, int32_t toSlot);
    void setFxBypassed(int32_t trackIndex, int32_t slotIndex, bool bypassed);
    void setFxParam(int32_t trackIndex, int32_t slotIndex, int32_t paramId, float value);
    float getFxParam(int32_t trackIndex, int32_t slotIndex, int32_t paramId) const;
    IEffectPlugin* getFxPlugin(int32_t trackIndex, int32_t slotIndex) const;

    // Atomic peak metering (0..1.5 linear)
    float getPeakL(int32_t trackIndex) const;
    float getPeakR(int32_t trackIndex) const;

private:
    void processTrackStrip(int32_t trackIndex, int32_t numFrames, bool applySafetyLimiter);

    double sampleRate_ = 48000.0;
    int32_t maxBlockSize_ = 512;
    float currentBpm_ = 128.0f;

    std::array<MixerTrack, kNumMixerTracks> tracks_{};
    std::array<std::atomic<float>, kNumMixerTracks> peakL_{};
    std::array<std::atomic<float>, kNumMixerTracks> peakR_{};
};

} // namespace pocketfl
