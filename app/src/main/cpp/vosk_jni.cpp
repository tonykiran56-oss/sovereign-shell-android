#include <jni.h>
#include <android/log.h>
#include <mutex>
#include <sstream>
#include <string>

#if SOVEREIGN_HAS_VOSK
#include "vosk_api.h"
#endif

#define LOG_TAG "SovereignVoskJNI"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)

namespace {
std::mutex g_vosk_mutex;
std::string g_model_path;
#if SOVEREIGN_HAS_VOSK
VoskModel* g_model = nullptr;
VoskRecognizer* g_recognizer = nullptr;
#endif

void cleanup_vosk() {
#if SOVEREIGN_HAS_VOSK
    if (g_recognizer != nullptr) {
        vosk_recognizer_free(g_recognizer);
        g_recognizer = nullptr;
    }
    if (g_model != nullptr) {
        vosk_model_free(g_model);
        g_model = nullptr;
    }
#endif
    g_model_path.clear();
}
} // namespace

extern "C" {

JNIEXPORT jstring JNICALL
Java_com_example_nativebridge_VoskSttEngine_nativeGetCapabilities(
        JNIEnv* env,
        jobject /* thiz */) {
    std::lock_guard<std::mutex> lock(g_vosk_mutex);
    std::ostringstream oss;
    oss << "{";
    oss << "\"jniLoaded\":true,";
    oss << "\"voskLinked\":" << (SOVEREIGN_HAS_VOSK ? "true" : "false") << ",";
    oss << "\"modelLoaded\":" << (!g_model_path.empty() ? "true" : "false") << ",";
    oss << "\"loadedModelPath\":\"" << g_model_path << "\"";
    oss << "}";
    return env->NewStringUTF(oss.str().c_str());
}

JNIEXPORT jboolean JNICALL
Java_com_example_nativebridge_VoskSttEngine_nativeLoadModel(
        JNIEnv* env,
        jobject /* thiz */,
        jstring jModelDir,
        jfloat sampleRate) {
    const char* rawPath = env->GetStringUTFChars(jModelDir, nullptr);
    std::string dir = rawPath ? rawPath : "";
    if (rawPath) env->ReleaseStringUTFChars(jModelDir, rawPath);

    std::lock_guard<std::mutex> lock(g_vosk_mutex);
    cleanup_vosk();
#if SOVEREIGN_HAS_VOSK
    vosk_set_log_level(-1);
    g_model = vosk_model_new(dir.c_str());
    if (g_model == nullptr) {
        LOGE("vosk_model_new failed for %s", dir.c_str());
        return JNI_FALSE;
    }
    g_recognizer = vosk_recognizer_new(g_model, sampleRate > 8000.0f ? sampleRate : 16000.0f);
    if (g_recognizer == nullptr) {
        LOGE("vosk_recognizer_new failed");
        cleanup_vosk();
        return JNI_FALSE;
    }
    g_model_path = dir;
    LOGI("Loaded Vosk STT model: %s", dir.c_str());
    return JNI_TRUE;
#else
    (void)sampleRate;
    g_model_path = dir;
    LOGI("Vosk native library not linked yet; path recorded: %s", dir.c_str());
    return JNI_FALSE;
#endif
}

JNIEXPORT jstring JNICALL
Java_com_example_nativebridge_VoskSttEngine_nativeAcceptWaveform(
        JNIEnv* env,
        jobject /* thiz */,
        jshortArray jPcm,
        jint length) {
    std::lock_guard<std::mutex> lock(g_vosk_mutex);
#if SOVEREIGN_HAS_VOSK
    if (g_recognizer == nullptr || jPcm == nullptr || length <= 0) {
        return env->NewStringUTF("");
    }
    jshort* pcm = env->GetShortArrayElements(jPcm, nullptr);
    if (!pcm) return env->NewStringUTF("");
    int isFinal = vosk_recognizer_accept_waveform_s(g_recognizer, pcm, length);
    env->ReleaseShortArrayElements(jPcm, pcm, JNI_ABORT);
    const char* json = isFinal
            ? vosk_recognizer_result(g_recognizer)
            : vosk_recognizer_partial_result(g_recognizer);
    return env->NewStringUTF(json ? json : "");
#else
    (void)jPcm;
    (void)length;
    return env->NewStringUTF("");
#endif
}

JNIEXPORT jstring JNICALL
Java_com_example_nativebridge_VoskSttEngine_nativeFinalResult(
        JNIEnv* env,
        jobject /* thiz */) {
    std::lock_guard<std::mutex> lock(g_vosk_mutex);
#if SOVEREIGN_HAS_VOSK
    if (g_recognizer == nullptr) return env->NewStringUTF("");
    const char* json = vosk_recognizer_final_result(g_recognizer);
    return env->NewStringUTF(json ? json : "");
#else
    return env->NewStringUTF("");
#endif
}

JNIEXPORT void JNICALL
Java_com_example_nativebridge_VoskSttEngine_nativeUnload(
        JNIEnv* /* env */,
        jobject /* thiz */) {
    std::lock_guard<std::mutex> lock(g_vosk_mutex);
    cleanup_vosk();
}

} // extern "C"
