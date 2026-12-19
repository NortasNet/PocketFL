#include "engine/AudioEngine.h"
#include "plugins/PluginRegistry.h"
#include "plugins/fx/ParametricEqPlugin.h"
#include "plugins/instruments/SamplerPlugin.h"
#include "plugins/instruments/SoundFont2Plugin.h"

#include <algorithm>
#include <chrono>
#include <cmath>
#include <cstdio>
#include <cstring>

namespace pocketfl {

AudioEngine::AudioEngine() {
    prepare(48000.0, 512);
}

AudioEngine::~AudioEngine() {
    stop();
}

void AudioEngine::prepare(double sampleRate, int32_t maxBlockSize) {
    sampleRate_ = std::max(8000.0, sampleRate);
    maxBlockSize_ = std::min(std::max(64, maxBlockSize), kMaxAudioBlockSize);
    sequencer_.prepare(sampleRate_);
    mixer_.prepare(sampleRate_, maxBlockSize_);
    for (auto& ch : channels_) {
        if (ch.active && ch.plugin) {
            ch.plugin->prepare(sampleRate_, maxBlockSize_);
        }
    }
}

bool AudioEngine::start() {
#ifndef POCKETFL_HOST_BUILD
    if (aaudio_.isRunning()) return true;
    const bool ok = aaudio_.start([this](float* out, int32_t frames) {
        renderBlock(out, frames);
    });
    if (ok) {
        std::lock_guard<std::mutex> lock(graphMutex_);
        prepare(aaudio_.getSampleRate(), std::max(256, aaudio_.getFramesPerBurst() * 2));
    }
    return ok;
#else
    return true;
#endif
}

void AudioEngine::stop() {
#ifndef POCKETFL_HOST_BUILD
    aaudio_.stop();
#endif
}

void AudioEngine::drainCommands() {
    AudioCommand cmd;
    while (cmdQueue_.pop(cmd)) {
        switch (cmd.type) {
            case AudioCmdType::PreviewNoteOn:
                if (cmd.a >= 0 && cmd.a < kMaxChannels && channels_[cmd.a].active && channels_[cmd.a].plugin) {
                    channels_[cmd.a].plugin->noteOn(cmd.b, cmd.f1);
                }
                break;
            case AudioCmdType::PreviewNoteOff:
                if (cmd.a >= 0 && cmd.a < kMaxChannels && channels_[cmd.a].active && channels_[cmd.a].plugin) {
                    channels_[cmd.a].plugin->noteOff(cmd.b);
                }
                break;
            case AudioCmdType::AllNotesOff:
                for (auto& ch : channels_) {
                    if (ch.active && ch.plugin) ch.plugin->allNotesOff();
                }
                break;
            case AudioCmdType::SetChannelParam:
                if (cmd.a >= 0 && cmd.a < kMaxChannels && channels_[cmd.a].active && channels_[cmd.a].plugin) {
                    channels_[cmd.a].plugin->setParam(cmd.b, cmd.f1);
                }
                break;
            case AudioCmdType::SetChannelMix:
                if (cmd.a >= 0 && cmd.a < kMaxChannels) {
                    channels_[cmd.a].volume = dsp::clampf(cmd.f1, 0.0f, 1.5f);
                    channels_[cmd.a].pan = dsp::clampf(cmd.f2, -1.0f, 1.0f);
                    channels_[cmd.a].muted = (cmd.b & 1) != 0;
                    channels_[cmd.a].solo = (cmd.b & 2) != 0;
                }
                break;
            case AudioCmdType::SetMixerTrackParam:
                if (cmd.b == 0) mixer_.setTrackVolume(cmd.a, cmd.f1);
                else if (cmd.b == 1) mixer_.setTrackPan(cmd.a, cmd.f1);
                else if (cmd.b == 2) mixer_.setTrackStereoWidth(cmd.a, cmd.f1);
                else if (cmd.b == 3) mixer_.setTrackMuted(cmd.a, cmd.c != 0);
                else if (cmd.b == 4) mixer_.setTrackSolo(cmd.a, cmd.c != 0);
                break;
            case AudioCmdType::SetMixerFxParam:
                mixer_.setFxParam(cmd.a, cmd.b, cmd.c, cmd.f1);
                break;
            case AudioCmdType::SetMixerFxBypass:
                mixer_.setFxBypassed(cmd.a, cmd.b, cmd.c != 0);
                break;
            case AudioCmdType::SetTransport:
                if (cmd.a == 0) {
                    sequencer_.setPlaying(cmd.b != 0);
                    if (cmd.b == 0) {
                        for (auto& ch : channels_) {
                            if (ch.active && ch.plugin) ch.plugin->allNotesOff();
                        }
                    }
                } else if (cmd.a == 1) {
                    sequencer_.setSongMode(cmd.b != 0);
                } else if (cmd.a == 2) {
                    sequencer_.setBpm(cmd.f1);
                    mixer_.setTempoBpm(cmd.f1);
                } else if (cmd.a == 3) {
                    sequencer_.setSwing(cmd.f1);
                } else if (cmd.a == 4) {
                    sequencer_.setMetronomeEnabled(cmd.b != 0);
                } else if (cmd.a == 5) {
                    sequencer_.seekTick(static_cast<double>(cmd.f1));
                }
                break;
        }
    }
}

void AudioEngine::renderChannelsAndMix(float* outInterleaved, int32_t numFrames) {
    const int32_t n = std::min(numFrames, kMaxAudioBlockSize);

    mixer_.clearTrackBuffers(n);
    std::fill_n(metroL_.data(), n, 0.0f);
    std::fill_n(metroR_.data(), n, 0.0f);

    sequencer_.processBlock(
        n,
        metroL_.data(),
        metroR_.data(),
        [this](int32_t chIdx, int32_t midiNote, float velocity) {
            if (chIdx >= 0 && chIdx < kMaxChannels && channels_[chIdx].active && channels_[chIdx].plugin) {
                channels_[chIdx].plugin->noteOn(midiNote, velocity);
            }
        },
        [this](int32_t chIdx, int32_t midiNote) {
            if (chIdx >= 0 && chIdx < kMaxChannels && channels_[chIdx].active && channels_[chIdx].plugin) {
                channels_[chIdx].plugin->noteOff(midiNote);
            }
        },
        [this](int32_t chIdx, int32_t targetParam, float value) {
            if (chIdx < 0 || chIdx >= kMaxChannels || !channels_[chIdx].active) return;
            auto& ch = channels_[chIdx];
            if (targetParam == -1) {
                ch.volume = dsp::clampf(value, 0.0f, 1.5f);
            } else if (targetParam == -2) {
                ch.pan = dsp::clampf(value, -1.0f, 1.0f);
            } else if (ch.plugin) {
                ch.plugin->setParam(targetParam, value);
            }
        }
    );

    bool anyChannelSolo = false;
    for (const auto& ch : channels_) {
        if (ch.active && ch.solo) {
            anyChannelSolo = true;
            break;
        }
    }

    for (auto& ch : channels_) {
        if (!ch.active || !ch.plugin) continue;

        std::fill_n(chBufL_.data(), n, 0.0f);
        std::fill_n(chBufR_.data(), n, 0.0f);
        ch.plugin->process(chBufL_.data(), chBufR_.data(), n);

        const bool audible = !ch.muted && (!anyChannelSolo || ch.solo);
        if (!audible) continue;

        const float panAngle = (dsp::clampf(ch.pan, -1.0f, 1.0f) + 1.0f) * 0.25f * static_cast<float>(kPi);
        const float gainL = std::cos(panAngle) * 1.41421356f * ch.volume;
        const float gainR = std::sin(panAngle) * 1.41421356f * ch.volume;

        for (int32_t i = 0; i < n; ++i) {
            chBufL_[i] *= gainL;
            chBufR_[i] *= gainR;
        }

        const int32_t destTrack = std::clamp(ch.mixerTrack, 0, kNumMixerTracks - 1);
        mixer_.addToTrack(destTrack, chBufL_.data(), chBufR_.data(), n);
    }

    // Add metronome directly to master bus
    mixer_.addToTrack(0, metroL_.data(), metroR_.data(), n);
    mixer_.mixToOutput(outInterleaved, n);

    // Feed lock-free master oscilloscope ring buffer
    uint32_t wIdx = scopeWriteIdx_.load(std::memory_order_relaxed);
    for (int32_t i = 0; i < n; ++i) {
        const float mono = 0.5f * (outInterleaved[i * 2] + outInterleaved[i * 2 + 1]);
        scopeRing_[wIdx & (kScopeRingSize - 1)] = mono;
        ++wIdx;
    }
    scopeWriteIdx_.store(wIdx, std::memory_order_release);
}

void AudioEngine::renderBlock(float* outInterleaved, int32_t numFrames) {
    if (!outInterleaved || numFrames <= 0) return;

    // Non-blocking try_lock guarantees zero audio thread stalls during rare graph edits
    std::unique_lock<std::mutex> lock(graphMutex_, std::try_to_lock);
    if (!lock.owns_lock()) {
        std::memset(outInterleaved, 0, sizeof(float) * static_cast<size_t>(numFrames) * 2);
        return;
    }

    const auto t0 = std::chrono::steady_clock::now();
    drainCommands();

    int32_t offset = 0;
    while (offset < numFrames) {
        const int32_t chunk = std::min(numFrames - offset, kMaxAudioBlockSize);
        renderChannelsAndMix(outInterleaved + offset * 2, chunk);
        offset += chunk;
    }

    const auto t1 = std::chrono::steady_clock::now();
    const double elapsedUs = std::chrono::duration<double, std::micro>(t1 - t0).count();
    const double budgetUs = (static_cast<double>(numFrames) / sampleRate_) * 1e6;
    const float instantLoad = static_cast<float>((elapsedUs / std::max(1.0, budgetUs)) * 100.0);
    const float prev = cpuLoadPercent_.load(std::memory_order_relaxed);
    cpuLoadPercent_.store(prev * 0.85f + instantLoad * 0.15f, std::memory_order_relaxed);
}

void AudioEngine::setPlaying(bool playing) {
    cmdQueue_.push({AudioCmdType::SetTransport, 0, playing ? 1 : 0, 0, 0.0f, 0.0f});
}

void AudioEngine::setSongMode(bool songMode) {
    cmdQueue_.push({AudioCmdType::SetTransport, 1, songMode ? 1 : 0, 0, 0.0f, 0.0f});
}

void AudioEngine::setBpm(float bpm) {
    cmdQueue_.push({AudioCmdType::SetTransport, 2, 0, 0, bpm, 0.0f});
}

void AudioEngine::setSwing(float swing01) {
    cmdQueue_.push({AudioCmdType::SetTransport, 3, 0, 0, swing01, 0.0f});
}

void AudioEngine::setMetronome(bool enabled) {
    cmdQueue_.push({AudioCmdType::SetTransport, 4, enabled ? 1 : 0, 0, 0.0f, 0.0f});
}

void AudioEngine::seekTick(double tick) {
    cmdQueue_.push({AudioCmdType::SetTransport, 5, 0, 0, static_cast<float>(tick), 0.0f});
}

void AudioEngine::previewNoteOn(int32_t channelIndex, int32_t midiNote, float velocity) {
    cmdQueue_.push({AudioCmdType::PreviewNoteOn, channelIndex, midiNote, 0, velocity, 0.0f});
}

void AudioEngine::previewNoteOff(int32_t channelIndex, int32_t midiNote) {
    cmdQueue_.push({AudioCmdType::PreviewNoteOff, channelIndex, midiNote, 0, 0.0f, 0.0f});
}

void AudioEngine::allNotesOff() {
    cmdQueue_.push({AudioCmdType::AllNotesOff, 0, 0, 0, 0.0f, 0.0f});
}

void AudioEngine::clearChannels() {
    std::lock_guard<std::mutex> lock(graphMutex_);
    for (auto& ch : channels_) {
        ch.active = false;
        ch.channelId = -1;
        ch.pluginId.clear();
        ch.plugin.reset();
    }
}

bool AudioEngine::setChannelInstrument(int32_t channelIndex, int32_t channelId, const std::string& pluginId, int32_t mixerTrack) {
    if (channelIndex < 0 || channelIndex >= kMaxChannels) return false;
    auto plugin = PluginRegistry::createInstrument(pluginId);
    if (!plugin) return false;

    std::lock_guard<std::mutex> lock(graphMutex_);
    plugin->prepare(sampleRate_, maxBlockSize_);
    auto& slot = channels_[channelIndex];
    slot.active = true;
    slot.channelId = channelId;
    slot.pluginId = pluginId;
    slot.plugin = std::move(plugin);
    slot.mixerTrack = std::clamp(mixerTrack, 0, kNumMixerTracks - 1);
    return true;
}

void AudioEngine::removeChannel(int32_t channelIndex) {
    if (channelIndex < 0 || channelIndex >= kMaxChannels) return;
    std::lock_guard<std::mutex> lock(graphMutex_);
    channels_[channelIndex].active = false;
    channels_[channelIndex].plugin.reset();
    channels_[channelIndex].pluginId.clear();
}

void AudioEngine::setChannelMixerTrack(int32_t channelIndex, int32_t mixerTrack) {
    if (channelIndex < 0 || channelIndex >= kMaxChannels) return;
    std::lock_guard<std::mutex> lock(graphMutex_);
    channels_[channelIndex].mixerTrack = std::clamp(mixerTrack, 0, kNumMixerTracks - 1);
}

void AudioEngine::setChannelMix(int32_t channelIndex, float volume, float pan, bool muted, bool solo) {
    int32_t flags = (muted ? 1 : 0) | (solo ? 2 : 0);
    cmdQueue_.push({AudioCmdType::SetChannelMix, channelIndex, flags, 0, volume, pan});
}

void AudioEngine::setChannelPluginParam(int32_t channelIndex, int32_t paramId, float value) {
    cmdQueue_.push({AudioCmdType::SetChannelParam, channelIndex, paramId, 0, value, 0.0f});
}

bool AudioEngine::loadWavIntoChannel(int32_t channelIndex, const uint8_t* wavBytes, size_t sizeBytes) {
    if (channelIndex < 0 || channelIndex >= kMaxChannels || !wavBytes || sizeBytes == 0) return false;
    std::lock_guard<std::mutex> lock(graphMutex_);
    auto& slot = channels_[channelIndex];
    if (!slot.active || !slot.plugin || slot.pluginId != "inst.sampler") return false;
    auto* sampler = static_cast<SamplerPlugin*>(slot.plugin.get());
    return sampler->loadWavFromMemory(wavBytes, sizeBytes);
}

bool AudioEngine::loadBuiltInDrumIntoChannel(int32_t channelIndex, int32_t drumPresetIndex) {
    if (channelIndex < 0 || channelIndex >= kMaxChannels) return false;
    std::lock_guard<std::mutex> lock(graphMutex_);
    auto& slot = channels_[channelIndex];
    if (!slot.active || !slot.plugin || slot.pluginId != "inst.sampler") return false;
    auto* sampler = static_cast<SamplerPlugin*>(slot.plugin.get());
    return sampler->loadBuiltInDrum(drumPresetIndex);
}

bool AudioEngine::loadSf2IntoChannel(
    int32_t channelIndex,
    const uint8_t* sf2Bytes,
    size_t sizeBytes,
    std::vector<std::string>& outPresetNames
) {
    if (channelIndex < 0 || channelIndex >= kMaxChannels || !sf2Bytes || sizeBytes == 0) return false;
    std::lock_guard<std::mutex> lock(graphMutex_);
    auto& slot = channels_[channelIndex];
    if (!slot.active || !slot.plugin || slot.pluginId != "inst.sf2") return false;
    auto* sf2 = static_cast<SoundFont2Plugin*>(slot.plugin.get());
    if (!sf2->loadSf2FromMemory(sf2Bytes, sizeBytes)) return false;
    outPresetNames = sf2->getPresetNames();
    return true;
}

void AudioEngine::setChannelSf2Preset(int32_t channelIndex, int32_t presetIndex) {
    if (channelIndex < 0 || channelIndex >= kMaxChannels) return;
    std::lock_guard<std::mutex> lock(graphMutex_);
    auto& slot = channels_[channelIndex];
    if (!slot.active || !slot.plugin || slot.pluginId != "inst.sf2") return;
    auto* sf2 = static_cast<SoundFont2Plugin*>(slot.plugin.get());
    sf2->selectPreset(presetIndex);
}

std::vector<float> AudioEngine::getChannelWaveformPreview(int32_t channelIndex, int32_t numPoints) {
    std::vector<float> result;
    if (channelIndex < 0 || channelIndex >= kMaxChannels || numPoints <= 0) return result;
    std::lock_guard<std::mutex> lock(graphMutex_);
    auto& slot = channels_[channelIndex];
    if (!slot.active || !slot.plugin || slot.pluginId != "inst.sampler") return result;
    auto* sampler = static_cast<SamplerPlugin*>(slot.plugin.get());
    return sampler->getWaveformPeaks(numPoints);
}

void AudioEngine::setMixerTrackMix(int32_t trackIndex, float volume, float pan, float stereoWidth, bool muted, bool solo) {
    cmdQueue_.push({AudioCmdType::SetMixerTrackParam, trackIndex, 0, 0, volume, 0.0f});
    cmdQueue_.push({AudioCmdType::SetMixerTrackParam, trackIndex, 1, 0, pan, 0.0f});
    cmdQueue_.push({AudioCmdType::SetMixerTrackParam, trackIndex, 2, 0, stereoWidth, 0.0f});
    cmdQueue_.push({AudioCmdType::SetMixerTrackParam, trackIndex, 3, muted ? 1 : 0, 0.0f, 0.0f});
    cmdQueue_.push({AudioCmdType::SetMixerTrackParam, trackIndex, 4, solo ? 1 : 0, 0.0f, 0.0f});
}

bool AudioEngine::addMixerFx(int32_t trackIndex, int32_t slotIndex, const std::string& pluginId) {
    auto plugin = PluginRegistry::createEffect(pluginId);
    if (!plugin) return false;
    std::lock_guard<std::mutex> lock(graphMutex_);
    return mixer_.setFxPlugin(trackIndex, slotIndex, pluginId, std::move(plugin));
}

void AudioEngine::removeMixerFx(int32_t trackIndex, int32_t slotIndex) {
    std::lock_guard<std::mutex> lock(graphMutex_);
    mixer_.removeFxPlugin(trackIndex, slotIndex);
}

void AudioEngine::moveMixerFx(int32_t trackIndex, int32_t fromSlot, int32_t toSlot) {
    std::lock_guard<std::mutex> lock(graphMutex_);
    mixer_.moveFxPlugin(trackIndex, fromSlot, toSlot);
}

void AudioEngine::setMixerFxBypass(int32_t trackIndex, int32_t slotIndex, bool bypassed) {
    cmdQueue_.push({AudioCmdType::SetMixerFxBypass, trackIndex, slotIndex, bypassed ? 1 : 0, 0.0f, 0.0f});
}

void AudioEngine::setMixerFxParam(int32_t trackIndex, int32_t slotIndex, int32_t paramId, float value) {
    cmdQueue_.push({AudioCmdType::SetMixerFxParam, trackIndex, slotIndex, paramId, value, 0.0f});
}

std::vector<float> AudioEngine::getEqCurve(int32_t trackIndex, int32_t slotIndex, int32_t numPoints) {
    std::vector<float> out(static_cast<size_t>(std::max(0, numPoints)), 0.0f);
    std::lock_guard<std::mutex> lock(graphMutex_);
    auto* fx = mixer_.getFxPlugin(trackIndex, slotIndex);
    if (!fx || std::string(fx->getId()) != "fx.eq5") return out;
    auto* eq = static_cast<ParametricEqPlugin*>(fx);
    for (int32_t i = 0; i < numPoints; ++i) {
        // Log-spaced frequencies from 20 Hz to 20 kHz
        const double t = static_cast<double>(i) / static_cast<double>(std::max(1, numPoints - 1));
        const double freq = 20.0 * std::pow(1000.0, t);
        out[static_cast<size_t>(i)] = eq->getMagnitudeDbAt(freq);
    }
    return out;
}

void AudioEngine::updateSequencerSnapshot(SequencerSnapshot* snapshot) {
    sequencer_.updateSnapshot(snapshot);
}

bool AudioEngine::exportToWav(
    const std::string& outputFilePath,
    int32_t numBars,
    bool songMode,
    const std::function<void(float)>& progressCb
) {
    std::lock_guard<std::mutex> lock(graphMutex_);

    // Flush pending UI commands so latest parameters are reflected in export
    drainCommands();

    const bool wasPlaying = sequencer_.isPlaying();
    const bool wasSong = sequencer_.isSongMode();
    const double prevTick = sequencer_.getPlayheadTick();

    for (auto& ch : channels_) {
        if (ch.active && ch.plugin) ch.plugin->allNotesOff();
    }
    mixer_.resetAllFx();

    sequencer_.setSongMode(songMode);
    sequencer_.setMetronomeEnabled(false);
    sequencer_.seekTick(0.0);
    sequencer_.setPlaying(true);

    const double bpm = static_cast<double>(sequencer_.getBpm());
    const double secondsPerBar = (60.0 / bpm) * 4.0;
    // Add 1.5s tail for reverb/delay decay
    const int32_t totalBars = std::max(1, numBars);
    const double totalSeconds = secondsPerBar * totalBars + 1.5;
    const uint32_t totalFrames = static_cast<uint32_t>(std::ceil(totalSeconds * sampleRate_));
    const uint32_t sampleRateInt = static_cast<uint32_t>(std::lround(sampleRate_));
    const uint32_t dataBytes = totalFrames * 2 * sizeof(int16_t);

    FILE* fp = std::fopen(outputFilePath.c_str(), "wb");
    if (!fp) {
        sequencer_.setPlaying(wasPlaying);
        sequencer_.setSongMode(wasSong);
        sequencer_.seekTick(prevTick);
        return false;
    }

    auto writeU32 = [&](uint32_t v) {
        uint8_t b[4] = {
            static_cast<uint8_t>(v & 0xFF),
            static_cast<uint8_t>((v >> 8) & 0xFF),
            static_cast<uint8_t>((v >> 16) & 0xFF),
            static_cast<uint8_t>((v >> 24) & 0xFF)
        };
        std::fwrite(b, 1, 4, fp);
    };
    auto writeU16 = [&](uint16_t v) {
        uint8_t b[2] = {
            static_cast<uint8_t>(v & 0xFF),
            static_cast<uint8_t>((v >> 8) & 0xFF)
        };
        std::fwrite(b, 1, 2, fp);
    };

    // Standard 44-byte RIFF/WAVE header (16-bit PCM Stereo)
    std::fwrite("RIFF", 1, 4, fp);
    writeU32(36 + dataBytes);
    std::fwrite("WAVE", 1, 4, fp);
    std::fwrite("fmt ", 1, 4, fp);
    writeU32(16);
    writeU16(1); // PCM
    writeU16(2); // Stereo
    writeU32(sampleRateInt);
    writeU32(sampleRateInt * 4);
    writeU16(4);
    writeU16(16);
    std::fwrite("data", 1, 4, fp);
    writeU32(dataBytes);

    constexpr int32_t kBlock = 512;
    std::array<float, kBlock * 2> floatBuf{};
    std::array<int16_t, kBlock * 2> pcmBuf{};

    const uint32_t songFrames = static_cast<uint32_t>(std::ceil(secondsPerBar * totalBars * sampleRate_));
    uint32_t rendered = 0;

    while (rendered < totalFrames) {
        const int32_t chunk = static_cast<int32_t>(std::min<uint32_t>(kBlock, totalFrames - rendered));
        if (rendered >= songFrames && sequencer_.isPlaying()) {
            sequencer_.setPlaying(false);
        }
        renderChannelsAndMix(floatBuf.data(), chunk);
        for (int32_t i = 0; i < chunk * 2; ++i) {
            const float clamped = dsp::clampf(floatBuf[i], -1.0f, 1.0f);
            pcmBuf[i] = static_cast<int16_t>(std::lround(clamped * 32767.0f));
        }
        std::fwrite(pcmBuf.data(), sizeof(int16_t), static_cast<size_t>(chunk) * 2, fp);
        rendered += static_cast<uint32_t>(chunk);
        if (progressCb) {
            progressCb(static_cast<float>(rendered) / static_cast<float>(totalFrames));
        }
    }

    std::fclose(fp);

    // Restore transport state cleanly
    for (auto& ch : channels_) {
        if (ch.active && ch.plugin) ch.plugin->allNotesOff();
    }
    sequencer_.setSongMode(wasSong);
    sequencer_.seekTick(prevTick);
    sequencer_.setPlaying(wasPlaying);
    return true;
}

TelemetrySnapshot AudioEngine::getTelemetry() const {
    TelemetrySnapshot snap;
    snap.playheadTick = sequencer_.getPlayheadTick();
    snap.cpuLoadPercent = cpuLoadPercent_.load(std::memory_order_relaxed);
    for (int32_t i = 0; i < kNumMixerTracks; ++i) {
        snap.peakL[i] = mixer_.getPeakL(i);
        snap.peakR[i] = mixer_.getPeakR(i);
    }
    return snap;
}

void AudioEngine::getScopeAndSpectrum(float* outScope64, float* outSpectrum32) const {
    constexpr int32_t kWindow = 256;
    std::array<float, kWindow> recent{};
    const uint32_t wIdx = scopeWriteIdx_.load(std::memory_order_acquire);
    const uint32_t start = wIdx - kWindow;
    for (int32_t i = 0; i < kWindow; ++i) {
        recent[static_cast<size_t>(i)] = scopeRing_[(start + static_cast<uint32_t>(i)) & (kScopeRingSize - 1)];
    }

    if (outScope64) {
        for (int32_t i = 0; i < 64; ++i) {
            outScope64[i] = recent[static_cast<size_t>(i * 4)];
        }
    }

    if (outSpectrum32) {
        // Hann window + 32 log-spaced Goertzel DFT bins (45 Hz -> 16 kHz)
        std::array<float, kWindow> windowed{};
        for (int32_t i = 0; i < kWindow; ++i) {
            const float win = 0.5f - 0.5f * std::cos(static_cast<float>(kTwoPi * i) / static_cast<float>(kWindow - 1));
            windowed[static_cast<size_t>(i)] = recent[static_cast<size_t>(i)] * win;
        }
        const double sr = std::max(8000.0, sampleRate_);
        for (int32_t b = 0; b < 32; ++b) {
            const double t = static_cast<double>(b) / 31.0;
            const double freq = 45.0 * std::pow(16000.0 / 45.0, t);
            const double omega = kTwoPi * freq / sr;
            const float coeff = static_cast<float>(2.0 * std::cos(omega));
            float s1 = 0.0f, s2 = 0.0f;
            for (int32_t i = 0; i < kWindow; ++i) {
                const float s0 = windowed[static_cast<size_t>(i)] + coeff * s1 - s2;
                s2 = s1;
                s1 = s0;
            }
            const float power = std::max(0.0f, s1 * s1 + s2 * s2 - coeff * s1 * s2);
            const float mag = std::sqrt(power) / (static_cast<float>(kWindow) * 0.25f);
            const float db = 20.0f * std::log10(std::max(1e-5f, mag));
            // Map -56 dB .. 0 dB -> 0 .. 1
            outSpectrum32[b] = dsp::clampf((db + 56.0f) / 56.0f, 0.0f, 1.0f);
        }
    }
}

} // namespace pocketfl
