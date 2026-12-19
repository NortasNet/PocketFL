#include "engine/SequencerEngine.h"
#include "plugins/IAudioPlugin.h"

#include <algorithm>
#include <cmath>

namespace pocketfl {

SequencerEngine::SequencerEngine() {
    activeNotes_.reserve(128);
    auto* initial = new SequencerSnapshot();
    activeSnapshot_.store(initial, std::memory_order_release);
}

SequencerEngine::~SequencerEngine() {
    auto* cur = activeSnapshot_.exchange(nullptr, std::memory_order_acq_rel);
    delete cur;
    for (auto& r : retiredSnapshots_) {
        delete r.ptr;
    }
    retiredSnapshots_.clear();
}

void SequencerEngine::prepare(double sampleRate) {
    sampleRate_ = std::max(8000.0, sampleRate);
}

void SequencerEngine::setBpm(float bpm) {
    bpm_.store(dsp::clampf(bpm, 40.0f, 240.0f), std::memory_order_relaxed);
}

void SequencerEngine::setSwing(float swing01) {
    swing_.store(dsp::clampf(swing01, 0.0f, 1.0f), std::memory_order_relaxed);
}

void SequencerEngine::setPlaying(bool playing) {
    playing_.store(playing, std::memory_order_relaxed);
}

void SequencerEngine::setSongMode(bool songMode) {
    songMode_.store(songMode, std::memory_order_relaxed);
}

void SequencerEngine::setMetronomeEnabled(bool enabled) {
    metronomeEnabled_.store(enabled, std::memory_order_relaxed);
}

void SequencerEngine::seekTick(double tick) {
    currentTick_ = std::max(0.0, tick);
    playheadTickAtomic_.store(currentTick_, std::memory_order_relaxed);
}

void SequencerEngine::resetAllActiveNotes(const NoteOffCallback& onNoteOff) {
    for (const auto& n : activeNotes_) {
        onNoteOff(n.channelIndex, n.midiNote);
    }
    activeNotes_.clear();
}

void SequencerEngine::updateSnapshot(SequencerSnapshot* newSnapshot) {
    auto* old = activeSnapshot_.exchange(newSnapshot, std::memory_order_acq_rel);
    if (old != nullptr) {
        const uint64_t gen = audioBlockGen_.load(std::memory_order_acquire);
        retiredSnapshots_.push_back({old, gen + 3});
    }
    gcRetiredSnapshots();
}

void SequencerEngine::gcRetiredSnapshots() {
    const uint64_t curGen = audioBlockGen_.load(std::memory_order_acquire);
    auto it = retiredSnapshots_.begin();
    while (it != retiredSnapshots_.end()) {
        if (curGen >= it->retireAfterGen) {
            delete it->ptr;
            it = retiredSnapshots_.erase(it);
        } else {
            ++it;
        }
    }
}

int32_t SequencerEngine::getCurrentLoopLengthTicks() const {
    const auto* snap = activeSnapshot_.load(std::memory_order_acquire);
    if (!snap) return kTicksPerBar;
    if (songMode_.load(std::memory_order_relaxed)) {
        return std::max(kTicksPerBar, snap->songLengthTicks);
    }
    for (const auto& pat : snap->patterns) {
        if (pat.patternId == snap->activePatternId) {
            return std::max(kTicksPerStep * 4, pat.lengthTicks);
        }
    }
    return kTicksPerBar;
}

double SequencerEngine::applySwingToTick(double rawTick) const {
    const double swingAmt = static_cast<double>(swing_.load(std::memory_order_relaxed));
    if (swingAmt <= 0.001) return rawTick;
    // Delay odd 16th-note subdivisions (step 1, 3, 5, ...) up to 1/3 of a step (triplet feel)
    const double stepIndex = rawTick / static_cast<double>(kTicksPerStep);
    const int32_t wholeStep = static_cast<int32_t>(std::floor(stepIndex + 1e-6));
    const double frac = stepIndex - static_cast<double>(wholeStep);
    if ((wholeStep & 1) == 1 && frac < 0.15) {
        return rawTick + swingAmt * (static_cast<double>(kTicksPerStep) * 0.33);
    }
    return rawTick;
}

void SequencerEngine::triggerMetronome(bool accented) {
    metroSamplesLeft_ = static_cast<int32_t>(sampleRate_ * 0.025);
    metroPhase_ = 0.0;
    metroFreq_ = accented ? 1480.0 : 980.0;
    metroGain_ = accented ? 0.28f : 0.16f;
}

void SequencerEngine::renderMetronome(float* outL, float* outR, int32_t numFrames) {
    if (!outL || !outR || metroSamplesLeft_ <= 0) return;
    const double phaseInc = kTwoPi * metroFreq_ / sampleRate_;
    for (int32_t i = 0; i < numFrames && metroSamplesLeft_ > 0; ++i) {
        const float env = static_cast<float>(metroSamplesLeft_) / static_cast<float>(sampleRate_ * 0.025);
        const float s = static_cast<float>(std::sin(metroPhase_)) * env * env * metroGain_;
        outL[i] += s;
        outR[i] += s;
        metroPhase_ += phaseInc;
        --metroSamplesLeft_;
    }
}

void SequencerEngine::scheduleNotesInRange(
    const SequencerSnapshot& snap,
    double rangeStartTick,
    double rangeEndTick,
    const NoteOnCallback& onNoteOn
) {
    const bool isSong = songMode_.load(std::memory_order_relaxed);

    auto emitPattern = [&](const SeqPatternData& pat, double baseOffsetTick, double clipEndTick) {
        const double patLen = static_cast<double>(std::max(kTicksPerStep, pat.lengthTicks));
        for (const auto& ev : pat.notes) {
            if (ev.startTick < 0 || ev.startTick >= pat.lengthTicks) continue;
            const double swungLocal = applySwingToTick(static_cast<double>(ev.startTick));
            const double absStart = baseOffsetTick + swungLocal;
            if (absStart >= clipEndTick) continue;
            if (absStart >= rangeStartTick && absStart < rangeEndTick) {
                onNoteOn(ev.channelIndex, ev.midiNote, ev.velocity);
                const double dur = static_cast<double>(std::max(4, ev.durationTicks));
                const double endTick = std::min(absStart + dur, std::min(clipEndTick, baseOffsetTick + patLen));
                activeNotes_.push_back({ev.channelIndex, ev.midiNote, endTick});
            }
        }
    };

    if (!isSong) {
        for (const auto& pat : snap.patterns) {
            if (pat.patternId == snap.activePatternId) {
                emitPattern(pat, 0.0, static_cast<double>(std::max(kTicksPerStep, pat.lengthTicks)));
                break;
            }
        }
    } else {
        for (const auto& clip : snap.clips) {
            const double cStart = static_cast<double>(clip.startTick);
            const double cEnd = cStart + static_cast<double>(clip.lengthTicks);
            if (rangeEndTick <= cStart || rangeStartTick >= cEnd) continue;
            for (const auto& pat : snap.patterns) {
                if (pat.patternId == clip.patternId) {
                    emitPattern(pat, cStart, cEnd);
                    break;
                }
            }
        }
    }
}

void SequencerEngine::processBlock(
    int32_t numFrames,
    float* metronomeOutL,
    float* metronomeOutR,
    const NoteOnCallback& onNoteOn,
    const NoteOffCallback& onNoteOff,
    const AutomationCallback& onAutomation
) {
    audioBlockGen_.fetch_add(1, std::memory_order_release);

    if (!playing_.load(std::memory_order_relaxed)) {
        if (!activeNotes_.empty()) {
            resetAllActiveNotes(onNoteOff);
        }
        renderMetronome(metronomeOutL, metronomeOutR, numFrames);
        return;
    }

    const auto* snap = activeSnapshot_.load(std::memory_order_acquire);
    if (!snap) {
        renderMetronome(metronomeOutL, metronomeOutR, numFrames);
        return;
    }

    const double bpm = static_cast<double>(bpm_.load(std::memory_order_relaxed));
    const double ticksPerSecond = (bpm / 60.0) * static_cast<double>(kPpq);
    const double deltaTicks = ticksPerSecond * (static_cast<double>(numFrames) / sampleRate_);

    const double loopLength = static_cast<double>(std::max(kTicksPerStep * 4, getCurrentLoopLengthTicks()));
    if (currentTick_ >= loopLength) {
        currentTick_ = std::fmod(currentTick_, loopLength);
    }

    const double startTick = currentTick_;
    const double endTick = startTick + deltaTicks;

    // Metronome beat crossing check
    if (metronomeEnabled_.load(std::memory_order_relaxed)) {
        const int32_t prevBeat = static_cast<int32_t>(std::floor(startTick / static_cast<double>(kPpq)));
        const int32_t nextBeat = static_cast<int32_t>(std::floor(endTick / static_cast<double>(kPpq)));
        if (startTick < 1e-4 || nextBeat > prevBeat) {
            const int32_t beatMod = (startTick < 1e-4 ? 0 : nextBeat) % 4;
            triggerMetronome(beatMod == 0);
        }
    }

    auto processNoteOffsUpTo = [&](double tickLimit, bool forceWrap) {
        size_t i = 0;
        while (i < activeNotes_.size()) {
            if (forceWrap || activeNotes_[i].endTick <= tickLimit) {
                onNoteOff(activeNotes_[i].channelIndex, activeNotes_[i].midiNote);
                activeNotes_[i] = activeNotes_.back();
                activeNotes_.pop_back();
            } else {
                ++i;
            }
        }
    };

    if (endTick < loopLength) {
        processNoteOffsUpTo(endTick, false);
        scheduleNotesInRange(*snap, startTick, endTick, onNoteOn);
        currentTick_ = endTick;
    } else {
        // Handle loop wrap cleanly
        processNoteOffsUpTo(loopLength, true);
        scheduleNotesInRange(*snap, startTick, loopLength, onNoteOn);
        const double wrappedEnd = std::fmod(endTick, loopLength);
        scheduleNotesInRange(*snap, 0.0, wrappedEnd, onNoteOn);
        currentTick_ = wrappedEnd;
    }

    // Evaluate smooth linear automation lanes for active pattern / active song clip
    if (onAutomation) {
        auto evalPatternAuto = [&](const SeqPatternData& pat, double localTick) {
            if (pat.automations.empty()) return;
            const double stepPos = std::max(0.0, localTick / static_cast<double>(kTicksPerStep));
            for (const auto& lane : pat.automations) {
                if (lane.stepValues.empty()) continue;
                const size_t n = lane.stepValues.size();
                const size_t i0 = static_cast<size_t>(std::floor(stepPos)) % n;
                const size_t i1 = (i0 + 1) % n;
                const float frac = static_cast<float>(stepPos - std::floor(stepPos));
                const float val = lane.stepValues[i0] + (lane.stepValues[i1] - lane.stepValues[i0]) * frac;
                onAutomation(lane.channelIndex, lane.targetParam, val);
            }
        };

        if (!songMode_.load(std::memory_order_relaxed)) {
            for (const auto& pat : snap->patterns) {
                if (pat.patternId == snap->activePatternId) {
                    evalPatternAuto(pat, currentTick_);
                    break;
                }
            }
        } else {
            for (const auto& clip : snap->clips) {
                const double cStart = static_cast<double>(clip.startTick);
                const double cEnd = cStart + static_cast<double>(clip.lengthTicks);
                if (currentTick_ >= cStart && currentTick_ < cEnd) {
                    for (const auto& pat : snap->patterns) {
                        if (pat.patternId == clip.patternId) {
                            evalPatternAuto(pat, currentTick_ - cStart);
                            break;
                        }
                    }
                }
            }
        }
    }

    playheadTickAtomic_.store(currentTick_, std::memory_order_relaxed);
    renderMetronome(metronomeOutL, metronomeOutR, numFrames);
}

} // namespace pocketfl
