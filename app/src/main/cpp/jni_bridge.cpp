#include <jni.h>
#include "engine/AudioEngine.h"

#include <cstring>
#include <string>
#include <vector>

using namespace pocketfl;

namespace {

AudioEngine* fromHandle(jlong handle) {
    return reinterpret_cast<AudioEngine*>(handle);
}

std::string jstringToStd(JNIEnv* env, jstring js) {
    if (!js) return {};
    const char* utf = env->GetStringUTFChars(js, nullptr);
    std::string out(utf ? utf : "");
    if (utf) env->ReleaseStringUTFChars(js, utf);
    return out;
}

} // namespace

extern "C" {

JNIEXPORT jlong JNICALL
Java_com_pocketfl_daw_audio_NativeAudioBridge_nativeCreate(JNIEnv*, jobject) {
    auto* engine = new AudioEngine();
    return reinterpret_cast<jlong>(engine);
}

JNIEXPORT void JNICALL
Java_com_pocketfl_daw_audio_NativeAudioBridge_nativeDestroy(JNIEnv*, jobject, jlong handle) {
    auto* engine = fromHandle(handle);
    delete engine;
}

JNIEXPORT jboolean JNICALL
Java_com_pocketfl_daw_audio_NativeAudioBridge_nativeStart(JNIEnv*, jobject, jlong handle) {
    auto* engine = fromHandle(handle);
    return engine && engine->start() ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT void JNICALL
Java_com_pocketfl_daw_audio_NativeAudioBridge_nativeStop(JNIEnv*, jobject, jlong handle) {
    if (auto* engine = fromHandle(handle)) engine->stop();
}

JNIEXPORT void JNICALL
Java_com_pocketfl_daw_audio_NativeAudioBridge_nativeSetPlaying(JNIEnv*, jobject, jlong handle, jboolean playing) {
    if (auto* engine = fromHandle(handle)) engine->setPlaying(playing == JNI_TRUE);
}

JNIEXPORT void JNICALL
Java_com_pocketfl_daw_audio_NativeAudioBridge_nativeSetSongMode(JNIEnv*, jobject, jlong handle, jboolean songMode) {
    if (auto* engine = fromHandle(handle)) engine->setSongMode(songMode == JNI_TRUE);
}

JNIEXPORT void JNICALL
Java_com_pocketfl_daw_audio_NativeAudioBridge_nativeSetBpm(JNIEnv*, jobject, jlong handle, jfloat bpm) {
    if (auto* engine = fromHandle(handle)) engine->setBpm(bpm);
}

JNIEXPORT void JNICALL
Java_com_pocketfl_daw_audio_NativeAudioBridge_nativeSetSwing(JNIEnv*, jobject, jlong handle, jfloat swing) {
    if (auto* engine = fromHandle(handle)) engine->setSwing(swing);
}

JNIEXPORT void JNICALL
Java_com_pocketfl_daw_audio_NativeAudioBridge_nativeSetMetronome(JNIEnv*, jobject, jlong handle, jboolean enabled) {
    if (auto* engine = fromHandle(handle)) engine->setMetronome(enabled == JNI_TRUE);
}

JNIEXPORT void JNICALL
Java_com_pocketfl_daw_audio_NativeAudioBridge_nativeSeekTick(JNIEnv*, jobject, jlong handle, jdouble tick) {
    if (auto* engine = fromHandle(handle)) engine->seekTick(tick);
}

JNIEXPORT void JNICALL
Java_com_pocketfl_daw_audio_NativeAudioBridge_nativePreviewNoteOn(
    JNIEnv*, jobject, jlong handle, jint channelIndex, jint midiNote, jfloat velocity
) {
    if (auto* engine = fromHandle(handle)) engine->previewNoteOn(channelIndex, midiNote, velocity);
}

JNIEXPORT void JNICALL
Java_com_pocketfl_daw_audio_NativeAudioBridge_nativePreviewNoteOff(
    JNIEnv*, jobject, jlong handle, jint channelIndex, jint midiNote
) {
    if (auto* engine = fromHandle(handle)) engine->previewNoteOff(channelIndex, midiNote);
}

JNIEXPORT void JNICALL
Java_com_pocketfl_daw_audio_NativeAudioBridge_nativeAllNotesOff(JNIEnv*, jobject, jlong handle) {
    if (auto* engine = fromHandle(handle)) engine->allNotesOff();
}

JNIEXPORT void JNICALL
Java_com_pocketfl_daw_audio_NativeAudioBridge_nativeClearChannels(JNIEnv*, jobject, jlong handle) {
    if (auto* engine = fromHandle(handle)) engine->clearChannels();
}

JNIEXPORT jboolean JNICALL
Java_com_pocketfl_daw_audio_NativeAudioBridge_nativeSetChannelInstrument(
    JNIEnv* env, jobject, jlong handle, jint channelIndex, jint channelId, jstring pluginId, jint mixerTrack
) {
    auto* engine = fromHandle(handle);
    if (!engine) return JNI_FALSE;
    return engine->setChannelInstrument(channelIndex, channelId, jstringToStd(env, pluginId), mixerTrack) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT void JNICALL
Java_com_pocketfl_daw_audio_NativeAudioBridge_nativeRemoveChannel(JNIEnv*, jobject, jlong handle, jint channelIndex) {
    if (auto* engine = fromHandle(handle)) engine->removeChannel(channelIndex);
}

JNIEXPORT void JNICALL
Java_com_pocketfl_daw_audio_NativeAudioBridge_nativeSetChannelMixerTrack(
    JNIEnv*, jobject, jlong handle, jint channelIndex, jint mixerTrack
) {
    if (auto* engine = fromHandle(handle)) engine->setChannelMixerTrack(channelIndex, mixerTrack);
}

JNIEXPORT void JNICALL
Java_com_pocketfl_daw_audio_NativeAudioBridge_nativeSetChannelMix(
    JNIEnv*, jobject, jlong handle, jint channelIndex, jfloat volume, jfloat pan, jboolean muted, jboolean solo
) {
    if (auto* engine = fromHandle(handle)) {
        engine->setChannelMix(channelIndex, volume, pan, muted == JNI_TRUE, solo == JNI_TRUE);
    }
}

JNIEXPORT void JNICALL
Java_com_pocketfl_daw_audio_NativeAudioBridge_nativeSetChannelParam(
    JNIEnv*, jobject, jlong handle, jint channelIndex, jint paramId, jfloat value
) {
    if (auto* engine = fromHandle(handle)) engine->setChannelPluginParam(channelIndex, paramId, value);
}

JNIEXPORT jboolean JNICALL
Java_com_pocketfl_daw_audio_NativeAudioBridge_nativeLoadWavIntoChannel(
    JNIEnv* env, jobject, jlong handle, jint channelIndex, jbyteArray wavBytes
) {
    auto* engine = fromHandle(handle);
    if (!engine || !wavBytes) return JNI_FALSE;
    const jsize len = env->GetArrayLength(wavBytes);
    if (len <= 0) return JNI_FALSE;
    jbyte* ptr = env->GetByteArrayElements(wavBytes, nullptr);
    if (!ptr) return JNI_FALSE;
    const bool ok = engine->loadWavIntoChannel(channelIndex, reinterpret_cast<const uint8_t*>(ptr), static_cast<size_t>(len));
    env->ReleaseByteArrayElements(wavBytes, ptr, JNI_ABORT);
    return ok ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jboolean JNICALL
Java_com_pocketfl_daw_audio_NativeAudioBridge_nativeLoadBuiltInDrum(
    JNIEnv*, jobject, jlong handle, jint channelIndex, jint drumPresetIndex
) {
    auto* engine = fromHandle(handle);
    return engine && engine->loadBuiltInDrumIntoChannel(channelIndex, drumPresetIndex) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jobjectArray JNICALL
Java_com_pocketfl_daw_audio_NativeAudioBridge_nativeLoadSf2IntoChannel(
    JNIEnv* env, jobject, jlong handle, jint channelIndex, jbyteArray sf2Bytes
) {
    auto* engine = fromHandle(handle);
    if (!engine || !sf2Bytes) return nullptr;
    const jsize len = env->GetArrayLength(sf2Bytes);
    if (len <= 0) return nullptr;
    jbyte* ptr = env->GetByteArrayElements(sf2Bytes, nullptr);
    if (!ptr) return nullptr;
    std::vector<std::string> presets;
    const bool ok = engine->loadSf2IntoChannel(channelIndex, reinterpret_cast<const uint8_t*>(ptr), static_cast<size_t>(len), presets);
    env->ReleaseByteArrayElements(sf2Bytes, ptr, JNI_ABORT);
    if (!ok) return nullptr;

    jclass stringClass = env->FindClass("java/lang/String");
    jobjectArray result = env->NewObjectArray(static_cast<jsize>(presets.size()), stringClass, nullptr);
    for (size_t i = 0; i < presets.size(); ++i) {
        jstring s = env->NewStringUTF(presets[i].c_str());
        env->SetObjectArrayElement(result, static_cast<jsize>(i), s);
        env->DeleteLocalRef(s);
    }
    return result;
}

JNIEXPORT void JNICALL
Java_com_pocketfl_daw_audio_NativeAudioBridge_nativeSetSf2Preset(
    JNIEnv*, jobject, jlong handle, jint channelIndex, jint presetIndex
) {
    if (auto* engine = fromHandle(handle)) engine->setChannelSf2Preset(channelIndex, presetIndex);
}

JNIEXPORT jfloatArray JNICALL
Java_com_pocketfl_daw_audio_NativeAudioBridge_nativeGetChannelWaveform(
    JNIEnv* env, jobject, jlong handle, jint channelIndex, jint numPoints
) {
    auto* engine = fromHandle(handle);
    std::vector<float> peaks = engine ? engine->getChannelWaveformPreview(channelIndex, numPoints) : std::vector<float>{};
    jfloatArray arr = env->NewFloatArray(static_cast<jsize>(peaks.size()));
    if (!peaks.empty()) {
        env->SetFloatArrayRegion(arr, 0, static_cast<jsize>(peaks.size()), peaks.data());
    }
    return arr;
}

JNIEXPORT void JNICALL
Java_com_pocketfl_daw_audio_NativeAudioBridge_nativeSetMixerTrackMix(
    JNIEnv*, jobject, jlong handle, jint trackIndex, jfloat volume, jfloat pan, jfloat stereoWidth, jboolean muted, jboolean solo
) {
    if (auto* engine = fromHandle(handle)) {
        engine->setMixerTrackMix(trackIndex, volume, pan, stereoWidth, muted == JNI_TRUE, solo == JNI_TRUE);
    }
}

JNIEXPORT jboolean JNICALL
Java_com_pocketfl_daw_audio_NativeAudioBridge_nativeAddMixerFx(
    JNIEnv* env, jobject, jlong handle, jint trackIndex, jint slotIndex, jstring pluginId
) {
    auto* engine = fromHandle(handle);
    if (!engine) return JNI_FALSE;
    return engine->addMixerFx(trackIndex, slotIndex, jstringToStd(env, pluginId)) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT void JNICALL
Java_com_pocketfl_daw_audio_NativeAudioBridge_nativeRemoveMixerFx(
    JNIEnv*, jobject, jlong handle, jint trackIndex, jint slotIndex
) {
    if (auto* engine = fromHandle(handle)) engine->removeMixerFx(trackIndex, slotIndex);
}

JNIEXPORT void JNICALL
Java_com_pocketfl_daw_audio_NativeAudioBridge_nativeMoveMixerFx(
    JNIEnv*, jobject, jlong handle, jint trackIndex, jint fromSlot, jint toSlot
) {
    if (auto* engine = fromHandle(handle)) engine->moveMixerFx(trackIndex, fromSlot, toSlot);
}

JNIEXPORT void JNICALL
Java_com_pocketfl_daw_audio_NativeAudioBridge_nativeSetMixerFxBypass(
    JNIEnv*, jobject, jlong handle, jint trackIndex, jint slotIndex, jboolean bypassed
) {
    if (auto* engine = fromHandle(handle)) engine->setMixerFxBypass(trackIndex, slotIndex, bypassed == JNI_TRUE);
}

JNIEXPORT void JNICALL
Java_com_pocketfl_daw_audio_NativeAudioBridge_nativeSetMixerFxParam(
    JNIEnv*, jobject, jlong handle, jint trackIndex, jint slotIndex, jint paramId, jfloat value
) {
    if (auto* engine = fromHandle(handle)) engine->setMixerFxParam(trackIndex, slotIndex, paramId, value);
}

JNIEXPORT jfloatArray JNICALL
Java_com_pocketfl_daw_audio_NativeAudioBridge_nativeGetEqCurve(
    JNIEnv* env, jobject, jlong handle, jint trackIndex, jint slotIndex, jint numPoints
) {
    auto* engine = fromHandle(handle);
    std::vector<float> curve = engine ? engine->getEqCurve(trackIndex, slotIndex, numPoints) : std::vector<float>{};
    jfloatArray arr = env->NewFloatArray(static_cast<jsize>(curve.size()));
    if (!curve.empty()) {
        env->SetFloatArrayRegion(arr, 0, static_cast<jsize>(curve.size()), curve.data());
    }
    return arr;
}

JNIEXPORT void JNICALL
Java_com_pocketfl_daw_audio_NativeAudioBridge_nativeUpdateSequencer(
    JNIEnv* env,
    jobject,
    jlong handle,
    jint activePatternId,
    jint songLengthTicks,
    jintArray patternIds,
    jintArray patternLengths,
    jintArray notePatternIds,
    jintArray noteChannels,
    jintArray notePitches,
    jintArray noteStarts,
    jintArray noteDurations,
    jfloatArray noteVelocities,
    jintArray clipPatternIds,
    jintArray clipStarts,
    jintArray clipLengths,
    jintArray autoPatternIds,
    jintArray autoChannels,
    jintArray autoParamIds,
    jintArray autoStepCounts,
    jfloatArray autoValuesFlat
) {
    auto* engine = fromHandle(handle);
    if (!engine) return;

    auto* snap = new SequencerSnapshot();
    snap->activePatternId = activePatternId;
    snap->songLengthTicks = songLengthTicks;

    const jsize numPats = patternIds ? env->GetArrayLength(patternIds) : 0;
    if (numPats > 0 && patternLengths) {
        jint* pIds = env->GetIntArrayElements(patternIds, nullptr);
        jint* pLens = env->GetIntArrayElements(patternLengths, nullptr);
        snap->patterns.reserve(static_cast<size_t>(numPats));
        for (jsize i = 0; i < numPats; ++i) {
            SeqPatternData pd;
            pd.patternId = pIds[i];
            pd.lengthTicks = pLens[i];
            snap->patterns.push_back(std::move(pd));
        }
        env->ReleaseIntArrayElements(patternIds, pIds, JNI_ABORT);
        env->ReleaseIntArrayElements(patternLengths, pLens, JNI_ABORT);
    }

    const jsize numNotes = notePatternIds ? env->GetArrayLength(notePatternIds) : 0;
    if (numNotes > 0 && noteChannels && notePitches && noteStarts && noteDurations && noteVelocities) {
        jint* nPat = env->GetIntArrayElements(notePatternIds, nullptr);
        jint* nCh = env->GetIntArrayElements(noteChannels, nullptr);
        jint* nPitch = env->GetIntArrayElements(notePitches, nullptr);
        jint* nStart = env->GetIntArrayElements(noteStarts, nullptr);
        jint* nDur = env->GetIntArrayElements(noteDurations, nullptr);
        jfloat* nVel = env->GetFloatArrayElements(noteVelocities, nullptr);

        for (jsize i = 0; i < numNotes; ++i) {
            for (auto& pat : snap->patterns) {
                if (pat.patternId == nPat[i]) {
                    pat.notes.push_back({nCh[i], nPitch[i], nStart[i], nDur[i], nVel[i]});
                    break;
                }
            }
        }

        env->ReleaseIntArrayElements(notePatternIds, nPat, JNI_ABORT);
        env->ReleaseIntArrayElements(noteChannels, nCh, JNI_ABORT);
        env->ReleaseIntArrayElements(notePitches, nPitch, JNI_ABORT);
        env->ReleaseIntArrayElements(noteStarts, nStart, JNI_ABORT);
        env->ReleaseIntArrayElements(noteDurations, nDur, JNI_ABORT);
        env->ReleaseFloatArrayElements(noteVelocities, nVel, JNI_ABORT);
    }

    const jsize numClips = clipPatternIds ? env->GetArrayLength(clipPatternIds) : 0;
    if (numClips > 0 && clipStarts && clipLengths) {
        jint* cPat = env->GetIntArrayElements(clipPatternIds, nullptr);
        jint* cStart = env->GetIntArrayElements(clipStarts, nullptr);
        jint* cLen = env->GetIntArrayElements(clipLengths, nullptr);
        snap->clips.reserve(static_cast<size_t>(numClips));
        for (jsize i = 0; i < numClips; ++i) {
            snap->clips.push_back({cPat[i], cStart[i], cLen[i]});
        }
        env->ReleaseIntArrayElements(clipPatternIds, cPat, JNI_ABORT);
        env->ReleaseIntArrayElements(clipStarts, cStart, JNI_ABORT);
        env->ReleaseIntArrayElements(clipLengths, cLen, JNI_ABORT);
    }

    const jsize numAutos = autoPatternIds ? env->GetArrayLength(autoPatternIds) : 0;
    if (numAutos > 0 && autoChannels && autoParamIds && autoStepCounts && autoValuesFlat) {
        jint* aPat = env->GetIntArrayElements(autoPatternIds, nullptr);
        jint* aCh = env->GetIntArrayElements(autoChannels, nullptr);
        jint* aParam = env->GetIntArrayElements(autoParamIds, nullptr);
        jint* aCounts = env->GetIntArrayElements(autoStepCounts, nullptr);
        jfloat* aVals = env->GetFloatArrayElements(autoValuesFlat, nullptr);
        const jsize totalVals = env->GetArrayLength(autoValuesFlat);

        jsize cursor = 0;
        for (jsize i = 0; i < numAutos; ++i) {
            const jint count = aCounts[i];
            if (count <= 0 || cursor + count > totalVals) break;
            SeqAutomationLane lane;
            lane.channelIndex = aCh[i];
            lane.targetParam = aParam[i];
            lane.stepValues.assign(aVals + cursor, aVals + cursor + count);
            cursor += count;
            for (auto& pat : snap->patterns) {
                if (pat.patternId == aPat[i]) {
                    pat.automations.push_back(std::move(lane));
                    break;
                }
            }
        }

        env->ReleaseIntArrayElements(autoPatternIds, aPat, JNI_ABORT);
        env->ReleaseIntArrayElements(autoChannels, aCh, JNI_ABORT);
        env->ReleaseIntArrayElements(autoParamIds, aParam, JNI_ABORT);
        env->ReleaseIntArrayElements(autoStepCounts, aCounts, JNI_ABORT);
        env->ReleaseFloatArrayElements(autoValuesFlat, aVals, JNI_ABORT);
    }

    engine->updateSequencerSnapshot(snap);
}

JNIEXPORT void JNICALL
Java_com_pocketfl_daw_audio_NativeAudioBridge_nativeGetScopeAndSpectrum(
    JNIEnv* env, jobject, jlong handle, jfloatArray outScope64, jfloatArray outSpectrum32
) {
    auto* engine = fromHandle(handle);
    if (!engine) return;
    float scope[64]{};
    float spec[32]{};
    engine->getScopeAndSpectrum(scope, spec);
    if (outScope64 && env->GetArrayLength(outScope64) >= 64) {
        env->SetFloatArrayRegion(outScope64, 0, 64, scope);
    }
    if (outSpectrum32 && env->GetArrayLength(outSpectrum32) >= 32) {
        env->SetFloatArrayRegion(outSpectrum32, 0, 32, spec);
    }
}

JNIEXPORT void JNICALL
Java_com_pocketfl_daw_audio_NativeAudioBridge_nativePollTelemetry(
    JNIEnv* env, jobject, jlong handle, jfloatArray outBuffer
) {
    auto* engine = fromHandle(handle);
    if (!engine || !outBuffer || env->GetArrayLength(outBuffer) < 36) return;
    const TelemetrySnapshot t = engine->getTelemetry();
    float buf[36];
    buf[0] = static_cast<float>(t.playheadTick);
    buf[1] = t.cpuLoadPercent;
    for (int i = 0; i < kNumMixerTracks; ++i) {
        buf[2 + i] = t.peakL[i];
        buf[19 + i] = t.peakR[i];
    }
    env->SetFloatArrayRegion(outBuffer, 0, 36, buf);
}

JNIEXPORT jboolean JNICALL
Java_com_pocketfl_daw_audio_NativeAudioBridge_nativeExportWav(
    JNIEnv* env, jobject, jlong handle, jstring outputPath, jint numBars, jboolean songMode
) {
    auto* engine = fromHandle(handle);
    if (!engine) return JNI_FALSE;
    const bool ok = engine->exportToWav(jstringToStd(env, outputPath), numBars, songMode == JNI_TRUE);
    return ok ? JNI_TRUE : JNI_FALSE;
}

} // extern "C"
