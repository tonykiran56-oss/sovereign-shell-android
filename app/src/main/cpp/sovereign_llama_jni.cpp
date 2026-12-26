#include <jni.h>
#include <android/log.h>
#include <algorithm>
#include <atomic>
#include <chrono>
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
std::mutex g_llama_mutex;
std::atomic<bool> g_abort_generation{false};
std::atomic<bool> g_abort_reflection{false};
std::string g_loaded_model_path;
std::string g_last_error;
int g_n_ctx = 2048;
int g_n_batch = 512;
int g_n_threads = 4;
bool g_kv_cache_q8 = true;
bool g_mmap_enabled = true;
int g_last_pos = 0;

std::string json_escape(const std::string& input) {
    std::string out;
    out.reserve(input.size() + 8);
    for (unsigned char c : input) {
        switch (c) {
            case '\"': out += "\\\""; break;
            case '\\': out += "\\\\"; break;
            case '\n': out += "\\n"; break;
            case '\r': out += "\\r"; break;
            case '\t': out += "\\t"; break;
            default:
                if (c >= 0x20) {
                    out += static_cast<char>(c);
                }
                break;
        }
    }
    return out;
}

// Extracts only complete, valid UTF-8 codepoint bytes so ART NewStringUTF never fails on split Cyrillic tokens.
std::string pop_valid_utf8(std::string& buffer) {
    std::string valid;
    size_t i = 0;
    const size_t n = buffer.size();
    while (i < n) {
        unsigned char c = static_cast<unsigned char>(buffer[i]);
        size_t len = 0;
        if (c < 0x80) {
            len = 1;
        } else if ((c & 0xE0) == 0xC0) {
            len = 2;
        } else if ((c & 0xF0) == 0xE0) {
            len = 3;
        } else if ((c & 0xF8) == 0xF0) {
            len = 4;
        } else {
            // Invalid leading byte; skip it safely
            i += 1;
            continue;
        }

        if (i + len > n) {
            // Incomplete multibyte sequence at end of buffer; wait for next token
            break;
        }

        bool cont_ok = true;
        for (size_t k = 1; k < len; ++k) {
            unsigned char ck = static_cast<unsigned char>(buffer[i + k]);
            if ((ck & 0xC0) != 0x80) {
                cont_ok = false;
                break;
            }
        }
        if (!cont_ok) {
            i += 1;
            continue;
        }

        valid.append(buffer, i, len);
        i += len;
    }
    buffer.erase(0, i);
    return valid;
}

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
#if SOVEREIGN_LLAMA_NEW_MODEL_FREE
        llama_model_free(g_model);
#else
        llama_free_model(g_model);
#endif
        g_model = nullptr;
    }
    g_loaded_model_path.clear();
}

void clear_kv_cache_full(llama_context* ctx) {
    g_last_pos = 0;
    if (ctx == nullptr) return;
#if defined(SOVEREIGN_LLAMA_HAS_MEM_SEQ_RM) && SOVEREIGN_LLAMA_HAS_MEM_SEQ_RM
    llama_memory_seq_rm(llama_get_memory(ctx), -1, -1, -1);
#elif defined(SOVEREIGN_LLAMA_MEM_API) && SOVEREIGN_LLAMA_MEM_API == 2
    llama_memory_clear(llama_get_memory(ctx), true);
#elif defined(SOVEREIGN_LLAMA_MEM_API) && SOVEREIGN_LLAMA_MEM_API == 1
    llama_kv_self_clear(ctx);
#else
    llama_kv_cache_clear(ctx);
#endif
}

// Removes unfinished tail positions [from_pos, -1) from sequence 0 so subsequent prompts keep consistent KV positions.
void cleanup_kv_cache_tail(llama_context* ctx, llama_pos from_pos) {
    if (ctx == nullptr) return;
    if (from_pos <= 0) {
        clear_kv_cache_full(ctx);
        return;
    }
    bool removed = false;
#if defined(SOVEREIGN_LLAMA_HAS_MEM_SEQ_RM) && SOVEREIGN_LLAMA_HAS_MEM_SEQ_RM
    removed = llama_memory_seq_rm(llama_get_memory(ctx), 0, from_pos, -1);
#elif defined(SOVEREIGN_LLAMA_HAS_KV_SELF_SEQ_RM) && SOVEREIGN_LLAMA_HAS_KV_SELF_SEQ_RM
    removed = llama_kv_self_seq_rm(ctx, 0, from_pos, -1);
#elif defined(SOVEREIGN_LLAMA_HAS_KV_CACHE_SEQ_RM) && SOVEREIGN_LLAMA_HAS_KV_CACHE_SEQ_RM
    removed = llama_kv_cache_seq_rm(ctx, 0, from_pos, -1);
#endif
    if (!removed) {
        clear_kv_cache_full(ctx);
    }
}
#endif
} // namespace

extern "C" {

JNIEXPORT jstring JNICALL
Java_com_example_nativebridge_NativeLlamaBridge_nativeGetCapabilities(
        JNIEnv* env,
        jobject /* thiz */) {
    std::lock_guard<std::mutex> lock(g_llama_mutex);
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
    oss << "\"loadedModelPath\":\"" << json_escape(g_loaded_model_path) << "\",";
    oss << "\"lastError\":\"" << json_escape(g_last_error) << "\",";
    oss << "\"nCtx\":" << g_n_ctx << ",";
    oss << "\"nBatch\":" << g_n_batch << ",";
    oss << "\"nThreads\":" << g_n_threads << ",";
    oss << "\"kvCacheQ8\":" << (g_kv_cache_q8 ? "true" : "false") << ",";
    oss << "\"mmapEnabled\":" << (g_mmap_enabled ? "true" : "false");
    oss << "}";
    return env->NewStringUTF(oss.str().c_str());
}

JNIEXPORT jboolean JNICALL
Java_com_example_nativebridge_NativeLlamaBridge_nativeLoadModel(
        JNIEnv* env,
        jobject /* thiz */,
        jstring jModelPath,
        jint nCtx,
        jint nBatch,
        jint nThreads,
        jboolean enableKvCacheQ8,
        jboolean enableMmap) {
    const char* rawPath = env->GetStringUTFChars(jModelPath, nullptr);
    std::string modelPath = rawPath ? rawPath : "";
    if (rawPath) env->ReleaseStringUTFChars(jModelPath, rawPath);

    const bool kv_q8 = (enableKvCacheQ8 == JNI_TRUE);
    const bool use_mmap = (enableMmap == JNI_TRUE);

    std::lock_guard<std::mutex> lock(g_llama_mutex);
    g_last_error.clear();
#if SOVEREIGN_HAS_LLAMA_CPP
    if (modelPath.empty()) {
        g_last_error = "Пустой путь к файлу GGUF";
        return JNI_FALSE;
    }

    if (!g_backend_initialized) {
        llama_backend_init();
        g_backend_initialized = true;
    }
    cleanup_loaded_model();

    llama_model_params model_params = llama_model_default_params();
#if defined(SOVEREIGN_LLAMA_HAS_USE_MMAP) && SOVEREIGN_LLAMA_HAS_USE_MMAP
    model_params.use_mmap = use_mmap;
#endif
#if defined(SOVEREIGN_LLAMA_HAS_USE_MLOCK) && SOVEREIGN_LLAMA_HAS_USE_MLOCK
    model_params.use_mlock = false;
#endif
#if defined(SOVEREIGN_LLAMA_HAS_USE_DIRECT_IO) && SOVEREIGN_LLAMA_HAS_USE_DIRECT_IO
    // Android storage/SAF staged files can fail with DirectIO unaligned offsets.
    model_params.use_direct_io = false;
#endif
#if SOVEREIGN_LLAMA_NEW_MODEL_LOAD
    g_model = llama_model_load_from_file(modelPath.c_str(), model_params);
#else
    g_model = llama_load_model_from_file(modelPath.c_str(), model_params);
#endif
    if (g_model == nullptr) {
        g_last_error = "load_model_from_file failed: " + modelPath;
        LOGE("%s", g_last_error.c_str());
        return JNI_FALSE;
    }

    llama_context_params ctx_params = llama_context_default_params();
    ctx_params.n_ctx = static_cast<uint32_t>(nCtx >= 512 ? nCtx : 2048);
    ctx_params.n_batch = static_cast<uint32_t>(nBatch >= 64 ? nBatch : 512);
    ctx_params.n_threads = nThreads > 0 ? std::min(static_cast<int>(nThreads), 8) : 4;
    ctx_params.n_threads_batch = ctx_params.n_threads;

#if defined(SOVEREIGN_LLAMA_HAS_TYPE_KV) && SOVEREIGN_LLAMA_HAS_TYPE_KV
    if (kv_q8) {
        ctx_params.type_k = GGML_TYPE_Q8_0;
        ctx_params.type_v = GGML_TYPE_Q8_0;
    } else {
        ctx_params.type_k = GGML_TYPE_F16;
        ctx_params.type_v = GGML_TYPE_F16;
    }
#endif
#if defined(SOVEREIGN_LLAMA_FLASH_ATTN_API) && SOVEREIGN_LLAMA_FLASH_ATTN_API == 2
    ctx_params.flash_attn_type = kv_q8 ? LLAMA_FLASH_ATTN_TYPE_ENABLED : LLAMA_FLASH_ATTN_TYPE_DISABLED;
#elif defined(SOVEREIGN_LLAMA_FLASH_ATTN_API) && SOVEREIGN_LLAMA_FLASH_ATTN_API == 1
    ctx_params.flash_attn = kv_q8;
#endif

#if SOVEREIGN_LLAMA_NEW_INIT_API
    g_ctx = llama_init_from_model(g_model, ctx_params);
#else
    g_ctx = llama_new_context_with_model(g_model, ctx_params);
#endif
    if (g_ctx == nullptr) {
        g_last_error = "init_from_model failed (недостаточно RAM или неподдерживаемая модель)";
        LOGE("%s", g_last_error.c_str());
        cleanup_loaded_model();
        return JNI_FALSE;
    }

    g_n_ctx = static_cast<int>(ctx_params.n_ctx);
    g_n_batch = static_cast<int>(ctx_params.n_batch);
    g_n_threads = ctx_params.n_threads;
    g_kv_cache_q8 = kv_q8;
    g_mmap_enabled = use_mmap;
    g_loaded_model_path = modelPath;
    LOGI("Loaded GGUF model %s (n_ctx=%d, n_batch=%d, threads=%d, kv_q8=%d, mmap=%d)",
         modelPath.c_str(), g_n_ctx, g_n_batch, g_n_threads, kv_q8 ? 1 : 0, use_mmap ? 1 : 0);
    return JNI_TRUE;
#else
    (void)nCtx;
    (void)nBatch;
    (void)nThreads;
    g_kv_cache_q8 = kv_q8;
    g_mmap_enabled = use_mmap;
    g_last_error = "llama.cpp sources not compiled into libsovereign_llama.so";
    LOGE("%s", g_last_error.c_str());
    return JNI_FALSE;
#endif
}

JNIEXPORT void JNICALL
Java_com_example_nativebridge_NativeLlamaBridge_nativeUnloadModel(
        JNIEnv* /* env */,
        jobject /* thiz */) {
    g_abort_generation.store(true, std::memory_order_release);
    std::lock_guard<std::mutex> lock(g_llama_mutex);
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
    g_abort_generation.store(true, std::memory_order_release);
    g_abort_reflection.store(true, std::memory_order_release);
}

JNIEXPORT void JNICALL
Java_com_example_nativebridge_NativeLlamaBridge_nativeSetAbortFlag(
        JNIEnv* /* env */,
        jobject /* thiz */,
        jboolean abortFlag) {
    g_abort_reflection.store(abortFlag == JNI_TRUE, std::memory_order_release);
}

JNIEXPORT void JNICALL
Java_com_example_nativebridge_NativeLlamaBridge_nativeClearKvCache(
        JNIEnv* /* env */,
        jobject /* thiz */) {
    std::lock_guard<std::mutex> lock(g_llama_mutex);
#if SOVEREIGN_HAS_LLAMA_CPP
    clear_kv_cache_full(g_ctx);
    LOGI("KV cache cleared explicitly");
#else
    g_last_pos = 0;
#endif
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

    std::lock_guard<std::mutex> lock(g_llama_mutex);
    g_abort_generation.store(false, std::memory_order_release);

#if SOVEREIGN_HAS_LLAMA_CPP
    if (g_model == nullptr || g_ctx == nullptr) {
        return env->NewStringUTF("[JNI Error] Модель GGUF не загружена. Выберите .gguf и нажмите «В JNI» во вкладке Models.");
    }

#if SOVEREIGN_LLAMA_NEW_VOCAB_API
    const llama_vocab* vocab = llama_model_get_vocab(g_model);
    const int n_prompt = -llama_tokenize(
            vocab, prompt.c_str(), static_cast<int>(prompt.size()),
            nullptr, 0, true, true);
#else
    const int n_prompt = -llama_tokenize(
            g_model, prompt.c_str(), static_cast<int>(prompt.size()),
            nullptr, 0, true, true);
#endif
    if (n_prompt <= 0) {
        return env->NewStringUTF("[JNI Error] Не удалось токенизировать запрос.");
    }

    const int max_prompt_tokens = g_n_ctx > 256 ? g_n_ctx - 128 : g_n_ctx;
    std::vector<llama_token> prompt_tokens(static_cast<size_t>(n_prompt));
#if SOVEREIGN_LLAMA_NEW_VOCAB_API
    const int tok_res = llama_tokenize(
            vocab, prompt.c_str(), static_cast<int>(prompt.size()),
            prompt_tokens.data(), n_prompt, true, true);
#else
    const int tok_res = llama_tokenize(
            g_model, prompt.c_str(), static_cast<int>(prompt.size()),
            prompt_tokens.data(), n_prompt, true, true);
#endif
    if (tok_res < 0) {
        return env->NewStringUTF("[JNI Error] Ошибка токенизации.");
    }

    if (static_cast<int>(prompt_tokens.size()) > max_prompt_tokens) {
        prompt_tokens.erase(
                prompt_tokens.begin(),
                prompt_tokens.begin() + (prompt_tokens.size() - static_cast<size_t>(max_prompt_tokens)));
    }

    clear_kv_cache_full(g_ctx);

    llama_sampler_chain_params sparams = llama_sampler_chain_default_params();
    llama_sampler* smpl = llama_sampler_chain_init(sparams);
#if defined(SOVEREIGN_LLAMA_PENALTIES_API) && SOVEREIGN_LLAMA_PENALTIES_API == 9
    llama_sampler_chain_add(smpl, llama_sampler_init_penalties(
            llama_n_vocab(g_model),
            llama_token_eos(g_model),
            llama_token_nl(g_model),
            64,
            1.1f,
            0.0f,
            0.0f,
            false,
            false));
#elif defined(SOVEREIGN_LLAMA_PENALTIES_API) && SOVEREIGN_LLAMA_PENALTIES_API == 5
    llama_sampler_chain_add(smpl, llama_sampler_init_penalties(
#if SOVEREIGN_LLAMA_NEW_VOCAB_API
            llama_vocab_n_tokens(vocab),
#else
            llama_n_vocab(g_model),
#endif
            64,
            1.1f,
            0.0f,
            0.0f));
#else
    llama_sampler_chain_add(smpl, llama_sampler_init_penalties(64, 1.1f, 0.0f, 0.0f));
#endif
    llama_sampler_chain_add(smpl, llama_sampler_init_top_k(40));
    llama_sampler_chain_add(smpl, llama_sampler_init_top_p(0.92f, 1));
    llama_sampler_chain_add(smpl, llama_sampler_init_temp(temperature > 0.01f ? temperature : 0.7f));
    llama_sampler_chain_add(smpl, llama_sampler_init_dist(LLAMA_DEFAULT_SEED));

    // Decode prompt in safe chunks respecting n_batch (512) with abort checks before & after llama_decode
    const size_t chunk_size = 256;
    llama_pos committed_pos = 0;
    bool aborted = false;
    for (size_t offset = 0; offset < prompt_tokens.size(); offset += chunk_size) {
        if (g_abort_generation.load(std::memory_order_acquire)) {
            aborted = true;
            cleanup_kv_cache_tail(g_ctx, committed_pos);
            LOGI("Prompt decode aborted before llama_decode at pos=%d", static_cast<int>(committed_pos));
            break;
        }
        const int32_t count = static_cast<int32_t>(std::min(chunk_size, prompt_tokens.size() - offset));
        llama_batch batch = llama_batch_get_one(prompt_tokens.data() + offset, count);
        const int rc = llama_decode(g_ctx, batch);
        if (g_abort_generation.load(std::memory_order_acquire)) {
            aborted = true;
            cleanup_kv_cache_tail(g_ctx, committed_pos);
            LOGI("Prompt decode aborted immediately after llama_decode at pos=%d", static_cast<int>(committed_pos));
            break;
        }
        if (rc != 0) {
            clear_kv_cache_full(g_ctx);
            llama_sampler_free(smpl);
            std::ostringstream err;
            err << "[JNI Error] Ошибка llama_decode на промпте (code=" << rc << ").";
            return env->NewStringUTF(err.str().c_str());
        }
        committed_pos += static_cast<llama_pos>(count);
    }

    if (aborted) {
        llama_sampler_free(smpl);
        return env->NewStringUTF("");
    }

    jclass cbClass = jCallback ? env->GetObjectClass(jCallback) : nullptr;
    jmethodID onTokenMethod = cbClass ? env->GetMethodID(cbClass, "onToken", "(Ljava/lang/String;)V") : nullptr;

    std::string generated;
    std::string utf8_pending;
    int tokens_emitted = 0;
    bool timed_out = false;
    const int limit = maxTokens > 0 ? maxTokens : 256;
    const auto gen_start = std::chrono::steady_clock::now();
    constexpr double kMaxGenerationSeconds = 90.0;
    const std::vector<std::string> stop_markers = {
            "<end_of_turn>",
            "<|im_end|>",
            "<|eot_id|>",
            "</s>"
    };

    for (int i = 0; i < limit; ++i) {
        if (g_abort_generation.load(std::memory_order_acquire)) {
            aborted = true;
            cleanup_kv_cache_tail(g_ctx, committed_pos);
            LOGI("Generation aborted by user after %d tokens (kv trimmed from pos=%d)", tokens_emitted, static_cast<int>(committed_pos));
            break;
        }
        const double elapsed_sec = std::chrono::duration<double>(
                std::chrono::steady_clock::now() - gen_start).count();
        if (elapsed_sec > kMaxGenerationSeconds) {
            timed_out = true;
            LOGE("Generation timed out after %.1fs (%d tokens)", elapsed_sec, tokens_emitted);
            break;
        }

        llama_token new_token_id = llama_sampler_sample(smpl, g_ctx, -1);
#if SOVEREIGN_LLAMA_NEW_VOCAB_API
        if (llama_vocab_is_eog(vocab, new_token_id)) {
#else
        if (llama_token_is_eog(g_model, new_token_id)) {
#endif
            LOGI("EOS token reached after %d generated tokens (%.2fs)", tokens_emitted, elapsed_sec);
            break;
        }

        char buf[256];
#if SOVEREIGN_LLAMA_NEW_VOCAB_API
        int n = llama_token_to_piece(vocab, new_token_id, buf, sizeof(buf), 0, true);
#else
        int n = llama_token_to_piece(g_model, new_token_id, buf, sizeof(buf), 0, true);
#endif
        if (n > 0) {
            utf8_pending.append(buf, static_cast<size_t>(n));
            std::string safe_chunk = pop_valid_utf8(utf8_pending);
            if (!safe_chunk.empty()) {
                generated += safe_chunk;
                tokens_emitted += 1;

                bool hit_stop = false;
                for (const auto& marker : stop_markers) {
                    size_t pos = generated.rfind(marker);
                    if (pos != std::string::npos) {
                        generated.erase(pos);
                        hit_stop = true;
                        break;
                    }
                }
                if (hit_stop) {
                    LOGI("Stop marker hit after %d tokens (%.2fs)", tokens_emitted, elapsed_sec);
                    break;
                }

                if (jCallback != nullptr && onTokenMethod != nullptr &&
                    !g_abort_generation.load(std::memory_order_acquire)) {
                    jstring jPiece = env->NewStringUTF(safe_chunk.c_str());
                    if (jPiece != nullptr) {
                        env->CallVoidMethod(jCallback, onTokenMethod, jPiece);
                        env->DeleteLocalRef(jPiece);
                        if (env->ExceptionCheck()) {
                            env->ExceptionClear();
                            aborted = true;
                            cleanup_kv_cache_tail(g_ctx, committed_pos);
                            break;
                        }
                    }
                }
            }
        }

        if (g_abort_generation.load(std::memory_order_acquire)) {
            aborted = true;
            cleanup_kv_cache_tail(g_ctx, committed_pos);
            LOGI("Generation aborted before next llama_decode at step %d (kv trimmed from pos=%d)", i, static_cast<int>(committed_pos));
            break;
        }

        llama_batch next_batch = llama_batch_get_one(&new_token_id, 1);
        const int decode_rc = llama_decode(g_ctx, next_batch);
        if (g_abort_generation.load(std::memory_order_acquire)) {
            aborted = true;
            cleanup_kv_cache_tail(g_ctx, committed_pos);
            LOGI("Generation aborted immediately after llama_decode at step %d (kv trimmed from pos=%d)", i, static_cast<int>(committed_pos));
            break;
        }
        if (decode_rc != 0) {
            cleanup_kv_cache_tail(g_ctx, committed_pos);
            LOGE("llama_decode failed during generation at step %d (code=%d)", i, decode_rc);
            break;
        }
        committed_pos += 1;
    }

    const double total_sec = std::chrono::duration<double>(
            std::chrono::steady_clock::now() - gen_start).count();
    const double tps = total_sec > 0.01 ? (tokens_emitted / total_sec) : 0.0;
    g_last_pos = static_cast<int>(committed_pos);
    LOGI("JNI generation finished: %d tokens in %.2fs (%.2f tok/s, aborted=%d, last_pos=%d)",
         tokens_emitted, total_sec, tps, aborted ? 1 : 0, g_last_pos);

    llama_sampler_free(smpl);
    if (cbClass != nullptr) {
        env->DeleteLocalRef(cbClass);
    }

    if (aborted) {
        return env->NewStringUTF(generated.c_str());
    }
    if (generated.empty()) {
        if (timed_out) {
            return env->NewStringUTF("[JNI Timeout] Генерация превысила 90 сек. Используйте более лёгкую модель (0.5B–1.5B Q4_K_M) или переключитесь на TERMUX.");
        }
        return env->NewStringUTF("[JNI Error] Модель сразу завершила ответ (EOS). Проверьте шаблон модели или выберите Qwen 2.5 1.5B / 0.5B Instruct.");
    }
    if (timed_out) {
        generated += "\n\n[Остановлено по таймауту 90 сек]";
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

JNIEXPORT jstring JNICALL
Java_com_example_nativebridge_NativeLlamaBridge_nativeGenerateReflection(
        JNIEnv* env,
        jobject /* thiz */,
        jstring jPrompt,
        jint maxTokens,
        jfloat temperature,
        jint reflectionThreads,
        jboolean keepWarmKv) {
    const char* rawPrompt = env->GetStringUTFChars(jPrompt, nullptr);
    std::string prompt = rawPrompt ? rawPrompt : "";
    if (rawPrompt) env->ReleaseStringUTFChars(jPrompt, rawPrompt);

    std::lock_guard<std::mutex> lock(g_llama_mutex);
    if (g_abort_reflection.load(std::memory_order_acquire)) {
        return env->NewStringUTF("");
    }

#if SOVEREIGN_HAS_LLAMA_CPP
    if (g_model == nullptr || g_ctx == nullptr) {
        return env->NewStringUTF("");
    }

    const int safe_threads = std::max(1, std::min(static_cast<int>(reflectionThreads), g_n_threads));
#if defined(SOVEREIGN_LLAMA_HAS_SET_N_THREADS) && SOVEREIGN_LLAMA_HAS_SET_N_THREADS
    llama_set_n_threads(g_ctx, safe_threads, safe_threads);
#endif

#if SOVEREIGN_LLAMA_NEW_VOCAB_API
    const llama_vocab* vocab = llama_model_get_vocab(g_model);
#endif
    auto tokenize_reflection = [&](bool add_special, std::vector<llama_token>& out_tokens) -> bool {
#if SOVEREIGN_LLAMA_NEW_VOCAB_API
        const int n_tok = -llama_tokenize(
                vocab, prompt.c_str(), static_cast<int>(prompt.size()),
                nullptr, 0, add_special, true);
#else
        const int n_tok = -llama_tokenize(
                g_model, prompt.c_str(), static_cast<int>(prompt.size()),
                nullptr, 0, add_special, true);
#endif
        if (n_tok <= 0) return false;
        out_tokens.resize(static_cast<size_t>(n_tok));
#if SOVEREIGN_LLAMA_NEW_VOCAB_API
        const int tok_res = llama_tokenize(
                vocab, prompt.c_str(), static_cast<int>(prompt.size()),
                out_tokens.data(), n_tok, add_special, true);
#else
        const int tok_res = llama_tokenize(
                g_model, prompt.c_str(), static_cast<int>(prompt.size()),
                out_tokens.data(), n_tok, add_special, true);
#endif
        return tok_res >= 0;
    };

    std::vector<llama_token> prompt_tokens;
    const bool want_warm_kv = (keepWarmKv == JNI_TRUE);
    if (!tokenize_reflection(!want_warm_kv, prompt_tokens)) {
#if defined(SOVEREIGN_LLAMA_HAS_SET_N_THREADS) && SOVEREIGN_LLAMA_HAS_SET_N_THREADS
        llama_set_n_threads(g_ctx, g_n_threads, g_n_threads);
#endif
        LOGE("Reflection tokenization failed (wantWarmKv=%d)", want_warm_kv ? 1 : 0);
        return env->NewStringUTF("");
    }

    const int limit = maxTokens > 0 ? maxTokens : 100;
    bool using_warm_kv = want_warm_kv &&
        g_last_pos > 0 &&
        (g_last_pos + static_cast<int>(prompt_tokens.size()) + limit + 16 < g_n_ctx);

    if (!using_warm_kv) {
        if (want_warm_kv) {
            LOGI("Reflection warm KV cleared due to capacity/state (last_pos=%d, prompt_tokens=%zu, limit=%d, n_ctx=%d)",
                 g_last_pos, prompt_tokens.size(), limit, g_n_ctx);
        }
        clear_kv_cache_full(g_ctx);
        if (want_warm_kv) {
            tokenize_reflection(true, prompt_tokens);
        }
        if (static_cast<int>(prompt_tokens.size()) + limit + 16 >= g_n_ctx) {
            const int max_prompt_tokens = g_n_ctx > (limit + 32) ? (g_n_ctx - limit - 32) : (g_n_ctx / 2);
            if (max_prompt_tokens > 0 && static_cast<int>(prompt_tokens.size()) > max_prompt_tokens) {
                prompt_tokens.erase(
                        prompt_tokens.begin(),
                        prompt_tokens.begin() + (prompt_tokens.size() - static_cast<size_t>(max_prompt_tokens)));
            }
        }
    }

    llama_pos base_pos = using_warm_kv ? static_cast<llama_pos>(g_last_pos) : 0;

    llama_sampler_chain_params sparams = llama_sampler_chain_default_params();
    llama_sampler* smpl = llama_sampler_chain_init(sparams);
    llama_sampler_chain_add(smpl, llama_sampler_init_top_k(20));
    llama_sampler_chain_add(smpl, llama_sampler_init_temp(temperature > 0.01f ? temperature : 0.2f));
    llama_sampler_chain_add(smpl, llama_sampler_init_dist(LLAMA_DEFAULT_SEED));

    auto decode_prompt_tokens = [&](const std::vector<llama_token>& tokens, bool& out_aborted, int& out_rc) -> bool {
        out_aborted = false;
        out_rc = 0;
        const size_t chunk_size = 128;
        for (size_t offset = 0; offset < tokens.size(); offset += chunk_size) {
            if (g_abort_reflection.load(std::memory_order_acquire)) {
                out_aborted = true;
                return false;
            }
            const int32_t count = static_cast<int32_t>(std::min(chunk_size, tokens.size() - offset));
            llama_batch batch = llama_batch_get_one(const_cast<llama_token*>(tokens.data()) + offset, count);
            const int rc = llama_decode(g_ctx, batch);
            if (g_abort_reflection.load(std::memory_order_acquire)) {
                out_aborted = true;
                return false;
            }
            if (rc != 0) {
                out_rc = rc;
                return false;
            }
        }
        return true;
    };

    bool aborted = false;
    int decode_rc = 0;
    bool prompt_ok = decode_prompt_tokens(prompt_tokens, aborted, decode_rc);
    if (!prompt_ok && !aborted && using_warm_kv) {
        LOGE("Reflection warm KV llama_decode failed (code=%d); clearing KV cache and retrying clean slate", decode_rc);
        clear_kv_cache_full(g_ctx);
        using_warm_kv = false;
        base_pos = 0;
        if (tokenize_reflection(true, prompt_tokens)) {
            prompt_ok = decode_prompt_tokens(prompt_tokens, aborted, decode_rc);
        }
    }
    if (!prompt_ok && !aborted) {
        LOGE("Reflection llama_decode failed on prompt (code=%d, warmKv=%d)", decode_rc, using_warm_kv ? 1 : 0);
        aborted = true;
    }

    std::string generated;
    std::string utf8_pending;
    if (!aborted) {
        const std::vector<std::string> stop_markers = {"<|im_end|>", "<end_of_turn>", "</s>"};
        for (int i = 0; i < limit; ++i) {
            if (g_abort_reflection.load(std::memory_order_acquire)) {
                aborted = true;
                break;
            }
            llama_token new_token_id = llama_sampler_sample(smpl, g_ctx, -1);
#if SOVEREIGN_LLAMA_NEW_VOCAB_API
            if (llama_vocab_is_eog(vocab, new_token_id)) break;
#else
            if (llama_token_is_eog(g_model, new_token_id)) break;
#endif
            char buf[256];
#if SOVEREIGN_LLAMA_NEW_VOCAB_API
            int n = llama_token_to_piece(vocab, new_token_id, buf, sizeof(buf), 0, true);
#else
            int n = llama_token_to_piece(g_model, new_token_id, buf, sizeof(buf), 0, true);
#endif
            if (n > 0) {
                utf8_pending.append(buf, static_cast<size_t>(n));
                std::string safe_chunk = pop_valid_utf8(utf8_pending);
                if (!safe_chunk.empty()) {
                    generated += safe_chunk;
                    bool hit_stop = false;
                    for (const auto& marker : stop_markers) {
                        size_t pos = generated.rfind(marker);
                        if (pos != std::string::npos) {
                            generated.erase(pos);
                            hit_stop = true;
                            break;
                        }
                    }
                    if (hit_stop) break;
                }
            }
            if (g_abort_reflection.load(std::memory_order_acquire)) {
                aborted = true;
                break;
            }
            llama_batch next_batch = llama_batch_get_one(&new_token_id, 1);
            const int step_rc = llama_decode(g_ctx, next_batch);
            if (step_rc != 0) {
                LOGE("Reflection llama_decode failed during generation at step %d (code=%d)", i, step_rc);
                break;
            }
        }
    }

    // Trim reflection tokens from warm KV cache (or reset if we didn't reuse warm KV)
    if (using_warm_kv) {
        cleanup_kv_cache_tail(g_ctx, base_pos);
        g_last_pos = static_cast<int>(base_pos);
    } else {
        clear_kv_cache_full(g_ctx);
    }

    llama_sampler_free(smpl);
#if defined(SOVEREIGN_LLAMA_HAS_SET_N_THREADS) && SOVEREIGN_LLAMA_HAS_SET_N_THREADS
    llama_set_n_threads(g_ctx, g_n_threads, g_n_threads);
#endif
    LOGI("Reflection finished (threads=%d, warmKv=%d, aborted=%d, chars=%zu)",
         safe_threads, using_warm_kv ? 1 : 0, aborted ? 1 : 0, generated.size());
    return env->NewStringUTF(aborted ? "" : generated.c_str());
#else
    (void)maxTokens;
    (void)temperature;
    (void)reflectionThreads;
    (void)keepWarmKv;
    (void)prompt;
    return env->NewStringUTF("");
#endif
}

} // extern "C"
