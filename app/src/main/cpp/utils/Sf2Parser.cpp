#include "utils/Sf2Parser.h"

#include <algorithm>
#include <cmath>
#include <cstring>

namespace pocketfl {

namespace {

uint16_t u16(const uint8_t* p) {
    return static_cast<uint16_t>(p[0] | (static_cast<uint16_t>(p[1]) << 8));
}

int16_t s16(const uint8_t* p) {
    return static_cast<int16_t>(u16(p));
}

uint32_t u32(const uint8_t* p) {
    return static_cast<uint32_t>(p[0]) |
           (static_cast<uint32_t>(p[1]) << 8) |
           (static_cast<uint32_t>(p[2]) << 16) |
           (static_cast<uint32_t>(p[3]) << 24);
}

std::string readFixedString(const uint8_t* p, size_t maxLen) {
    size_t len = 0;
    while (len < maxLen && p[len] != '\0') ++len;
    return std::string(reinterpret_cast<const char*>(p), len);
}

struct RawPhdr {
    std::string name;
    uint16_t preset = 0;
    uint16_t bank = 0;
    uint16_t bagNdx = 0;
};

struct RawBag {
    uint16_t genNdx = 0;
    uint16_t modNdx = 0;
};

struct RawGen {
    uint16_t oper = 0;
    int16_t sAmount = 0;
    uint8_t loByte = 0;
    uint8_t hiByte = 0;
};

struct RawInst {
    std::string name;
    uint16_t bagNdx = 0;
};

struct RawShdr {
    std::string name;
    uint32_t start = 0;
    uint32_t end = 0;
    uint32_t startLoop = 0;
    uint32_t endLoop = 0;
    uint32_t sampleRate = 44100;
    uint8_t originalPitch = 60;
    int8_t pitchCorrection = 0;
    uint16_t sampleLink = 0;
    uint16_t sampleType = 1;
};

float timecentsToSec(int16_t tc, float minSec, float maxSec) {
    if (tc <= -12000) return minSec;
    float sec = std::pow(2.0f, static_cast<float>(tc) / 1200.0f);
    return std::max(minSec, std::min(maxSec, sec));
}

float centsToHz(int16_t cents) {
    float hz = 8.176f * std::pow(2.0f, static_cast<float>(cents) / 1200.0f);
    return std::max(40.0f, std::min(20000.0f, hz));
}

struct GenValues {
    int32_t keyLow = 0;
    int32_t keyHigh = 127;
    int32_t velLow = 0;
    int32_t velHigh = 127;
    int32_t sampleMode = 0;
    int32_t overridingRootKey = -1;
    int32_t coarseTune = 0;
    int32_t fineTune = 0;
    int32_t startOffset = 0;
    int32_t endOffset = 0;
    int32_t startLoopOffset = 0;
    int32_t endLoopOffset = 0;
    int16_t attackTc = -9000;
    int16_t decayTc = -2400;
    int16_t sustainCb = 0; // centibels attenuation (0 = full sustain, 1000 = -100dB)
    int16_t releaseTc = -2400;
    int16_t filterFcCents = 13500;
    int16_t panTenthPct = 0;
    int16_t initialAttenCb = 0;
    int32_t instrumentIdx = -1;
    int32_t sampleIdx = -1;
};

void applyGen(GenValues& g, const RawGen& rg, bool isPresetLevel) {
    switch (rg.oper) {
        case 0: g.startOffset += rg.sAmount; break;
        case 1: g.endOffset += rg.sAmount; break;
        case 2: g.startLoopOffset += rg.sAmount; break;
        case 3: g.endLoopOffset += rg.sAmount; break;
        case 4: g.startOffset += static_cast<int32_t>(rg.sAmount) * 32768; break;
        case 8: g.filterFcCents = isPresetLevel ? static_cast<int16_t>(g.filterFcCents + rg.sAmount) : rg.sAmount; break;
        case 12: g.endOffset += static_cast<int32_t>(rg.sAmount) * 32768; break;
        case 17: g.panTenthPct = isPresetLevel ? static_cast<int16_t>(g.panTenthPct + rg.sAmount) : rg.sAmount; break;
        case 34: g.attackTc = isPresetLevel ? static_cast<int16_t>(g.attackTc + rg.sAmount) : rg.sAmount; break;
        case 36: g.decayTc = isPresetLevel ? static_cast<int16_t>(g.decayTc + rg.sAmount) : rg.sAmount; break;
        case 37: g.sustainCb = isPresetLevel ? static_cast<int16_t>(g.sustainCb + rg.sAmount) : rg.sAmount; break;
        case 38: g.releaseTc = isPresetLevel ? static_cast<int16_t>(g.releaseTc + rg.sAmount) : rg.sAmount; break;
        case 41: g.instrumentIdx = static_cast<uint16_t>(rg.sAmount); break;
        case 43:
            g.keyLow = std::max<int32_t>(g.keyLow, rg.loByte);
            g.keyHigh = std::min<int32_t>(g.keyHigh, rg.hiByte);
            break;
        case 44:
            g.velLow = std::max<int32_t>(g.velLow, rg.loByte);
            g.velHigh = std::min<int32_t>(g.velHigh, rg.hiByte);
            break;
        case 45: g.startLoopOffset += static_cast<int32_t>(rg.sAmount) * 32768; break;
        case 48: g.initialAttenCb = isPresetLevel ? static_cast<int16_t>(g.initialAttenCb + rg.sAmount) : rg.sAmount; break;
        case 50: g.endLoopOffset += static_cast<int32_t>(rg.sAmount) * 32768; break;
        case 51: g.coarseTune += rg.sAmount; break;
        case 52: g.fineTune += rg.sAmount; break;
        case 53: g.sampleIdx = static_cast<uint16_t>(rg.sAmount); break;
        case 54: g.sampleMode = rg.sAmount; break;
        case 58: g.overridingRootKey = rg.sAmount; break;
        default: break;
    }
}

} // namespace

bool Sf2Parser::parseFromMemory(const uint8_t* data, size_t size, Sf2Bank& outBank) {
    outBank = Sf2Bank{};
    if (!data || size < 12) return false;
    if (std::memcmp(data, "RIFF", 4) != 0 || std::memcmp(data + 8, "sfbk", 4) != 0) {
        return false;
    }

    const uint8_t* smplPtr = nullptr;
    uint32_t smplSize = 0;

    std::vector<RawPhdr> phdrs;
    std::vector<RawBag> pbags;
    std::vector<RawGen> pgens;
    std::vector<RawInst> insts;
    std::vector<RawBag> ibags;
    std::vector<RawGen> igens;
    std::vector<RawShdr> shdrs;

    size_t offset = 12;
    while (offset + 8 <= size) {
        const uint8_t* chunkId = data + offset;
        const uint32_t chunkSize = u32(data + offset + 4);
        offset += 8;
        if (offset + chunkSize > size) break;

        if (std::memcmp(chunkId, "LIST", 4) == 0 && chunkSize >= 4) {
            const uint8_t* listType = data + offset;
            size_t subOff = offset + 4;
            const size_t listEnd = offset + chunkSize;

            while (subOff + 8 <= listEnd) {
                const uint8_t* subId = data + subOff;
                const uint32_t subSize = u32(data + subOff + 4);
                subOff += 8;
                if (subOff + subSize > listEnd) break;

                if (std::memcmp(listType, "INFO", 4) == 0) {
                    if (std::memcmp(subId, "INAM", 4) == 0) {
                        outBank.bankName = readFixedString(data + subOff, subSize);
                    }
                } else if (std::memcmp(listType, "sdta", 4) == 0) {
                    if (std::memcmp(subId, "smpl", 4) == 0) {
                        smplPtr = data + subOff;
                        smplSize = subSize;
                    }
                } else if (std::memcmp(listType, "pdta", 4) == 0) {
                    if (std::memcmp(subId, "phdr", 4) == 0) {
                        for (uint32_t i = 0; i + 38 <= subSize; i += 38) {
                            const uint8_t* p = data + subOff + i;
                            phdrs.push_back({readFixedString(p, 20), u16(p + 20), u16(p + 22), u16(p + 24)});
                        }
                    } else if (std::memcmp(subId, "pbag", 4) == 0) {
                        for (uint32_t i = 0; i + 4 <= subSize; i += 4) {
                            const uint8_t* p = data + subOff + i;
                            pbags.push_back({u16(p), u16(p + 2)});
                        }
                    } else if (std::memcmp(subId, "pgen", 4) == 0) {
                        for (uint32_t i = 0; i + 4 <= subSize; i += 4) {
                            const uint8_t* p = data + subOff + i;
                            pgens.push_back({u16(p), s16(p + 2), p[2], p[3]});
                        }
                    } else if (std::memcmp(subId, "inst", 4) == 0) {
                        for (uint32_t i = 0; i + 22 <= subSize; i += 22) {
                            const uint8_t* p = data + subOff + i;
                            insts.push_back({readFixedString(p, 20), u16(p + 20)});
                        }
                    } else if (std::memcmp(subId, "ibag", 4) == 0) {
                        for (uint32_t i = 0; i + 4 <= subSize; i += 4) {
                            const uint8_t* p = data + subOff + i;
                            ibags.push_back({u16(p), u16(p + 2)});
                        }
                    } else if (std::memcmp(subId, "igen", 4) == 0) {
                        for (uint32_t i = 0; i + 4 <= subSize; i += 4) {
                            const uint8_t* p = data + subOff + i;
                            igens.push_back({u16(p), s16(p + 2), p[2], p[3]});
                        }
                    } else if (std::memcmp(subId, "shdr", 4) == 0) {
                        for (uint32_t i = 0; i + 46 <= subSize; i += 46) {
                            const uint8_t* p = data + subOff + i;
                            RawShdr s;
                            s.name = readFixedString(p, 20);
                            s.start = u32(p + 20);
                            s.end = u32(p + 24);
                            s.startLoop = u32(p + 28);
                            s.endLoop = u32(p + 32);
                            s.sampleRate = u32(p + 36);
                            s.originalPitch = p[40];
                            s.pitchCorrection = static_cast<int8_t>(p[41]);
                            s.sampleLink = u16(p + 42);
                            s.sampleType = u16(p + 44);
                            shdrs.push_back(std::move(s));
                        }
                    }
                }

                subOff += subSize;
                if (subSize & 1) ++subOff;
            }
        }

        offset += chunkSize;
        if (chunkSize & 1) ++offset;
    }

    if (!smplPtr || smplSize < 2 || phdrs.size() < 2 || insts.size() < 2 || shdrs.size() < 2) {
        return false;
    }

    const size_t totalSamples = smplSize / 2;
    outBank.samplePool.resize(totalSamples);
    for (size_t i = 0; i < totalSamples; ++i) {
        outBank.samplePool[i] = static_cast<float>(s16(smplPtr + i * 2)) / 32768.0f;
    }

    // Build presets (last phdr is sentinel "EOP")
    for (size_t pIdx = 0; pIdx + 1 < phdrs.size(); ++pIdx) {
        const auto& ph = phdrs[pIdx];
        const uint16_t pBagStart = ph.bagNdx;
        const uint16_t pBagEnd = std::min<uint16_t>(phdrs[pIdx + 1].bagNdx, static_cast<uint16_t>(pbags.size()));
        if (pBagStart >= pBagEnd) continue;

        Sf2Preset preset;
        preset.name = ph.name.empty() ? ("Preset " + std::to_string(pIdx)) : ph.name;
        preset.bank = ph.bank;
        preset.program = ph.preset;

        GenValues presetGlobal{};
        bool hasPresetGlobal = false;

        for (uint16_t b = pBagStart; b < pBagEnd; ++b) {
            const uint16_t gStart = pbags[b].genNdx;
            const uint16_t gEnd = (b + 1 < pbags.size()) ? pbags[b + 1].genNdx : static_cast<uint16_t>(pgens.size());

            GenValues pZone = hasPresetGlobal ? presetGlobal : GenValues{};
            pZone.instrumentIdx = -1;
            for (uint16_t g = gStart; g < gEnd && g < pgens.size(); ++g) {
                applyGen(pZone, pgens[g], true);
            }

            if (pZone.instrumentIdx < 0) {
                if (b == pBagStart) {
                    presetGlobal = pZone;
                    hasPresetGlobal = true;
                }
                continue;
            }

            if (static_cast<size_t>(pZone.instrumentIdx) + 1 >= insts.size()) continue;
            const auto& inst = insts[static_cast<size_t>(pZone.instrumentIdx)];
            const uint16_t iBagStart = inst.bagNdx;
            const uint16_t iBagEnd = std::min<uint16_t>(
                insts[static_cast<size_t>(pZone.instrumentIdx) + 1].bagNdx,
                static_cast<uint16_t>(ibags.size())
            );

            GenValues instGlobal{};
            bool hasInstGlobal = false;

            for (uint16_t ib = iBagStart; ib < iBagEnd; ++ib) {
                const uint16_t igStart = ibags[ib].genNdx;
                const uint16_t igEnd = (ib + 1 < ibags.size()) ? ibags[ib + 1].genNdx : static_cast<uint16_t>(igens.size());

                GenValues iZone = hasInstGlobal ? instGlobal : GenValues{};
                iZone.sampleIdx = -1;
                for (uint16_t ig = igStart; ig < igEnd && ig < igens.size(); ++ig) {
                    applyGen(iZone, igens[ig], false);
                }

                if (iZone.sampleIdx < 0) {
                    if (ib == iBagStart) {
                        instGlobal = iZone;
                        hasInstGlobal = true;
                    }
                    continue;
                }

                if (static_cast<size_t>(iZone.sampleIdx) >= shdrs.size()) continue;
                const auto& sh = shdrs[static_cast<size_t>(iZone.sampleIdx)];
                if (sh.end <= sh.start || sh.end > totalSamples) continue;

                // Combine instrument zone + preset zone
                Sf2SampleZone z;
                const int64_t sStart = std::max<int64_t>(0, static_cast<int64_t>(sh.start) + iZone.startOffset);
                const int64_t sEnd = std::min<int64_t>(static_cast<int64_t>(totalSamples), static_cast<int64_t>(sh.end) + iZone.endOffset);
                if (sEnd <= sStart) continue;

                z.sampleStart = static_cast<uint32_t>(sStart);
                z.sampleEnd = static_cast<uint32_t>(sEnd);
                const int64_t lStart = std::clamp<int64_t>(static_cast<int64_t>(sh.startLoop) + iZone.startLoopOffset, sStart, sEnd);
                const int64_t lEnd = std::clamp<int64_t>(static_cast<int64_t>(sh.endLoop) + iZone.endLoopOffset, lStart, sEnd);
                z.loopStart = static_cast<uint32_t>(lStart);
                z.loopEnd = static_cast<uint32_t>(lEnd);
                z.sampleRate = sh.sampleRate > 0 ? sh.sampleRate : 44100;

                const int32_t baseRoot = (iZone.overridingRootKey >= 0 && iZone.overridingRootKey <= 127)
                    ? iZone.overridingRootKey
                    : ((sh.originalPitch <= 127) ? sh.originalPitch : 60);
                z.rootKey = baseRoot - (iZone.coarseTune + pZone.coarseTune);
                z.pitchCorrectionCents = sh.pitchCorrection + iZone.fineTune + pZone.fineTune;

                z.keyLow = std::max(iZone.keyLow, pZone.keyLow);
                z.keyHigh = std::min(iZone.keyHigh, pZone.keyHigh);
                z.velLow = std::max(iZone.velLow, pZone.velLow);
                z.velHigh = std::min(iZone.velHigh, pZone.velHigh);
                if (z.keyLow > z.keyHigh || z.velLow > z.velHigh) continue;

                z.sampleMode = iZone.sampleMode;
                z.attackSec = timecentsToSec(iZone.attackTc, 0.002f, 8.0f);
                z.decaySec = timecentsToSec(iZone.decayTc, 0.01f, 12.0f);
                const float sustainDb = -static_cast<float>(std::clamp<int>(iZone.sustainCb, 0, 1000)) * 0.1f;
                z.sustainLevel = std::pow(10.0f, sustainDb * 0.05f);
                z.releaseSec = timecentsToSec(iZone.releaseTc, 0.015f, 8.0f);
                z.filterCutoffHz = centsToHz(iZone.filterFcCents);
                z.pan = std::clamp(static_cast<float>(iZone.panTenthPct + pZone.panTenthPct) / 500.0f, -1.0f, 1.0f);
                const float attenDb = -static_cast<float>(std::clamp<int>(iZone.initialAttenCb + pZone.initialAttenCb, 0, 1000)) * 0.04f;
                z.attenuationGain = std::pow(10.0f, attenDb * 0.05f);

                preset.zones.push_back(z);
            }
        }

        if (!preset.zones.empty()) {
            outBank.presets.push_back(std::move(preset));
        }
    }

    std::sort(outBank.presets.begin(), outBank.presets.end(), [](const Sf2Preset& a, const Sf2Preset& b) {
        if (a.bank != b.bank) return a.bank < b.bank;
        return a.program < b.program;
    });

    return outBank.isValid();
}

} // namespace pocketfl
