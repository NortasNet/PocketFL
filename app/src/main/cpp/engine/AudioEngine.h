#pragma once

#include "engine/LockFreeQueue.h"
#include "engine/MixerEngine.h"
#include "engine/SequencerEngine.h"
#include "plugins/IAudioPlugin.h"

#ifndef POCKETFL_HOST_BUILD
#include "engine/AAudioEngine.h"
#endif

#include <array>
#include <atomic>
#include <cstdint>
#include <functional>
#include <memory>
#include <mutex>
#include <string>
#include <vector>

namespace pocketfl {

constexpr int32_t kMaxChannels = 32;

struct ChannelSlot {
    bool active = false;
    int32_t channelId = -1;
    std::string pluginId;
    std::unique_ptr<IInstrumentPlugin> plugin;
    float volume = 0.85f;
    float pan = 0.0f;
    bool muted = false;
    bool solo = false;
    int32_t mixerTrack = 1; // 0 = Master, 1..16 = Insert
};

enum class AudioCmdType : uint8_t {
    PreviewNoteOn,
    PreviewNoteOff,
    AllNotesOff,
    SetChannelParam,
    SetChannelMix,
    SetMixerTrackParam,
    SetMixerFxParam,
    SetMixerFxBypass,
    SetTransport
};

struct AudioCommand {
    AudioCmdType type = AudioCmdType::AllNotesOff;
    int32_t a = 0;
    int32_t b = 0;
    int32_t c = 0;
    float f1 = 0.0f;
    float f2 = 0.0f;
};

struct TelemetrySnapshot {
    double playheadTick = 0.0;
    float cpuLoadPercent = 0.0f;
    std::array<float, kNumMixerTracks> peakL{};
    std::array<float, kNumMixerTracks> peakR{};
};

class AudioEngine {
public:
    AudioEngine();
    ~AudioEngine();

    bool start();
    void stop();
    void prepare(double sampleRate, int32_t maxBlockSize);

    // Real-time and offline shared render function
    void renderBlock(float* outInterleaved, int32_t numFrames);

    // Transport (lock-free)
    void setPlaying(bool playing);
    void setSongMode(bool songMode);
    void setBpm(float bpm);
    void setSwing(float swing01);
    void setMetronome(bool enabled);
    void seekTick(double tick);

    // Live keyboard/pad preview (lock-free)
    void previewNoteOn(int32_t channelIndex, int32_t midiNote, float velocity);
    void previewNoteOff(int32_t channelIndex, int32_t midiNote);
    void allNotesOff();

    // Channel structural management (UI thread, takes graphMutex_)
    void clearChannels();
    bool setChannelInstrument(int32_t channelIndex, int32_t channelId, const std::string& pluginId, int32_t mixerTrack);
    void removeChannel(int32_t channelIndex);
    void setChannelMixerTrack(int32_t channelIndex, int32_t mixerTrack);
    void setChannelMix(int32_t channelIndex, float volume, float pan, bool muted, bool solo);
    void setChannelPluginParam(int32_t channelIndex, int32_t paramId, float value);
    bool loadWavIntoChannel(int32_t channelIndex, const uint8_t* wavBytes, size_t sizeBytes);
    bool loadBuiltInDrumIntoChannel(int32_t channelIndex, int32_t drumPresetIndex);
    bool loadSf2IntoChannel(int32_t channelIndex, const uint8_t* sf2Bytes, size_t sizeBytes, std::vector<std::string>& outPresetNames);
    void setChannelSf2Preset(int32_t channelIndex, int32_t presetIndex);
    std::vector<float> getChannelWaveformPreview(int32_t channelIndex, int32_t numPoints);

    // Mixer management
    void setMixerTrackMix(int32_t trackIndex, float volume, float pan, float stereoWidth, bool muted, bool solo);
    bool addMixerFx(int32_t trackIndex, int32_t slotIndex, const std::string& pluginId);
    void removeMixerFx(int32_t trackIndex, int32_t slotIndex);
    void moveMixerFx(int32_t trackIndex, int32_t fromSlot, int32_t toSlot);
    void setMixerFxBypass(int32_t trackIndex, int32_t slotIndex, bool bypassed);
    void setMixerFxParam(int32_t trackIndex, int32_t slotIndex, int32_t paramId, float value);
    std::vector<float> getEqCurve(int32_t trackIndex, int32_t slotIndex, int32_t numPoints);

    // Sequencer pattern & playlist update (atomic lock-free publish)
    void updateSequencerSnapshot(SequencerSnapshot* snapshot);

    // Offline WAV export (16-bit PCM Stereo)
    bool exportToWav(
        const std::string& outputFilePath,
        int32_t numBars,
        bool songMode,
        const std::function<void(float)>& progressCb = nullptr
    );

    TelemetrySnapshot getTelemetry() const;
    void getScopeAndSpectrum(float* outScope64, float* outSpectrum32) const;
    double getSampleRate() const { return sampleRate_; }

private:
    void drainCommands();
    void renderChannelsAndMix(float* outInterleaved, int32_t numFrames);

    double sampleRate_ = 48000.0;
    int32_t maxBlockSize_ = 512;

    std::mutex graphMutex_;
    SpscRingBuffer<AudioCommand, 1024> cmdQueue_;

    SequencerEngine sequencer_;
    MixerEngine mixer_;
    std::array<ChannelSlot, kMaxChannels> channels_{};

    // Scratch buffers (pre-allocated)
    std::array<float, kMaxAudioBlockSize> chBufL_{};
    std::array<float, kMaxAudioBlockSize> chBufR_{};
    std::array<float, kMaxAudioBlockSize> metroL_{};
    std::array<float, kMaxAudioBlockSize> metroR_{};

    std::atomic<float> cpuLoadPercent_{0.0f};

    // Lock-free Master output scope ring buffer for live oscilloscope + FFT spectrum
    static constexpr size_t kScopeRingSize = 512;
    std::array<float, kScopeRingSize> scopeRing_{};
    std::atomic<uint32_t> scopeWriteIdx_{0};

#ifndef POCKETFL_HOST_BUILD
    AAudioEngine aaudio_;
#endif
};

} // namespace pocketfl
