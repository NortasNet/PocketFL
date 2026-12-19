#pragma once

#include <atomic>
#include <cstdint>
#include <functional>
#include <vector>

namespace pocketfl {

constexpr int32_t kPpq = 96;               // Ticks per quarter note (classic FL Studio)
constexpr int32_t kTicksPerStep = 24;      // 1/16th note = 96 / 4
constexpr int32_t kTicksPerBar = 384;      // 4/4 bar = 96 * 4

struct SeqNoteEvent {
    int32_t channelIndex = 0;
    int32_t midiNote = 60;
    int32_t startTick = 0;
    int32_t durationTicks = 24;
    float velocity = 0.8f;
};

struct SeqAutomationLane {
    int32_t channelIndex = 0;
    int32_t targetParam = 0; // -1 = Channel Volume, -2 = Channel Pan, >= 0 = Instrument Param ID
    std::vector<float> stepValues;
};

struct SeqPatternData {
    int32_t patternId = 0;
    int32_t lengthTicks = kTicksPerBar; // Default 16 steps = 1 bar
    std::vector<SeqNoteEvent> notes;
    std::vector<SeqAutomationLane> automations;
};

struct SeqPlaylistClip {
    int32_t patternId = 0;
    int32_t startTick = 0;
    int32_t lengthTicks = kTicksPerBar;
};

struct SequencerSnapshot {
    int32_t activePatternId = 0;
    int32_t songLengthTicks = kTicksPerBar * 4;
    std::vector<SeqPatternData> patterns;
    std::vector<SeqPlaylistClip> clips;
};

struct ActivePlayingNote {
    int32_t channelIndex = 0;
    int32_t midiNote = 60;
    double endTick = 0.0;
};

class SequencerEngine {
public:
    using NoteOnCallback = std::function<void(int32_t channelIndex, int32_t midiNote, float velocity)>;
    using NoteOffCallback = std::function<void(int32_t channelIndex, int32_t midiNote)>;
    using AutomationCallback = std::function<void(int32_t channelIndex, int32_t targetParam, float value)>;

    SequencerEngine();
    ~SequencerEngine();

    void prepare(double sampleRate);
    void setBpm(float bpm);
    void setSwing(float swing01);
    void setPlaying(bool playing);
    void setSongMode(bool songMode);
    void setMetronomeEnabled(bool enabled);
    void seekTick(double tick);
    void resetAllActiveNotes(const NoteOffCallback& onNoteOff);

    // Called from UI thread: atomically publishes a new pattern/playlist snapshot
    void updateSnapshot(SequencerSnapshot* newSnapshot);
    // Called from UI thread periodically to reclaim retired snapshots safely
    void gcRetiredSnapshots();

    bool isPlaying() const { return playing_.load(std::memory_order_relaxed); }
    bool isSongMode() const { return songMode_.load(std::memory_order_relaxed); }
    float getBpm() const { return bpm_.load(std::memory_order_relaxed); }
    float getSwing() const { return swing_.load(std::memory_order_relaxed); }
    double getPlayheadTick() const { return playheadTickAtomic_.load(std::memory_order_relaxed); }
    int32_t getCurrentLoopLengthTicks() const;

    // Advances sequencer by numFrames, firing note & automation callbacks and optionally writing metronome clicks
    void processBlock(
        int32_t numFrames,
        float* metronomeOutL,
        float* metronomeOutR,
        const NoteOnCallback& onNoteOn,
        const NoteOffCallback& onNoteOff,
        const AutomationCallback& onAutomation = nullptr
    );

private:
    struct RetiredSnapshot {
        SequencerSnapshot* ptr;
        uint64_t retireAfterGen;
    };

    double applySwingToTick(double rawTick) const;
    void scheduleNotesInRange(
        const SequencerSnapshot& snap,
        double rangeStartTick,
        double rangeEndTick,
        const NoteOnCallback& onNoteOn
    );
    void triggerMetronome(bool accented);
    void renderMetronome(float* outL, float* outR, int32_t numFrames);

    double sampleRate_ = 48000.0;
    double currentTick_ = 0.0;

    std::atomic<float> bpm_{128.0f};
    std::atomic<float> swing_{0.0f};
    std::atomic<bool> playing_{false};
    std::atomic<bool> songMode_{false};
    std::atomic<bool> metronomeEnabled_{false};
    std::atomic<double> playheadTickAtomic_{0.0};
    std::atomic<uint64_t> audioBlockGen_{0};

    std::atomic<SequencerSnapshot*> activeSnapshot_{nullptr};
    std::vector<RetiredSnapshot> retiredSnapshots_;

    std::vector<ActivePlayingNote> activeNotes_;

    // Metronome click synth state
    int32_t metroSamplesLeft_ = 0;
    double metroPhase_ = 0.0;
    double metroFreq_ = 1000.0;
    float metroGain_ = 0.0f;
};

} // namespace pocketfl
