// CYRON local inference bridge. Everything runs against llama.cpp compiled for
// arm64-v8a; model weights are read from an owner-imported .gguf file and are
// never bundled inside the APK.
#include <jni.h>
#include <android/log.h>

#include <algorithm>
#include <chrono>
#include <string>
#include <vector>

#include "llama.h"

#define LOG_TAG "CyronLlama"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)

namespace {

std::string toStdString(JNIEnv * env, jstring value) {
    if (value == nullptr) return {};
    const char * chars = env->GetStringUTFChars(value, nullptr);
    if (chars == nullptr) return {};
    std::string out(chars);
    env->ReleaseStringUTFChars(value, chars);
    return out;
}

jbyteArray toByteArray(JNIEnv * env, const std::string & text) {
    jbyteArray array = env->NewByteArray(static_cast<jsize>(text.size()));
    if (array != nullptr && !text.empty()) {
        env->SetByteArrayRegion(
            array, 0, static_cast<jsize>(text.size()),
            reinterpret_cast<const jbyte *>(text.data()));
    }
    return array;
}

}  // namespace

extern "C" {

JNIEXPORT jstring JNICALL
Java_com_cyron_LocalAIEngine_LlamaBridge_nativeVersion(JNIEnv * env, jobject /*this*/) {
    return env->NewStringUTF(llama_version());
}

JNIEXPORT jlong JNICALL
Java_com_cyron_LocalAIEngine_LlamaBridge_nativeLoadModel(
        JNIEnv * env, jobject /*this*/, jstring path, jint threads) {
    const std::string file = toStdString(env, path);
    if (file.empty()) {
        LOGE("nativeLoadModel: empty model path");
        return 0;
    }
    llama_backend_init();

    llama_model_params params = llama_model_default_params();
    // The OPPO Reno 8 5G runs CPU-only inference; no GPU layers are offloaded.
    params.n_gpu_layers = 0;

    LOGI("Loading GGUF model %s", file.c_str());
    llama_model * model = llama_model_load_from_file(file.c_str(), params);
    if (model == nullptr) {
        LOGE("nativeLoadModel: llama_model_load_from_file failed for %s", file.c_str());
        return 0;
    }
    (void) threads;
    return reinterpret_cast<jlong>(model);
}

JNIEXPORT jlong JNICALL
Java_com_cyron_LocalAIEngine_LlamaBridge_nativeCreateContext(
        JNIEnv * /*env*/, jobject /*this*/, jlong modelPtr, jint contextSize, jint threads) {
    auto * model = reinterpret_cast<llama_model *>(modelPtr);
    if (model == nullptr) return 0;

    llama_context_params params = llama_context_default_params();
    params.n_ctx = static_cast<uint32_t>(contextSize > 0 ? contextSize : 2048);
    params.n_batch = 256;
    params.n_ubatch = 128;
    params.n_seq_max = 1;
    params.n_threads = threads > 0 ? threads : 4;
    params.n_threads_batch = threads > 0 ? threads : 4;

    llama_context * ctx = llama_init_from_model(model, params);
    if (ctx == nullptr) {
        LOGE("nativeCreateContext failed (n_ctx=%u)", params.n_ctx);
        return 0;
    }
    LOGI("Context created (n_ctx=%u, threads=%d)", params.n_ctx, params.n_threads);
    return reinterpret_cast<jlong>(ctx);
}

JNIEXPORT jbyteArray JNICALL
Java_com_cyron_LocalAIEngine_LlamaBridge_nativeApplyChatTemplate(
        JNIEnv * env, jobject /*this*/, jlong modelPtr,
        jobjectArray roles, jobjectArray contents, jboolean addAssistant) {
    auto * model = reinterpret_cast<llama_model *>(modelPtr);
    if (model == nullptr) return toByteArray(env, {});

    const jsize count = roles != nullptr ? env->GetArrayLength(roles) : 0;
    std::vector<std::string> roleStorage(static_cast<size_t>(count));
    std::vector<std::string> textStorage(static_cast<size_t>(count));
    std::vector<llama_chat_message> messages(static_cast<size_t>(count));
    size_t totalChars = 0;

    for (jsize i = 0; i < count; ++i) {
        auto role = static_cast<jstring>(env->GetObjectArrayElement(roles, i));
        auto content = static_cast<jstring>(env->GetObjectArrayElement(contents, i));
        roleStorage[i] = toStdString(env, role);
        textStorage[i] = toStdString(env, content);
        if (role != nullptr) env->DeleteLocalRef(role);
        if (content != nullptr) env->DeleteLocalRef(content);
        totalChars += roleStorage[i].size() + textStorage[i].size();
    }
    for (jsize i = 0; i < count; ++i) {
        messages[i].role = roleStorage[i].c_str();
        messages[i].content = textStorage[i].c_str();
    }

    const char * tmpl = llama_model_chat_template(model, nullptr);
    if (tmpl == nullptr) tmpl = "chatml";

    std::vector<char> buffer(totalChars * 2 + 1024);
    int32_t needed = llama_chat_apply_template(
        tmpl, messages.data(), messages.size(), addAssistant == JNI_TRUE,
        buffer.data(), static_cast<int32_t>(buffer.size()));
    if (needed > static_cast<int32_t>(buffer.size())) {
        buffer.resize(static_cast<size_t>(needed) + 1);
        needed = llama_chat_apply_template(
            tmpl, messages.data(), messages.size(), addAssistant == JNI_TRUE,
            buffer.data(), static_cast<int32_t>(buffer.size()));
    }
    if (needed <= 0) {
        // Fall back to a plain transcript when the model has no usable template.
        std::string fallback;
        for (jsize i = 0; i < count; ++i) {
            fallback += roleStorage[i] + ": " + textStorage[i] + "\n";
        }
        fallback += "assistant:";
        return toByteArray(env, fallback);
    }
    return toByteArray(env, std::string(buffer.data(), static_cast<size_t>(needed)));
}

JNIEXPORT jbyteArray JNICALL
Java_com_cyron_LocalAIEngine_LlamaBridge_nativeGenerate(
        JNIEnv * env, jobject /*this*/, jlong modelPtr, jlong contextPtr, jstring jprompt,
        jint maxTokens, jfloat temperature, jfloat topP, jint topK, jint seed) {
    auto * model = reinterpret_cast<llama_model *>(modelPtr);
    auto * ctx = reinterpret_cast<llama_context *>(contextPtr);
    if (model == nullptr || ctx == nullptr) {
        return toByteArray(env, "[CYRON] The local model is not loaded.");
    }

    const llama_vocab * vocab = llama_model_get_vocab(model);
    const std::string prompt = toStdString(env, jprompt);
    if (prompt.empty()) return toByteArray(env, {});

    std::vector<llama_token> tokens(prompt.size() + 32);
    int32_t count = llama_tokenize(
        vocab, prompt.c_str(), static_cast<int32_t>(prompt.size()),
        tokens.data(), static_cast<int32_t>(tokens.size()), true, true);
    if (count < 0) {
        tokens.resize(static_cast<size_t>(-count));
        count = llama_tokenize(
            vocab, prompt.c_str(), static_cast<int32_t>(prompt.size()),
            tokens.data(), static_cast<int32_t>(tokens.size()), true, true);
    }
    if (count <= 0) {
        return toByteArray(env, "[CYRON] The prompt could not be tokenized.");
    }

    const int n_ctx = static_cast<int>(llama_n_ctx(ctx));
    const int n_batch = std::max(1, static_cast<int>(llama_n_batch(ctx)));
    const int budget = maxTokens > 0 ? maxTokens : 256;
    if (count + budget > n_ctx) {
        // Keep the newest part of the prompt so it fits the configured context.
        const int keep = std::max(1, n_ctx - budget);
        tokens.erase(tokens.begin(), tokens.begin() + (count - keep));
        count = keep;
    }

    llama_memory_clear(llama_get_memory(ctx), true);

    llama_batch batch = llama_batch_init(n_batch, 0, 1);
    for (int offset = 0; offset < count; offset += n_batch) {
        const int chunk = std::min(n_batch, count - offset);
        batch.n_tokens = chunk;
        for (int i = 0; i < chunk; ++i) {
            batch.token[i] = tokens[static_cast<size_t>(offset + i)];
            batch.pos[i] = offset + i;
            batch.n_seq_id[i] = 1;
            batch.seq_id[i][0] = 0;
            batch.logits[i] = (offset + i == count - 1) ? 1 : 0;
        }
        if (llama_decode(ctx, batch) != 0) {
            llama_batch_free(batch);
            LOGE("nativeGenerate: prompt decode failed");
            return toByteArray(env, "[CYRON] The prompt does not fit the loaded model's context.");
        }
    }

    llama_sampler * sampler = llama_sampler_chain_init(llama_sampler_chain_default_params());
    llama_sampler_chain_add(sampler, llama_sampler_init_top_k(topK > 0 ? topK : 40));
    llama_sampler_chain_add(
        sampler, llama_sampler_init_top_p(topP > 0.f ? topP : 0.95f, 1));
    llama_sampler_chain_add(
        sampler, llama_sampler_init_temp(temperature > 0.f ? temperature : 0.7f));
    llama_sampler_chain_add(
        sampler,
        llama_sampler_init_dist(seed == 0 ? LLAMA_DEFAULT_SEED : static_cast<uint32_t>(seed)));

    std::string output;
    output.reserve(static_cast<size_t>(budget) * 3);

    int position = count;
    int next_batch_slot = 0;
    for (int produced = 0; produced < budget; ++produced) {
        llama_token token = llama_sampler_sample(sampler, ctx, -1);
        llama_sampler_accept(sampler, token);
        if (llama_vocab_is_eog(vocab, token)) break;

        char piece[256];
        int32_t pieceLength = llama_token_to_piece(
            vocab, token, piece, static_cast<int32_t>(sizeof(piece)), 0, false);
        if (pieceLength < 0) {
            std::vector<char> big(static_cast<size_t>(-pieceLength));
            pieceLength = llama_token_to_piece(
                vocab, token, big.data(), static_cast<int32_t>(big.size()), 0, false);
            if (pieceLength > 0) output.append(big.data(), static_cast<size_t>(pieceLength));
        } else if (pieceLength > 0) {
            output.append(piece, static_cast<size_t>(pieceLength));
        }

        batch.n_tokens = 1;
        batch.token[0] = token;
        batch.pos[0] = position++;
        batch.n_seq_id[0] = 1;
        batch.seq_id[0][0] = 0;
        batch.logits[0] = 1;
        if (llama_decode(ctx, batch) != 0) break;
        ++next_batch_slot;
    }
    (void) next_batch_slot;

    llama_sampler_free(sampler);
    llama_batch_free(batch);

    LOGI("Generated %zu bytes", output.size());
    return toByteArray(env, output);
}

JNIEXPORT jint JNICALL
Java_com_cyron_LocalAIEngine_LlamaBridge_nativeContextSize(
        JNIEnv * /*env*/, jobject /*this*/, jlong contextPtr) {
    auto * ctx = reinterpret_cast<llama_context *>(contextPtr);
    if (ctx == nullptr) return 0;
    return static_cast<jint>(llama_n_ctx(ctx));
}

JNIEXPORT void JNICALL
Java_com_cyron_LocalAIEngine_LlamaBridge_nativeFreeContext(
        JNIEnv * /*env*/, jobject /*this*/, jlong contextPtr) {
    if (contextPtr != 0) llama_free(reinterpret_cast<llama_context *>(contextPtr));
}

JNIEXPORT void JNICALL
Java_com_cyron_LocalAIEngine_LlamaBridge_nativeFreeModel(
        JNIEnv * /*env*/, jobject /*this*/, jlong modelPtr) {
    if (modelPtr != 0) llama_model_free(reinterpret_cast<llama_model *>(modelPtr));
}

}  // extern "C"
