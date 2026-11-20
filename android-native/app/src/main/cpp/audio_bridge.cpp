#include <jni.h>
#include "automix/LinkwitzRileyCrossover.h"
#include "eq/ParametricEq.h"

static automix::SpectralDeckCrossover g_crossover;
static harmonix::audio::ParametricEq g_eq;

extern "C" {

JNIEXPORT void JNICALL
Java_com_nandu_harmonix_playback_HarmonixNativeAudio_initAutoMix(
    JNIEnv* env,
    jobject /* this */,
    jfloat sampleRate) {
    g_crossover.init(sampleRate);
}

JNIEXPORT void JNICALL
Java_com_nandu_harmonix_playback_HarmonixNativeAudio_processAutoMix(
    JNIEnv* env,
    jobject /* this */,
    jfloatArray deckA,
    jfloatArray deckB,
    jfloatArray mixedOut,
    jint numFrames,
    jfloat progress,
    jboolean spectralSweeps) {

    jfloat* a = deckA ? env->GetFloatArrayElements(deckA, nullptr) : nullptr;
    jfloat* b = deckB ? env->GetFloatArrayElements(deckB, nullptr) : nullptr;
    jfloat* out = env->GetFloatArrayElements(mixedOut, nullptr);

    g_crossover.processStereo(a, b, out, numFrames, progress, spectralSweeps);

    if (a) env->ReleaseFloatArrayElements(deckA, a, JNI_ABORT);
    if (b) env->ReleaseFloatArrayElements(deckB, b, JNI_ABORT);
    env->ReleaseFloatArrayElements(mixedOut, out, 0);
}

JNIEXPORT void JNICALL
Java_com_nandu_harmonix_playback_HarmonixNativeAudio_publishEq(
    JNIEnv* env,
    jobject /* this */,
    jboolean enabled,
    jfloat preampDb,
    jintArray types,
    jfloatArray frequencies,
    jfloatArray gains,
    jfloatArray qs,
    jint count) {

    jint* t = env->GetIntArrayElements(types, nullptr);
    jfloat* f = env->GetFloatArrayElements(frequencies, nullptr);
    jfloat* g = env->GetFloatArrayElements(gains, nullptr);
    jfloat* q = env->GetFloatArrayElements(qs, nullptr);

    harmonix::audio::ParametricEq::publish(
        enabled,
        preampDb,
        reinterpret_cast<const int32_t*>(t),
        f,
        g,
        q,
        nullptr,
        static_cast<size_t>(count)
    );

    env->ReleaseIntArrayElements(types, t, JNI_ABORT);
    env->ReleaseFloatArrayElements(frequencies, f, JNI_ABORT);
    env->ReleaseFloatArrayElements(gains, g, JNI_ABORT);
    env->ReleaseFloatArrayElements(qs, q, JNI_ABORT);
}

} // extern "C"
