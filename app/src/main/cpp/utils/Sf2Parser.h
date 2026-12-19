#pragma once

#include <cstddef>
#include <cstdint>
#include <string>
#include <vector>

namespace pocketfl {

struct Sf2SampleZone {
    uint32_t sampleStart = 0;
    uint32_t sampleEnd = 0;
    uint32_t loopStart = 0;
    uint32_t loopEnd = 0;
    uint32_t sampleRate = 44100;
    int32_t rootKey = 60;
    int32_t pitchCorrectionCents = 0;
    int32_t keyLow = 0;
    int32_t keyHigh = 127;
    int32_t velLow = 0;
    int32_t velHigh = 127;
    int32_t sampleMode = 0; // 0 = no loop, 1 = loop continuously, 3 = loop until release
    float attackSec = 0.005f;
    float decaySec = 0.25f;
    float sustainLevel = 0.75f;
    float releaseSec = 0.25f;
    float filterCutoffHz = 18000.0f;
    float pan = 0.0f;
    float attenuationGain = 1.0f;
};

struct Sf2Preset {
    std::string name;
    uint16_t bank = 0;
    uint16_t program = 0;
    std::vector<Sf2SampleZone> zones;
};

struct Sf2Bank {
    std::string bankName;
    std::vector<float> samplePool; // Normalized -1..+1 PCM pool from sdta/smpl
    std::vector<Sf2Preset> presets;

    bool isValid() const { return !samplePool.empty() && !presets.empty(); }
};

class Sf2Parser {
public:
    static bool parseFromMemory(const uint8_t* data, size_t size, Sf2Bank& outBank);
};

} // namespace pocketfl
