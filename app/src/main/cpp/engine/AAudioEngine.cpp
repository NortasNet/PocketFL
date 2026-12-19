#include "engine/AAudioEngine.h"

#include <android/log.h>
#include <cstring>
#include <thread>

#define LOG_TAG "PocketFL_AAudio"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)

namespace pocketfl {

AAudioEngine::AAudioEngine() = default;

AAudioEngine::~AAudioEngine() {
    stop();
}

aaudio_data_callback_result_t AAudioEngine::onDataCallback(
    AAudioStream* /*stream*/,
    void* userData,
    void* audioData,
    int32_t numFrames
) {
    auto* self = static_cast<AAudioEngine*>(userData);
    auto* out = static_cast<float*>(audioData);
    if (!self || !self->renderCallback_) {
        std::memset(out, 0, sizeof(float) * static_cast<size_t>(numFrames) * 2);
        return AAUDIO_CALLBACK_RESULT_CONTINUE;
    }
    self->renderCallback_(out, numFrames);
    return AAUDIO_CALLBACK_RESULT_CONTINUE;
}

void AAudioEngine::onErrorCallback(
    AAudioStream* /*stream*/,
    void* userData,
    aaudio_result_t error
) {
    auto* self = static_cast<AAudioEngine*>(userData);
    LOGE("AAudio error callback: %s (%d)", AAudio_convertResultToText(error), error);
    if (error == AAUDIO_ERROR_DISCONNECTED && self && self->running_.load()) {
        // Restart cleanly on a detached helper thread (cannot close stream inside callback)
        std::thread([self]() {
            auto cb = self->renderCallback_;
            self->stop();
            if (cb) {
                self->start(std::move(cb));
            }
        }).detach();
    }
}

bool AAudioEngine::openAndStartStream(aaudio_sharing_mode_t sharingMode) {
    AAudioStreamBuilder* builder = nullptr;
    aaudio_result_t res = AAudio_createStreamBuilder(&builder);
    if (res != AAUDIO_OK || !builder) {
        LOGE("AAudio_createStreamBuilder failed: %d", res);
        return false;
    }

    AAudioStreamBuilder_setDirection(builder, AAUDIO_DIRECTION_OUTPUT);
    AAudioStreamBuilder_setFormat(builder, AAUDIO_FORMAT_PCM_FLOAT);
    AAudioStreamBuilder_setChannelCount(builder, 2);
    AAudioStreamBuilder_setPerformanceMode(builder, AAUDIO_PERFORMANCE_MODE_LOW_LATENCY);
    AAudioStreamBuilder_setSharingMode(builder, sharingMode);
    AAudioStreamBuilder_setDataCallback(builder, &AAudioEngine::onDataCallback, this);
    AAudioStreamBuilder_setErrorCallback(builder, &AAudioEngine::onErrorCallback, this);

    res = AAudioStreamBuilder_openStream(builder, &stream_);
    AAudioStreamBuilder_delete(builder);

    if (res != AAUDIO_OK || !stream_) {
        LOGE("AAudioStreamBuilder_openStream (mode=%d) failed: %s", sharingMode, AAudio_convertResultToText(res));
        stream_ = nullptr;
        return false;
    }

    sampleRate_ = static_cast<double>(AAudioStream_getSampleRate(stream_));
    framesPerBurst_ = AAudioStream_getFramesPerBurst(stream_);
    if (framesPerBurst_ > 0) {
        AAudioStream_setBufferSizeInFrames(stream_, framesPerBurst_ * 2);
    }

    res = AAudioStream_requestStart(stream_);
    if (res != AAUDIO_OK) {
        LOGE("AAudioStream_requestStart failed: %s", AAudio_convertResultToText(res));
        AAudioStream_close(stream_);
        stream_ = nullptr;
        return false;
    }

    LOGI("AAudio started: sr=%.0f Hz, burst=%d, mode=%d", sampleRate_, framesPerBurst_, sharingMode);
    return true;
}

bool AAudioEngine::start(RenderCallback callback) {
    if (running_.load()) return true;
    renderCallback_ = std::move(callback);

    if (!openAndStartStream(AAUDIO_SHARING_MODE_EXCLUSIVE)) {
        if (!openAndStartStream(AAUDIO_SHARING_MODE_SHARED)) {
            return false;
        }
    }
    running_.store(true, std::memory_order_release);
    return true;
}

void AAudioEngine::stop() {
    running_.store(false, std::memory_order_release);
    if (stream_) {
        AAudioStream_requestStop(stream_);
        AAudioStream_close(stream_);
        stream_ = nullptr;
    }
}

} // namespace pocketfl
