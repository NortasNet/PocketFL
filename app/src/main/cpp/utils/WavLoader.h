#pragma once

#include <cstddef>
#include <cstdint>
#include <vector>

namespace pocketfl {

struct AudioSampleBuffer {
    uint32_t sampleRate = 48000;
    std::vector<float> left;
    std::vector<float> right;

    bool empty() const { return left.empty(); }
    size_t numFrames() const { return left.size(); }
};

class WavLoader {
public:
    // Decodes PCM 8/16/24/32-bit and IEEE Float 32-bit WAV files from memory
    static bool loadFromMemory(const uint8_t* data, size_t size, AudioSampleBuffer& outBuffer);
};

} // namespace pocketfl
