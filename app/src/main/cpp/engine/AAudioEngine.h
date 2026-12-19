#pragma once

#include <aaudio/AAudio.h>
#include <atomic>
#include <cstdint>
#include <functional>

namespace pocketfl {

class AAudioEngine {
public:
    using RenderCallback = std::function<void(float* outInterleaved, int32_t numFrames)>;

    AAudioEngine();
    ~AAudioEngine();

    bool start(RenderCallback callback);
    void stop();
    bool isRunning() const { return running_.load(std::memory_order_relaxed); }

    double getSampleRate() const { return sampleRate_; }
    int32_t getFramesPerBurst() const { return framesPerBurst_; }

private:
    static aaudio_data_callback_result_t onDataCallback(
        AAudioStream* stream,
        void* userData,
        void* audioData,
        int32_t numFrames
    );

    static void onErrorCallback(
        AAudioStream* stream,
        void* userData,
        aaudio_result_t error
    );

    bool openAndStartStream(aaudio_sharing_mode_t sharingMode);

    AAudioStream* stream_ = nullptr;
    RenderCallback renderCallback_;
    double sampleRate_ = 48000.0;
    int32_t framesPerBurst_ = 256;
    std::atomic<bool> running_{false};
};

} // namespace pocketfl
