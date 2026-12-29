#include "OboeAudioEngine.h"

#include <algorithm>
#include <jni.h>
#include <memory>

namespace {
std::unique_ptr<papibeats::OboeAudioEngine> gEngine;

papibeats::OboeAudioEngine& ensureEngine() noexcept {
    if (!gEngine) {
        gEngine = std::make_unique<papibeats::OboeAudioEngine>();
    }
    return *gEngine;
}
} // namespace

extern "C" {

JNIEXPORT jboolean JNICALL
Java_com_genesis_papibeats_audio_NativeAudioEngine_nativeStartEngine(
    JNIEnv* /*env*/, jobject /*thiz*/
) {
    return ensureEngine().start() ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT void JNICALL
Java_com_genesis_papibeats_audio_NativeAudioEngine_nativeStopEngine(
    JNIEnv* /*env*/, jobject /*thiz*/
) {
    if (gEngine) {
        gEngine->stop();
    }
}

JNIEXPORT void JNICALL
Java_com_genesis_papibeats_audio_NativeAudioEngine_nativeSetPlaying(
    JNIEnv* /*env*/, jobject /*thiz*/, jboolean playing
) {
    ensureEngine().setPlaying(playing == JNI_TRUE);
}

JNIEXPORT void JNICALL
Java_com_genesis_papibeats_audio_NativeAudioEngine_nativeSetTestSynthEnabled(
    JNIEnv* /*env*/, jobject /*thiz*/, jboolean enabled
) {
    ensureEngine().setTestSynthEnabled(enabled == JNI_TRUE);
}

JNIEXPORT void JNICALL
Java_com_genesis_papibeats_audio_NativeAudioEngine_nativeClearBuffer(
    JNIEnv* /*env*/, jobject /*thiz*/
) {
    ensureEngine().clearBuffer();
}

JNIEXPORT jint JNICALL
Java_com_genesis_papibeats_audio_NativeAudioEngine_nativePushPcmFloat(
    JNIEnv* env, jobject /*thiz*/, jfloatArray pcmArray, jint sampleCount
) {
    if (pcmArray == nullptr || sampleCount <= 0) return 0;
    const jsize arrLen = env->GetArrayLength(pcmArray);
    const jint safeCount = std::min(sampleCount, static_cast<jint>(arrLen));
    if (safeCount <= 0) return 0;

    jfloat* data = env->GetFloatArrayElements(pcmArray, nullptr);
    if (data == nullptr) return 0;

    const jint written = ensureEngine().pushPcmFloat(data, safeCount);
    env->ReleaseFloatArrayElements(pcmArray, data, JNI_ABORT);
    return written;
}

JNIEXPORT jfloat JNICALL
Java_com_genesis_papibeats_audio_NativeAudioEngine_nativeGetBufferFillRatio(
    JNIEnv* /*env*/, jobject /*thiz*/
) {
    return ensureEngine().getBufferFillRatio();
}

JNIEXPORT jint JNICALL
Java_com_genesis_papibeats_audio_NativeAudioEngine_nativeGetSampleRate(
    JNIEnv* /*env*/, jobject /*thiz*/
) {
    return ensureEngine().getSampleRate();
}

JNIEXPORT void JNICALL
Java_com_genesis_papibeats_audio_NativeAudioEngine_nativeSetSphereParams(
    JNIEnv* /*env*/,
    jobject /*thiz*/,
    jfloat xNorm,
    jfloat yNorm,
    jfloat maxBoostDb,
    jboolean autoGainEnabled
) {
    ensureEngine().dsp().setSphereParams(
        xNorm,
        yNorm,
        maxBoostDb,
        autoGainEnabled == JNI_TRUE
    );
}

JNIEXPORT void JNICALL
Java_com_genesis_papibeats_audio_NativeAudioEngine_nativeSetAutoEqProfile(
    JNIEnv* env,
    jobject /*thiz*/,
    jfloat preampDb,
    jintArray types,
    jfloatArray freqs,
    jfloatArray gains,
    jfloatArray qs
) {
    papibeats::AutoEqProfileBank bank{};
    bank.preampDb = preampDb;

    if (types != nullptr && freqs != nullptr && gains != nullptr && qs != nullptr) {
        const jsize nTypes = env->GetArrayLength(types);
        const jsize nFreqs = env->GetArrayLength(freqs);
        const jsize nGains = env->GetArrayLength(gains);
        const jsize nQs = env->GetArrayLength(qs);
        const int32_t count = std::min({
            static_cast<int32_t>(nTypes),
            static_cast<int32_t>(nFreqs),
            static_cast<int32_t>(nGains),
            static_cast<int32_t>(nQs),
            papibeats::kMaxAutoEqBands
        });

        jint* tPtr = env->GetIntArrayElements(types, nullptr);
        jfloat* fPtr = env->GetFloatArrayElements(freqs, nullptr);
        jfloat* gPtr = env->GetFloatArrayElements(gains, nullptr);
        jfloat* qPtr = env->GetFloatArrayElements(qs, nullptr);

        if (tPtr && fPtr && gPtr && qPtr) {
            bank.numBands = count;
            for (int32_t i = 0; i < count; ++i) {
                bank.bands[i].type = static_cast<papibeats::FilterType>(tPtr[i]);
                bank.bands[i].freqHz = fPtr[i];
                bank.bands[i].gainDb = gPtr[i];
                bank.bands[i].q = qPtr[i];
            }
        }

        if (tPtr) env->ReleaseIntArrayElements(types, tPtr, JNI_ABORT);
        if (fPtr) env->ReleaseFloatArrayElements(freqs, fPtr, JNI_ABORT);
        if (gPtr) env->ReleaseFloatArrayElements(gains, gPtr, JNI_ABORT);
        if (qPtr) env->ReleaseFloatArrayElements(qs, qPtr, JNI_ABORT);
    }

    ensureEngine().dsp().setAutoEqProfile(bank);
}

JNIEXPORT void JNICALL
Java_com_genesis_papibeats_audio_NativeAudioEngine_nativeSetSpeakerSimulation(
    JNIEnv* /*env*/,
    jobject /*thiz*/,
    jboolean enabled,
    jfloat hpfHz,
    jfloat harmonicMix
) {
    ensureEngine().dsp().setSpeakerSimulation(enabled == JNI_TRUE, hpfHz, harmonicMix);
}

JNIEXPORT jfloatArray JNICALL
Java_com_genesis_papibeats_audio_NativeAudioEngine_nativeGetTelemetry(
    JNIEnv* env, jobject /*thiz*/
) {
    const auto t = ensureEngine().getTelemetry();
    const jfloat values[14] = {
        static_cast<jfloat>(t.sampleRate),
        static_cast<jfloat>(t.framesPerBurst),
        t.latencyMs,
        t.isExclusive ? 1.0f : 0.0f,
        t.isAAudio ? 1.0f : 0.0f,
        static_cast<jfloat>(t.xrunCount),
        t.ringFillRatio,
        t.dsp.peakL,
        t.dsp.peakR,
        t.dsp.gainReductionDb,
        t.dsp.autoGainDb,
        t.dsp.sphereLowDb,
        t.dsp.sphereHighDb,
        t.dsp.stereoWidth
    };

    jfloatArray out = env->NewFloatArray(14);
    if (out != nullptr) {
        env->SetFloatArrayRegion(out, 0, 14, values);
    }
    return out;
}

} // extern "C"
