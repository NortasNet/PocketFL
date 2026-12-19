#include "utils/WavLoader.h"

#include <algorithm>
#include <cmath>
#include <cstring>

namespace pocketfl {

namespace {

uint16_t readU16LE(const uint8_t* p) {
    return static_cast<uint16_t>(p[0] | (static_cast<uint16_t>(p[1]) << 8));
}

uint32_t readU32LE(const uint8_t* p) {
    return static_cast<uint32_t>(p[0]) |
           (static_cast<uint32_t>(p[1]) << 8) |
           (static_cast<uint32_t>(p[2]) << 16) |
           (static_cast<uint32_t>(p[3]) << 24);
}

int32_t readS24LE(const uint8_t* p) {
    int32_t v = static_cast<int32_t>(p[0]) |
                (static_cast<int32_t>(p[1]) << 8) |
                (static_cast<int32_t>(p[2]) << 16);
    if (v & 0x800000) v |= 0xFF000000;
    return v;
}

} // namespace

bool WavLoader::loadFromMemory(const uint8_t* data, size_t size, AudioSampleBuffer& outBuffer) {
    if (!data || size < 44) return false;
    if (std::memcmp(data, "RIFF", 4) != 0 || std::memcmp(data + 8, "WAVE", 4) != 0) {
        return false;
    }

    uint16_t audioFormat = 0;
    uint16_t numChannels = 0;
    uint32_t sampleRate = 0;
    uint16_t bitsPerSample = 0;

    const uint8_t* dataChunk = nullptr;
    uint32_t dataChunkSize = 0;

    size_t offset = 12;
    while (offset + 8 <= size) {
        const uint8_t* id = data + offset;
        const uint32_t chunkSize = readU32LE(data + offset + 4);
        offset += 8;
        if (offset + chunkSize > size) {
            // Clamp truncated data chunk safely if RIFF size is slightly off
            if (std::memcmp(id, "data", 4) == 0 && offset < size) {
                dataChunk = data + offset;
                dataChunkSize = static_cast<uint32_t>(size - offset);
            }
            break;
        }

        if (std::memcmp(id, "fmt ", 4) == 0 && chunkSize >= 16) {
            audioFormat = readU16LE(data + offset);
            numChannels = readU16LE(data + offset + 2);
            sampleRate = readU32LE(data + offset + 4);
            bitsPerSample = readU16LE(data + offset + 14);
            // Handle WAVE_FORMAT_EXTENSIBLE (0xFFFE)
            if (audioFormat == 0xFFFE && chunkSize >= 40) {
                audioFormat = readU16LE(data + offset + 24);
            }
        } else if (std::memcmp(id, "data", 4) == 0) {
            dataChunk = data + offset;
            dataChunkSize = chunkSize;
        }

        offset += chunkSize;
        if (chunkSize & 1) ++offset; // RIFF word alignment
    }

    if (!dataChunk || dataChunkSize == 0 || numChannels == 0 || numChannels > 8 || sampleRate == 0) {
        return false;
    }
    if (audioFormat != 1 && audioFormat != 3) {
        return false; // Only PCM (1) and IEEE Float (3)
    }

    const uint32_t bytesPerSample = bitsPerSample / 8;
    if (bytesPerSample == 0) return false;
    const uint32_t frameSize = bytesPerSample * numChannels;
    const uint32_t numFrames = dataChunkSize / frameSize;
    if (numFrames == 0) return false;

    outBuffer.sampleRate = sampleRate;
    outBuffer.left.resize(numFrames);
    outBuffer.right.resize(numFrames);

    auto readSample = [&](const uint8_t* p) -> float {
        if (audioFormat == 3 && bitsPerSample == 32) {
            float f = 0.0f;
            std::memcpy(&f, p, sizeof(float));
            return std::isfinite(f) ? f : 0.0f;
        }
        if (audioFormat == 1) {
            switch (bitsPerSample) {
                case 8:
                    return (static_cast<float>(p[0]) - 128.0f) / 128.0f;
                case 16: {
                    int16_t s = static_cast<int16_t>(readU16LE(p));
                    return static_cast<float>(s) / 32768.0f;
                }
                case 24: {
                    int32_t s = readS24LE(p);
                    return static_cast<float>(s) / 8388608.0f;
                }
                case 32: {
                    int32_t s = static_cast<int32_t>(readU32LE(p));
                    return static_cast<float>(s) / 2147483648.0f;
                }
                default:
                    return 0.0f;
            }
        }
        return 0.0f;
    };

    for (uint32_t i = 0; i < numFrames; ++i) {
        const uint8_t* framePtr = dataChunk + static_cast<size_t>(i) * frameSize;
        const float l = readSample(framePtr);
        const float r = (numChannels >= 2) ? readSample(framePtr + bytesPerSample) : l;
        outBuffer.left[i] = l;
        outBuffer.right[i] = r;
    }

    return true;
}

} // namespace pocketfl
