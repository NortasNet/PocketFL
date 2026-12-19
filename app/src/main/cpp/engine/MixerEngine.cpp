#include "engine/MixerEngine.h"

#include <algorithm>
#include <cmath>

namespace pocketfl {

MixerEngine::MixerEngine() {
    for (int i = 0; i < kNumMixerTracks; ++i) {
        tracks_[i].volume = (i == 0) ? 0.90f : 0.85f;
        peakL_[i].store(0.0f, std::memory_order_relaxed);
        peakR_[i].store(0.0f, std::memory_order_relaxed);
    }
}

void MixerEngine::prepare(double sampleRate, int32_t maxBlockSize) {
    sampleRate_ = std::max(8000.0, sampleRate);
    maxBlockSize_ = std::min(maxBlockSize, kMaxAudioBlockSize);
    for (auto& track : tracks_) {
        for (auto& slot : track.fxSlots) {
            if (slot.plugin) {
                slot.plugin->prepare(sampleRate_, maxBlockSize_);
                slot.plugin->setTempoBpm(currentBpm_);
            }
        }
    }
}

void MixerEngine::setTempoBpm(float bpm) {
    currentBpm_ = dsp::clampf(bpm, 40.0f, 240.0f);
    for (auto& track : tracks_) {
        for (auto& slot : track.fxSlots) {
            if (slot.plugin) {
                slot.plugin->setTempoBpm(currentBpm_);
            }
        }
    }
}

void MixerEngine::resetAllFx() {
    for (auto& track : tracks_) {
        for (auto& slot : track.fxSlots) {
            if (slot.plugin) {
                slot.plugin->reset();
            }
        }
    }
}

void MixerEngine::clearTrackBuffers(int32_t numFrames) {
    const int32_t n = std::min(numFrames, kMaxAudioBlockSize);
    for (auto& track : tracks_) {
        std::fill_n(track.bufL.data(), n, 0.0f);
        std::fill_n(track.bufR.data(), n, 0.0f);
    }
}

void MixerEngine::addToTrack(int32_t trackIndex, const float* inL, const float* inR, int32_t numFrames) {
    if (trackIndex < 0 || trackIndex >= kNumMixerTracks) return;
    const int32_t n = std::min(numFrames, kMaxAudioBlockSize);
    auto& t = tracks_[trackIndex];
    for (int32_t i = 0; i < n; ++i) {
        t.bufL[i] += inL[i];
        t.bufR[i] += inR[i];
    }
}

void MixerEngine::processTrackStrip(int32_t trackIndex, int32_t numFrames, bool applySafetyLimiter) {
    auto& t = tracks_[trackIndex];
    const int32_t n = std::min(numFrames, kMaxAudioBlockSize);

    // Run FX chain in slot order
    for (auto& slot : t.fxSlots) {
        if (slot.plugin && !slot.bypassed) {
            slot.plugin->process(t.bufL.data(), t.bufR.data(), n);
        }
    }

    // Constant-power pan + stereo width + volume
    const float panAngle = (dsp::clampf(t.pan, -1.0f, 1.0f) + 1.0f) * 0.25f * static_cast<float>(kPi);
    const float gainL = std::cos(panAngle) * 1.41421356f * t.volume;
    const float gainR = std::sin(panAngle) * 1.41421356f * t.volume;
    const float width = dsp::clampf(t.stereoWidth, 0.0f, 2.0f);

    float maxL = 0.0f;
    float maxR = 0.0f;

    for (int32_t i = 0; i < n; ++i) {
        float l = dsp::sanitizeSample(t.bufL[i]);
        float r = dsp::sanitizeSample(t.bufR[i]);

        if (std::fabs(width - 1.0f) > 0.001f) {
            const float mid = 0.5f * (l + r);
            const float side = 0.5f * (l - r) * width;
            l = mid + side;
            r = mid - side;
        }

        l *= gainL;
        r *= gainR;

        if (applySafetyLimiter) {
            // Transparent headroom up to 0.85, gentle soft-clip above
            if (std::fabs(l) > 0.85f) l = std::tanh(l * 0.92f) * 1.02f;
            if (std::fabs(r) > 0.85f) r = std::tanh(r * 0.92f) * 1.02f;
            l = dsp::clampf(l, -0.995f, 0.995f);
            r = dsp::clampf(r, -0.995f, 0.995f);
        }

        t.bufL[i] = l;
        t.bufR[i] = r;

        maxL = std::max(maxL, std::fabs(l));
        maxR = std::max(maxR, std::fabs(r));
    }

    // Smooth peak meter decay
    const float prevL = peakL_[trackIndex].load(std::memory_order_relaxed);
    const float prevR = peakR_[trackIndex].load(std::memory_order_relaxed);
    peakL_[trackIndex].store(std::max(maxL, prevL * 0.86f), std::memory_order_relaxed);
    peakR_[trackIndex].store(std::max(maxR, prevR * 0.86f), std::memory_order_relaxed);
}

void MixerEngine::mixToOutput(float* outInterleaved, int32_t numFrames) {
    const int32_t n = std::min(numFrames, kMaxAudioBlockSize);

    bool anySolo = false;
    for (int32_t t = 1; t < kNumMixerTracks; ++t) {
        if (tracks_[t].solo) {
            anySolo = true;
            break;
        }
    }

    auto& master = tracks_[0];

    // Process Inserts 1..16 and sum active ones into Master
    for (int32_t t = 1; t < kNumMixerTracks; ++t) {
        auto& track = tracks_[t];
        const bool audible = !track.muted && (!anySolo || track.solo);
        if (!audible) {
            peakL_[t].store(peakL_[t].load(std::memory_order_relaxed) * 0.82f, std::memory_order_relaxed);
            peakR_[t].store(peakR_[t].load(std::memory_order_relaxed) * 0.82f, std::memory_order_relaxed);
            continue;
        }
        processTrackStrip(t, n, false);
        for (int32_t i = 0; i < n; ++i) {
            master.bufL[i] += track.bufL[i];
            master.bufR[i] += track.bufR[i];
        }
    }

    // Process Master bus
    if (master.muted) {
        std::fill_n(outInterleaved, n * 2, 0.0f);
        peakL_[0].store(0.0f, std::memory_order_relaxed);
        peakR_[0].store(0.0f, std::memory_order_relaxed);
        return;
    }

    processTrackStrip(0, n, true);

    for (int32_t i = 0; i < n; ++i) {
        outInterleaved[i * 2] = master.bufL[i];
        outInterleaved[i * 2 + 1] = master.bufR[i];
    }
}

void MixerEngine::setTrackVolume(int32_t trackIndex, float volume) {
    if (trackIndex < 0 || trackIndex >= kNumMixerTracks) return;
    tracks_[trackIndex].volume = dsp::clampf(volume, 0.0f, 1.5f);
}

void MixerEngine::setTrackPan(int32_t trackIndex, float pan) {
    if (trackIndex < 0 || trackIndex >= kNumMixerTracks) return;
    tracks_[trackIndex].pan = dsp::clampf(pan, -1.0f, 1.0f);
}

void MixerEngine::setTrackStereoWidth(int32_t trackIndex, float width) {
    if (trackIndex < 0 || trackIndex >= kNumMixerTracks) return;
    tracks_[trackIndex].stereoWidth = dsp::clampf(width, 0.0f, 2.0f);
}

void MixerEngine::setTrackMuted(int32_t trackIndex, bool muted) {
    if (trackIndex < 0 || trackIndex >= kNumMixerTracks) return;
    tracks_[trackIndex].muted = muted;
}

void MixerEngine::setTrackSolo(int32_t trackIndex, bool solo) {
    if (trackIndex < 0 || trackIndex >= kNumMixerTracks) return;
    tracks_[trackIndex].solo = solo;
}

bool MixerEngine::setFxPlugin(int32_t trackIndex, int32_t slotIndex, const std::string& pluginId, std::unique_ptr<IEffectPlugin> plugin) {
    if (trackIndex < 0 || trackIndex >= kNumMixerTracks) return false;
    if (slotIndex < 0 || slotIndex >= kMaxFxSlots) return false;
    if (plugin) {
        plugin->prepare(sampleRate_, maxBlockSize_);
        plugin->setTempoBpm(currentBpm_);
    }
    tracks_[trackIndex].fxSlots[slotIndex].plugin = std::move(plugin);
    tracks_[trackIndex].fxSlots[slotIndex].pluginId = pluginId;
    tracks_[trackIndex].fxSlots[slotIndex].bypassed = false;
    return true;
}

void MixerEngine::removeFxPlugin(int32_t trackIndex, int32_t slotIndex) {
    if (trackIndex < 0 || trackIndex >= kNumMixerTracks) return;
    if (slotIndex < 0 || slotIndex >= kMaxFxSlots) return;
    tracks_[trackIndex].fxSlots[slotIndex].plugin.reset();
    tracks_[trackIndex].fxSlots[slotIndex].pluginId.clear();
    tracks_[trackIndex].fxSlots[slotIndex].bypassed = false;
}

void MixerEngine::moveFxPlugin(int32_t trackIndex, int32_t fromSlot, int32_t toSlot) {
    if (trackIndex < 0 || trackIndex >= kNumMixerTracks) return;
    if (fromSlot < 0 || fromSlot >= kMaxFxSlots || toSlot < 0 || toSlot >= kMaxFxSlots) return;
    if (fromSlot == toSlot) return;
    std::swap(tracks_[trackIndex].fxSlots[fromSlot], tracks_[trackIndex].fxSlots[toSlot]);
}

void MixerEngine::setFxBypassed(int32_t trackIndex, int32_t slotIndex, bool bypassed) {
    if (trackIndex < 0 || trackIndex >= kNumMixerTracks) return;
    if (slotIndex < 0 || slotIndex >= kMaxFxSlots) return;
    tracks_[trackIndex].fxSlots[slotIndex].bypassed = bypassed;
}

void MixerEngine::setFxParam(int32_t trackIndex, int32_t slotIndex, int32_t paramId, float value) {
    if (trackIndex < 0 || trackIndex >= kNumMixerTracks) return;
    if (slotIndex < 0 || slotIndex >= kMaxFxSlots) return;
    auto& slot = tracks_[trackIndex].fxSlots[slotIndex];
    if (slot.plugin) {
        slot.plugin->setParam(paramId, value);
    }
}

float MixerEngine::getFxParam(int32_t trackIndex, int32_t slotIndex, int32_t paramId) const {
    if (trackIndex < 0 || trackIndex >= kNumMixerTracks) return 0.0f;
    if (slotIndex < 0 || slotIndex >= kMaxFxSlots) return 0.0f;
    const auto& slot = tracks_[trackIndex].fxSlots[slotIndex];
    return slot.plugin ? slot.plugin->getParam(paramId) : 0.0f;
}

IEffectPlugin* MixerEngine::getFxPlugin(int32_t trackIndex, int32_t slotIndex) const {
    if (trackIndex < 0 || trackIndex >= kNumMixerTracks) return nullptr;
    if (slotIndex < 0 || slotIndex >= kMaxFxSlots) return nullptr;
    return tracks_[trackIndex].fxSlots[slotIndex].plugin.get();
}

float MixerEngine::getPeakL(int32_t trackIndex) const {
    if (trackIndex < 0 || trackIndex >= kNumMixerTracks) return 0.0f;
    return peakL_[trackIndex].load(std::memory_order_relaxed);
}

float MixerEngine::getPeakR(int32_t trackIndex) const {
    if (trackIndex < 0 || trackIndex >= kNumMixerTracks) return 0.0f;
    return peakR_[trackIndex].load(std::memory_order_relaxed);
}

} // namespace pocketfl
