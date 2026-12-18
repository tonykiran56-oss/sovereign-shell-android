#include <jni.h>
#include <android/log.h>
#include <algorithm>
#include <array>
#include <cmath>
#include <cstdint>
#include <memory>
#include <mutex>
#include <sstream>
#include <string>
#include <vector>

#if SOVEREIGN_HAS_PIPER_ONNX
#include "onnxruntime_cxx_api.h"
#endif

#define LOG_TAG "SovereignPiperJNI"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)

namespace {
std::mutex g_piper_mutex;
std::string g_loaded_voice_path;
int g_sample_rate = 22050;

#if SOVEREIGN_HAS_PIPER_ONNX
std::unique_ptr<Ort::Env> g_ort_env;
std::unique_ptr<Ort::Session> g_ort_session;
bool g_has_speaker_id = false;
#endif
} // namespace

extern "C" {

JNIEXPORT jstring JNICALL
Java_com_example_nativebridge_PiperTtsEngine_nativeGetPiperCapabilities(
        JNIEnv* env,
        jobject /* thiz */) {
    std::lock_guard<std::mutex> lock(g_piper_mutex);
    std::ostringstream oss;
    oss << "{";
    oss << "\"jniLoaded\":true,";
    oss << "\"onnxLinked\":" << (SOVEREIGN_HAS_PIPER_ONNX ? "true" : "false") << ",";
    oss << "\"voiceLoaded\":" << (!g_loaded_voice_path.empty() ? "true" : "false") << ",";
    oss << "\"loadedVoicePath\":\"" << g_loaded_voice_path << "\",";
    oss << "\"sampleRate\":" << g_sample_rate;
    oss << "}";
    return env->NewStringUTF(oss.str().c_str());
}

JNIEXPORT jboolean JNICALL
Java_com_example_nativebridge_PiperTtsEngine_nativeLoadVoice(
        JNIEnv* env,
        jobject /* thiz */,
        jstring jOnnxPath,
        jint sampleRate) {
    const char* rawPath = env->GetStringUTFChars(jOnnxPath, nullptr);
    std::string onnxPath = rawPath ? rawPath : "";
    if (rawPath) env->ReleaseStringUTFChars(jOnnxPath, rawPath);

    std::lock_guard<std::mutex> lock(g_piper_mutex);
    g_sample_rate = sampleRate > 8000 ? sampleRate : 22050;

#if SOVEREIGN_HAS_PIPER_ONNX
    try {
        if (!g_ort_env) {
            g_ort_env = std::make_unique<Ort::Env>(ORT_LOGGING_LEVEL_WARNING, "SovereignPiper");
        }
        Ort::SessionOptions opts;
        opts.SetIntraOpNumThreads(2);
        opts.SetGraphOptimizationLevel(GraphOptimizationLevel::ORT_ENABLE_ALL);

        g_ort_session = std::make_unique<Ort::Session>(*g_ort_env, onnxPath.c_str(), opts);
        g_has_speaker_id = false;
        Ort::AllocatorWithDefaultOptions allocator;
        const size_t numInputs = g_ort_session->GetInputCount();
        for (size_t i = 0; i < numInputs; ++i) {
            auto name = g_ort_session->GetInputNameAllocated(i, allocator);
            if (name && std::string(name.get()) == "sid") {
                g_has_speaker_id = true;
            }
        }
        g_loaded_voice_path = onnxPath;
        LOGI("Loaded Piper ONNX voice %s (sr=%d, multiSpeaker=%d)",
             onnxPath.c_str(), g_sample_rate, g_has_speaker_id ? 1 : 0);
        return JNI_TRUE;
    } catch (const std::exception& e) {
        LOGE("Failed to load Piper ONNX voice: %s", e.what());
        g_ort_session.reset();
        g_loaded_voice_path.clear();
        return JNI_FALSE;
    }
#else
    g_loaded_voice_path = onnxPath;
    LOGI("Piper ONNX runtime not compiled in; voice path staged: %s", onnxPath.c_str());
    return JNI_TRUE;
#endif
}

JNIEXPORT void JNICALL
Java_com_example_nativebridge_PiperTtsEngine_nativeUnloadVoice(
        JNIEnv* /* env */,
        jobject /* thiz */) {
    std::lock_guard<std::mutex> lock(g_piper_mutex);
#if SOVEREIGN_HAS_PIPER_ONNX
    g_ort_session.reset();
#endif
    g_loaded_voice_path.clear();
}

JNIEXPORT jshortArray JNICALL
Java_com_example_nativebridge_PiperTtsEngine_nativeSynthesizePcm(
        JNIEnv* env,
        jobject /* thiz */,
        jlongArray jPhonemeIds,
        jfloat lengthScale,
        jfloat noiseScale,
        jfloat noiseW,
        jlong speakerId) {
    jsize len = env->GetArrayLength(jPhonemeIds);
    if (len <= 0) {
        return env->NewShortArray(0);
    }

    std::vector<int64_t> phonemeIds(static_cast<size_t>(len));
    env->GetLongArrayRegion(jPhonemeIds, 0, len, reinterpret_cast<jlong*>(phonemeIds.data()));

    std::lock_guard<std::mutex> lock(g_piper_mutex);

#if SOVEREIGN_HAS_PIPER_ONNX
    if (!g_ort_session) {
        return env->NewShortArray(0);
    }
    try {
        Ort::MemoryInfo memInfo = Ort::MemoryInfo::CreateCpu(OrtArenaAllocator, OrtMemTypeDefault);

        std::array<int64_t, 2> inputShape{1, static_cast<int64_t>(phonemeIds.size())};
        std::array<int64_t, 1> lenShape{1};
        std::array<int64_t, 1> scalesShape{3};

        int64_t inputLengthsVal = static_cast<int64_t>(phonemeIds.size());
        std::array<float, 3> scalesVal{noiseScale, lengthScale, noiseW};

        std::vector<const char*> inputNames{"input", "input_lengths", "scales"};
        std::vector<Ort::Value> inputTensors;
        inputTensors.push_back(Ort::Value::CreateTensor<int64_t>(
                memInfo, phonemeIds.data(), phonemeIds.size(), inputShape.data(), inputShape.size()));
        inputTensors.push_back(Ort::Value::CreateTensor<int64_t>(
                memInfo, &inputLengthsVal, 1, lenShape.data(), lenShape.size()));
        inputTensors.push_back(Ort::Value::CreateTensor<float>(
                memInfo, scalesVal.data(), scalesVal.size(), scalesShape.data(), scalesShape.size()));

        int64_t sidVal = static_cast<int64_t>(speakerId);
        std::array<int64_t, 1> sidShape{1};
        if (g_has_speaker_id) {
            inputNames.push_back("sid");
            inputTensors.push_back(Ort::Value::CreateTensor<int64_t>(
                    memInfo, &sidVal, 1, sidShape.data(), sidShape.size()));
        }

        const char* outputNames[] = {"output"};
        auto outputs = g_ort_session->Run(
                Ort::RunOptions{nullptr},
                inputNames.data(),
                inputTensors.data(),
                inputTensors.size(),
                outputNames,
                1);

        if (outputs.empty() || !outputs[0].IsTensor()) {
            return env->NewShortArray(0);
        }

        auto info = outputs[0].GetTensorTypeAndShapeInfo();
        const size_t totalSamples = info.GetElementCount();
        const float* audioFloats = outputs[0].GetTensorData<float>();

        std::vector<jshort> pcm(totalSamples);
        for (size_t i = 0; i < totalSamples; ++i) {
            float clamped = std::max(-1.0f, std::min(1.0f, audioFloats[i]));
            pcm[i] = static_cast<jshort>(clamped * 32767.0f);
        }

        jshortArray result = env->NewShortArray(static_cast<jsize>(pcm.size()));
        env->SetShortArrayRegion(result, 0, static_cast<jsize>(pcm.size()), pcm.data());
        return result;
    } catch (const std::exception& e) {
        LOGE("Piper ONNX synthesis failed: %s", e.what());
        return env->NewShortArray(0);
    }
#else
    (void)lengthScale;
    (void)noiseScale;
    (void)noiseW;
    (void)speakerId;
    return env->NewShortArray(0);
#endif
}

} // extern "C"
