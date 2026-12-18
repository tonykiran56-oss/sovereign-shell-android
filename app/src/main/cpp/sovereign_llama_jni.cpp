#include <jni.h>
#include <android/log.h>
#include <atomic>
#include <mutex>
#include <sstream>
#include <string>
#include <vector>

#if SOVEREIGN_HAS_LLAMA_CPP
#include "llama.h"
#endif

#define LOG_TAG "SovereignLlamaJNI"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)

namespace {
std::mutex g_engine_mutex;
std::atomic<bool> g_stop_requested{false};
std::string g_loaded_model_path;
int g_n_ctx = 2048;

#if SOVEREIGN_HAS_LLAMA_CPP
bool g_backend_initialized = false;
llama_model* g_model = nullptr;
llama_context* g_ctx = nullptr;

void cleanup_loaded_model() {
    if (g_ctx != nullptr) {
        llama_free(g_ctx);
        g_ctx = nullptr;
    }
    if (g_model != nullptr) {
        llama_model_free(g_model);
        g_model = nullptr;
    }
    g_loaded_model_path.clear();
}
#endif
} // namespace

extern "C" {

JNIEXPORT jstring JNICALL
Java_com_example_nativebridge_NativeLlamaBridge_nativeGetCapabilities(
        JNIEnv* env,
        jobject /* thiz */) {
    std::lock_guard<std::mutex> lock(g_engine_mutex);
    std::ostringstream oss;
    oss << "{";
    oss << "\"jniLoaded\":true,";
    oss << "\"llamaCppLinked\":" << (SOVEREIGN_HAS_LLAMA_CPP ? "true" : "false") << ",";
#if defined(__aarch64__)
    oss << "\"abi\":\"arm64-v8a\",";
#elif defined(__arm__)
    oss << "\"abi\":\"armeabi-v7a\",";
#elif defined(__x86_64__)
    oss << "\"abi\":\"x86_64\",";
#else
    oss << "\"abi\":\"unknown\",";
#endif
    oss << "\"modelLoaded\":" << (!g_loaded_model_path.empty() ? "true" : "false") << ",";
    oss << "\"loadedModelPath\":\"" << g_loaded_model_path << "\",";
    oss << "\"nCtx\":" << g_n_ctx;
    oss << "}";
    return env->NewStringUTF(oss.str().c_str());
}

JNIEXPORT jboolean JNICALL
Java_com_example_nativebridge_NativeLlamaBridge_nativeLoadModel(
        JNIEnv* env,
        jobject /* thiz */,
        jstring jModelPath,
        jint nCtx,
        jint nThreads) {
    const char* rawPath = env->GetStringUTFChars(jModelPath, nullptr);
    std::string modelPath = rawPath ? rawPath : "";
    if (rawPath) env->ReleaseStringUTFChars(jModelPath, rawPath);

    std::lock_guard<std::mutex> lock(g_engine_mutex);
#if SOVEREIGN_HAS_LLAMA_CPP
    if (!g_backend_initialized) {
        llama_backend_init();
        g_backend_initialized = true;
    }
    cleanup_loaded_model();

    llama_model_params model_params = llama_model_default_params();
    g_model = llama_model_load_from_file(modelPath.c_str(), model_params);
    if (g_model == nullptr) {
        LOGE("Failed to load GGUF model from %s", modelPath.c_str());
        return JNI_FALSE;
    }

    llama_context_params ctx_params = llama_context_default_params();
    ctx_params.n_ctx = static_cast<uint32_t>(nCtx > 256 ? nCtx : 2048);
    ctx_params.n_threads = nThreads > 0 ? nThreads : 4;
    ctx_params.n_threads_batch = ctx_params.n_threads;

    g_ctx = llama_init_from_model(g_model, ctx_params);
    if (g_ctx == nullptr) {
        LOGE("Failed to create llama_context for %s", modelPath.c_str());
        cleanup_loaded_model();
        return JNI_FALSE;
    }

    g_n_ctx = static_cast<int>(ctx_params.n_ctx);
    g_loaded_model_path = modelPath;
    LOGI("Loaded GGUF model %s (n_ctx=%d, threads=%d)", modelPath.c_str(), g_n_ctx, ctx_params.n_threads);
    return JNI_TRUE;
#else
    (void)nCtx;
    (void)nThreads;
    LOGE("llama.cpp sources not compiled into libsovereign_llama.so");
    return JNI_FALSE;
#endif
}

JNIEXPORT void JNICALL
Java_com_example_nativebridge_NativeLlamaBridge_nativeUnloadModel(
        JNIEnv* /* env */,
        jobject /* thiz */) {
    std::lock_guard<std::mutex> lock(g_engine_mutex);
#if SOVEREIGN_HAS_LLAMA_CPP
    cleanup_loaded_model();
#else
    g_loaded_model_path.clear();
#endif
}

JNIEXPORT void JNICALL
Java_com_example_nativebridge_NativeLlamaBridge_nativeStopGeneration(
        JNIEnv* /* env */,
        jobject /* thiz */) {
    g_stop_requested.store(true);
}

JNIEXPORT jstring JNICALL
Java_com_example_nativebridge_NativeLlamaBridge_nativeGenerate(
        JNIEnv* env,
        jobject /* thiz */,
        jstring jPrompt,
        jint maxTokens,
        jfloat temperature,
        jobject jCallback) {
    const char* rawPrompt = env->GetStringUTFChars(jPrompt, nullptr);
    std::string prompt = rawPrompt ? rawPrompt : "";
    if (rawPrompt) env->ReleaseStringUTFChars(jPrompt, rawPrompt);

    g_stop_requested.store(false);
    std::lock_guard<std::mutex> lock(g_engine_mutex);

#if SOVEREIGN_HAS_LLAMA_CPP
    if (g_model == nullptr || g_ctx == nullptr) {
        return env->NewStringUTF("[JNI Error] Модель GGUF не загружена. Выберите и загрузите модель во вкладке Models.");
    }

    const llama_vocab* vocab = llama_model_get_vocab(g_model);
    const int n_prompt = -llama_tokenize(vocab, prompt.c_str(), static_cast<int>(prompt.size()), nullptr, 0, true, true);
    if (n_prompt <= 0) {
        return env->NewStringUTF("[JNI Error] Не удалось токенизировать запрос.");
    }

    std::vector<llama_token> prompt_tokens(n_prompt);
    if (llama_tokenize(vocab, prompt.c_str(), static_cast<int>(prompt.size()), prompt_tokens.data(), n_prompt, true, true) < 0) {
        return env->NewStringUTF("[JNI Error] Ошибка токенизации.");
    }

    llama_memory_clear(llama_get_memory(g_ctx), true);

    llama_sampler_chain_params sparams = llama_sampler_chain_default_params();
    llama_sampler* smpl = llama_sampler_chain_init(sparams);
    llama_sampler_chain_add(smpl, llama_sampler_init_temp(temperature));
    llama_sampler_chain_add(smpl, llama_sampler_init_dist(LLAMA_DEFAULT_SEED));

    llama_batch batch = llama_batch_get_one(prompt_tokens.data(), static_cast<int32_t>(prompt_tokens.size()));
    if (llama_decode(g_ctx, batch) != 0) {
        llama_sampler_free(smpl);
        return env->NewStringUTF("[JNI Error] Ошибка llama_decode на промпте.");
    }

    jclass cbClass = jCallback ? env->GetObjectClass(jCallback) : nullptr;
    jmethodID onTokenMethod = cbClass ? env->GetMethodID(cbClass, "onToken", "(Ljava/lang/String;)V") : nullptr;

    std::string generated;
    const int limit = maxTokens > 0 ? maxTokens : 256;
    for (int i = 0; i < limit; ++i) {
        if (g_stop_requested.load()) {
            break;
        }
        llama_token new_token_id = llama_sampler_sample(smpl, g_ctx, -1);
        if (llama_vocab_is_eog(vocab, new_token_id)) {
            break;
        }

        char buf[256];
        int n = llama_token_to_piece(vocab, new_token_id, buf, sizeof(buf), 0, true);
        if (n > 0) {
            std::string piece(buf, static_cast<size_t>(n));
            generated += piece;
            if (jCallback != nullptr && onTokenMethod != nullptr) {
                jstring jPiece = env->NewStringUTF(piece.c_str());
                env->CallVoidMethod(jCallback, onTokenMethod, jPiece);
                env->DeleteLocalRef(jPiece);
            }
        }

        llama_batch next_batch = llama_batch_get_one(&new_token_id, 1);
        if (llama_decode(g_ctx, next_batch) != 0) {
            break;
        }
    }

    llama_sampler_free(smpl);
    if (cbClass != nullptr) {
        env->DeleteLocalRef(cbClass);
    }
    return env->NewStringUTF(generated.c_str());
#else
    (void)maxTokens;
    (void)temperature;
    (void)jCallback;
    (void)prompt;
    return env->NewStringUTF(
        "[JNI Bridge Ready] C++/JNI модуль libsovereign_llama.so скомпилирован, "
        "но исходники third_party/llama.cpp ещё не подключены к сборке. "
        "Соберите APK через GitHub Actions (workflow автоматически клонирует llama.cpp) "
        "или переключите TARGET на TERMUX / PC AGENT."
    );
#endif
}

} // extern "C"
