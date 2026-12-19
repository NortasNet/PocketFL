#include "engine/AudioEngine.h"
#include "plugins/PluginRegistry.h"
#include "plugins/fx/ParametricEqPlugin.h"
#include "plugins/instruments/SoundFont2Plugin.h"
#include "utils/Sf2Parser.h"
#include "utils/WavLoader.h"

#include <cmath>
#include <cstdio>
#include <cstring>
#include <vector>

using namespace pocketfl;

namespace {

int gFailures = 0;

void check(bool cond, const char* msg) {
    if (!cond) {
        std::fprintf(stderr, "[FAIL] %s\n", msg);
        ++gFailures;
    } else {
        std::printf("[PASS] %s\n", msg);
    }
}

void pushU16(std::vector<uint8_t>& out, uint16_t v) {
    out.push_back(static_cast<uint8_t>(v & 0xFF));
    out.push_back(static_cast<uint8_t>((v >> 8) & 0xFF));
}

void pushU32(std::vector<uint8_t>& out, uint32_t v) {
    out.push_back(static_cast<uint8_t>(v & 0xFF));
    out.push_back(static_cast<uint8_t>((v >> 8) & 0xFF));
    out.push_back(static_cast<uint8_t>((v >> 16) & 0xFF));
    out.push_back(static_cast<uint8_t>((v >> 24) & 0xFF));
}

void pushTag(std::vector<uint8_t>& out, const char tag[4]) {
    for (int i = 0; i < 4; ++i) out.push_back(static_cast<uint8_t>(tag[i]));
}

void pushFixedStr(std::vector<uint8_t>& out, const char* s, size_t len) {
    size_t sl = std::strlen(s);
    for (size_t i = 0; i < len; ++i) {
        out.push_back(i < sl ? static_cast<uint8_t>(s[i]) : 0);
    }
}

std::vector<uint8_t> buildSyntheticWav() {
    const uint32_t sr = 48000;
    const uint32_t frames = 2400;
    const uint32_t dataBytes = frames * 2;
    std::vector<uint8_t> w;
    pushTag(w, "RIFF");
    pushU32(w, 36 + dataBytes);
    pushTag(w, "WAVE");
    pushTag(w, "fmt ");
    pushU32(w, 16);
    pushU16(w, 1); // PCM
    pushU16(w, 1); // Mono
    pushU32(w, sr);
    pushU32(w, sr * 2);
    pushU16(w, 2);
    pushU16(w, 16);
    pushTag(w, "data");
    pushU32(w, dataBytes);
    for (uint32_t i = 0; i < frames; ++i) {
        const float s = std::sin(static_cast<float>(kTwoPi * 440.0 * i / sr)) * 0.7f;
        pushU16(w, static_cast<uint16_t>(static_cast<int16_t>(s * 32767.0f)));
    }
    return w;
}

std::vector<uint8_t> buildMinimalSf2() {
    // Build a valid minimal RIFF/sfbk SoundFont 2 with 1 preset ("Test Sine"), 1 instrument, 1 sample
    const uint32_t numSamples = 4096;
    std::vector<uint8_t> smpl;
    for (uint32_t i = 0; i < numSamples; ++i) {
        const float s = std::sin(static_cast<float>(kTwoPi * 261.625 * i / 44100.0)) * 0.8f;
        pushU16(smpl, static_cast<uint16_t>(static_cast<int16_t>(s * 32767.0f)));
    }

    auto wrapChunk = [](const char id[4], const std::vector<uint8_t>& body) {
        std::vector<uint8_t> c;
        pushTag(c, id);
        pushU32(c, static_cast<uint32_t>(body.size()));
        c.insert(c.end(), body.begin(), body.end());
        if (body.size() & 1) c.push_back(0);
        return c;
    };

    auto wrapList = [&](const char listType[4], const std::vector<uint8_t>& content) {
        std::vector<uint8_t> body;
        pushTag(body, listType);
        body.insert(body.end(), content.begin(), content.end());
        return wrapChunk("LIST", body);
    };

    // INFO list
    std::vector<uint8_t> inam = {'T', 'e', 's', 't', 'B', 'a', 'n', 'k', 0, 0};
    auto infoList = wrapList("INFO", wrapChunk("INAM", inam));

    // sdta list
    auto sdtaList = wrapList("sdta", wrapChunk("smpl", smpl));

    // pdta subchunks
    std::vector<uint8_t> phdr;
    // Preset 0
    pushFixedStr(phdr, "Test Sine Piano", 20);
    pushU16(phdr, 0); pushU16(phdr, 0); pushU16(phdr, 0);
    pushU32(phdr, 0); pushU32(phdr, 0); pushU32(phdr, 0);
    // EOP sentinel
    pushFixedStr(phdr, "EOP", 20);
    pushU16(phdr, 0); pushU16(phdr, 0); pushU16(phdr, 1);
    pushU32(phdr, 0); pushU32(phdr, 0); pushU32(phdr, 0);

    std::vector<uint8_t> pbag;
    pushU16(pbag, 0); pushU16(pbag, 0);
    pushU16(pbag, 1); pushU16(pbag, 0);

    std::vector<uint8_t> pgen;
    pushU16(pgen, 41); pushU16(pgen, 0); // instrument = 0

    std::vector<uint8_t> inst;
    pushFixedStr(inst, "Inst0", 20); pushU16(inst, 0);
    pushFixedStr(inst, "EOI", 20);   pushU16(inst, 1);

    std::vector<uint8_t> ibag;
    pushU16(ibag, 0); pushU16(ibag, 0);
    pushU16(ibag, 2); pushU16(ibag, 0);

    std::vector<uint8_t> igen;
    pushU16(igen, 54); pushU16(igen, 1); // sampleModes = loop
    pushU16(igen, 53); pushU16(igen, 0); // sampleID = 0

    std::vector<uint8_t> shdr;
    pushFixedStr(shdr, "SineSample", 20);
    pushU32(shdr, 0);
    pushU32(shdr, numSamples);
    pushU32(shdr, 500);
    pushU32(shdr, 3500);
    pushU32(shdr, 44100);
    shdr.push_back(60); // originalPitch
    shdr.push_back(0);  // pitchCorrection
    pushU16(shdr, 0);
    pushU16(shdr, 1);
    // EOS sentinel
    pushFixedStr(shdr, "EOS", 20);
    for (int i = 0; i < 26; ++i) shdr.push_back(0);

    std::vector<uint8_t> pdtaContent;
    for (const auto& sub : {
        wrapChunk("phdr", phdr), wrapChunk("pbag", pbag), wrapChunk("pgen", pgen),
        wrapChunk("inst", inst), wrapChunk("ibag", ibag), wrapChunk("igen", igen),
        wrapChunk("shdr", shdr)
    }) {
        pdtaContent.insert(pdtaContent.end(), sub.begin(), sub.end());
    }
    auto pdtaList = wrapList("pdta", pdtaContent);

    std::vector<uint8_t> body;
    pushTag(body, "sfbk");
    body.insert(body.end(), infoList.begin(), infoList.end());
    body.insert(body.end(), sdtaList.begin(), sdtaList.end());
    body.insert(body.end(), pdtaList.begin(), pdtaList.end());

    return wrapChunk("RIFF", body);
}

} // namespace

int main() {
    // 1. Test all registered Instrument plugins
    const char* instIds[] = {"inst.3xosc", "inst.fmsynth", "inst.subsynth", "inst.sampler", "inst.sf2"};
    for (const char* id : instIds) {
        auto inst = PluginRegistry::createInstrument(id);
        check(inst != nullptr, id);
        if (!inst) continue;
        inst->prepare(48000.0, 512);
        inst->noteOn(60, 0.9f);
        std::vector<float> bufL(2048, 0.0f), bufR(2048, 0.0f);
        inst->process(bufL.data(), bufR.data(), 2048);

        double energy = 0.0;
        bool finite = true;
        for (size_t i = 0; i < bufL.size(); ++i) {
            if (!std::isfinite(bufL[i]) || !std::isfinite(bufR[i])) finite = false;
            energy += bufL[i] * bufL[i] + bufR[i] * bufR[i];
        }
        check(finite && energy > 1e-3, (std::string("Instrument audio valid & non-silent: ") + id).c_str());
    }

    // 2. Test all registered FX plugins
    const char* fxIds[] = {"fx.eq5", "fx.reverb", "fx.delay", "fx.compressor", "fx.distortion", "fx.chorus"};
    for (const char* id : fxIds) {
        auto fx = PluginRegistry::createEffect(id);
        check(fx != nullptr, id);
        if (!fx) continue;
        fx->prepare(48000.0, 512);
        fx->setTempoBpm(128.0f);
        std::vector<float> bufL(2048), bufR(2048);
        for (size_t i = 0; i < 2048; ++i) {
            float s = std::sin(static_cast<float>(kTwoPi * 330.0 * i / 48000.0)) * 0.5f;
            bufL[i] = s;
            bufR[i] = s;
        }
        fx->process(bufL.data(), bufR.data(), 2048);
        double energy = 0.0;
        bool finite = true;
        for (size_t i = 0; i < 2048; ++i) {
            if (!std::isfinite(bufL[i]) || !std::isfinite(bufR[i])) finite = false;
            energy += bufL[i] * bufL[i] + bufR[i] * bufR[i];
        }
        check(finite && energy > 1e-3, (std::string("FX processing valid & finite: ") + id).c_str());
    }

    // 3. Test Parametric EQ frequency curve accuracy
    {
        ParametricEqPlugin eq;
        eq.prepare(48000.0, 512);
        eq.setParam(6, 1000.0f); // Band 3 freq = 1000 Hz
        eq.setParam(7, 12.0f);   // Band 3 gain = +12 dB
        const float dbAt1k = eq.getMagnitudeDbAt(1000.0);
        check(dbAt1k > 11.0f && dbAt1k < 13.0f, "Parametric EQ +12dB boost measured accurately at 1kHz");
    }

    // 4. Test WAV loader
    {
        auto wav = buildSyntheticWav();
        AudioSampleBuffer buf;
        const bool ok = WavLoader::loadFromMemory(wav.data(), wav.size(), buf);
        check(ok && buf.sampleRate == 48000 && buf.numFrames() == 2400, "WavLoader parses 16-bit PCM WAV");
    }

    // 5. Test SF2 parser & SoundFont2Plugin
    {
        auto sf2Bytes = buildMinimalSf2();
        SoundFont2Plugin sf2;
        sf2.prepare(48000.0, 512);
        const bool ok = sf2.loadSf2FromMemory(sf2Bytes.data(), sf2Bytes.size());
        auto presets = sf2.getPresetNames();
        check(ok && presets.size() == 1 && presets[0] == "Test Sine Piano", "Sf2Parser parses minimal RIFF/sfbk bank");
        sf2.noteOn(64, 0.9f);
        std::vector<float> l(1024, 0.0f), r(1024, 0.0f);
        sf2.process(l.data(), r.data(), 1024);
        double energy = 0.0;
        for (float v : l) energy += v * v;
        check(energy > 0.1, "SoundFont2Plugin renders polyphonic audio from parsed SF2");
    }

    // 6. Test Full AudioEngine Sequencer + Mixer + Offline WAV Export
    {
        AudioEngine engine;
        engine.prepare(48000.0, 512);
        check(engine.setChannelInstrument(0, 1, "inst.sampler", 1), "Add sampler channel");
        engine.loadBuiltInDrumIntoChannel(0, 0);
        check(engine.setChannelInstrument(1, 2, "inst.3xosc", 2), "Add 3xOsc channel");
        check(engine.addMixerFx(0, 0, "fx.eq5"), "Add Master EQ");
        check(engine.addMixerFx(2, 0, "fx.reverb"), "Add Insert 2 Reverb");

        auto* snap = new SequencerSnapshot();
        snap->activePatternId = 1;
        SeqPatternData pat;
        pat.patternId = 1;
        pat.lengthTicks = kTicksPerBar;
        pat.notes.push_back({0, 60, 0, 24, 0.95f});
        pat.notes.push_back({0, 60, 96, 24, 0.95f});
        pat.notes.push_back({1, 48, 0, 96, 0.85f});
        pat.notes.push_back({1, 55, 192, 96, 0.85f});
        // Add real-time filter cutoff automation sweep on 3xOsc (param 8)
        SeqAutomationLane cutoffSweep;
        cutoffSweep.channelIndex = 1;
        cutoffSweep.targetParam = 8;
        cutoffSweep.stepValues = {400.f, 700.f, 1100.f, 1600.f, 2200.f, 3000.f, 4000.f, 5200.f,
                                  6500.f, 5200.f, 4000.f, 3000.f, 2200.f, 1600.f, 1100.f, 700.f};
        pat.automations.push_back(cutoffSweep);
        snap->patterns.push_back(pat);
        engine.updateSequencerSnapshot(snap);
        engine.setBpm(128.0f);

        const std::string outPath = "test_export_verify.wav";
        const bool exported = engine.exportToWav(outPath, 1, false);
        check(exported, "AudioEngine::exportToWav succeeds with automation");

        float scope[64]{};
        float spec[32]{};
        engine.getScopeAndSpectrum(scope, spec);
        bool scopeFinite = true;
        for (float v : scope) if (!std::isfinite(v)) scopeFinite = false;
        for (float v : spec) if (!std::isfinite(v) || v < 0.0f || v > 1.0f) scopeFinite = false;
        check(scopeFinite, "Live oscilloscope & 32-band FFT spectrum buffers valid");

        FILE* fp = std::fopen(outPath.c_str(), "rb");
        check(fp != nullptr, "Exported WAV file exists on disk");
        if (fp) {
            std::fseek(fp, 0, SEEK_END);
            long sz = std::ftell(fp);
            std::fseek(fp, 0, SEEK_SET);
            std::vector<uint8_t> raw(static_cast<size_t>(std::max<long>(0, sz)));
            if (!raw.empty()) std::fread(raw.data(), 1, raw.size(), fp);
            std::fclose(fp);
            std::remove(outPath.c_str());

            AudioSampleBuffer decoded;
            const bool decodedOk = WavLoader::loadFromMemory(raw.data(), raw.size(), decoded);
            double rms = 0.0;
            for (float s : decoded.left) rms += s * s;
            rms = decoded.numFrames() > 0 ? std::sqrt(rms / decoded.numFrames()) : 0.0;
            check(decodedOk && decoded.sampleRate == 48000 && rms > 0.02, "Exported WAV decodes cleanly with strong musical RMS");
        }
    }

    if (gFailures == 0) {
        std::printf("\nALL NATIVE C++ DSP TESTS PASSED!\n");
        return 0;
    }
    std::fprintf(stderr, "\nTOTAL FAILURES: %d\n", gFailures);
    return 1;
}
