#include <jni.h>
#include <string>
#include <memory>
#include <mutex>
#include <vector>
#include <algorithm>

#ifdef REMBRANDT_WITH_LLAMA_CPP
#include "llama.h"

struct RuntimeHandle {
    llama_model * model = nullptr;
    llama_context * context = nullptr;
    const llama_vocab * vocab = nullptr;
};

static std::once_flag backend_once;

extern "C" JNIEXPORT jlong JNICALL
Java_com_example_inference_LlamaCppInferenceRuntime_00024NativeLlamaBridge_load(
        JNIEnv * env, jobject, jstring path, jint context_size, jint threads, jint gpu_layers, jboolean use_memory_mapping) {
    std::call_once(backend_once, [] { llama_backend_init(); });
    const char * model_path = env->GetStringUTFChars(path, nullptr);
    auto handle = std::make_unique<RuntimeHandle>();

    auto model_params = llama_model_default_params();
    model_params.n_gpu_layers = std::max(0, static_cast<int>(gpu_layers));
    model_params.use_mmap = (use_memory_mapping == JNI_TRUE);
    handle->model = llama_model_load_from_file(model_path, model_params);
    env->ReleaseStringUTFChars(path, model_path);
    if (!handle->model) return 0;

    auto context_params = llama_context_default_params();
    context_params.n_ctx = static_cast<uint32_t>(std::max(512, static_cast<int>(context_size)));
    context_params.n_batch = 512;
    context_params.n_threads = std::max(2, static_cast<int>(threads));
    context_params.n_threads_batch = std::max(2, static_cast<int>(threads));
    handle->context = llama_init_from_model(handle->model, context_params);
    if (!handle->context) {
        llama_model_free(handle->model);
        return 0;
    }
    handle->vocab = llama_model_get_vocab(handle->model);
    return reinterpret_cast<jlong>(handle.release());
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_example_inference_LlamaCppInferenceRuntime_00024NativeLlamaBridge_generate(
        JNIEnv * env, jobject, jlong pointer, jstring prompt, jint max_tokens, jfloat temperature) {
    auto * handle = reinterpret_cast<RuntimeHandle *>(pointer);
    if (!handle || !handle->model || !handle->context || !handle->vocab) {
        return env->NewStringUTF("");
    }
    const char * input = env->GetStringUTFChars(prompt, nullptr);
    const int32_t input_len = static_cast<int32_t>(std::char_traits<char>::length(input));
    const llama_chat_message chat_message = {"user", input};
    const char * chat_template = llama_model_chat_template(handle->model, nullptr);
    std::string formatted;
    if (chat_template) {
        formatted.resize(std::max(1024, input_len * 4 + 256));
        int32_t formatted_size = llama_chat_apply_template(chat_template, &chat_message, 1, true, formatted.data(), static_cast<int32_t>(formatted.size()));
        if (formatted_size > static_cast<int32_t>(formatted.size())) {
            formatted.resize(static_cast<size_t>(formatted_size));
            formatted_size = llama_chat_apply_template(chat_template, &chat_message, 1, true, formatted.data(), static_cast<int32_t>(formatted.size()));
        }
        if (formatted_size > 0) formatted.resize(static_cast<size_t>(formatted_size)); else formatted.assign(input);
    } else {
        formatted.assign(input);
    }
    const char * prompt_text = formatted.c_str();
    const int32_t prompt_len = static_cast<int32_t>(formatted.size());
    std::vector<llama_token> tokens(std::max(512, prompt_len * 2 + 32));
    int32_t token_count = llama_tokenize(handle->vocab, prompt_text, prompt_len, tokens.data(),
                                         static_cast<int32_t>(tokens.size()), true, true);
    if (token_count < 0) {
        tokens.resize(static_cast<size_t>(-token_count));
        token_count = llama_tokenize(handle->vocab, prompt_text, prompt_len, tokens.data(),
                                     static_cast<int32_t>(tokens.size()), true, true);
    }
    env->ReleaseStringUTFChars(prompt, input);
    if (token_count <= 0) return env->NewStringUTF("");
    tokens.resize(static_cast<size_t>(token_count));

    llama_memory_clear(llama_get_memory(handle->context), true);
    auto batch = llama_batch_get_one(tokens.data(), token_count);
    if (llama_decode(handle->context, batch) != 0) return env->NewStringUTF("");

    auto sampler_params = llama_sampler_chain_default_params();
    llama_sampler * sampler = llama_sampler_chain_init(sampler_params);
    llama_sampler_chain_add(sampler, llama_sampler_init_top_k(40));
    llama_sampler_chain_add(sampler, llama_sampler_init_top_p(0.9f, 1));
    llama_sampler_chain_add(sampler, llama_sampler_init_temp(std::max(0.0f, temperature)));
    llama_sampler_chain_add(sampler, llama_sampler_init_dist(LLAMA_DEFAULT_SEED));

    std::string output;
    std::vector<char> piece(256);
    const int limit = std::clamp(static_cast<int>(max_tokens), 1, 1024);
    for (int i = 0; i < limit; ++i) {
        llama_token token = llama_sampler_sample(sampler, handle->context, -1);
        if (llama_vocab_is_eog(handle->vocab, token)) break;
        int piece_size = llama_token_to_piece(handle->vocab, token, piece.data(),
                                               static_cast<int32_t>(piece.size()), 0, true);
        if (piece_size < 0) {
            piece.resize(static_cast<size_t>(-piece_size));
            piece_size = llama_token_to_piece(handle->vocab, token, piece.data(),
                                               static_cast<int32_t>(piece.size()), 0, true);
        }
        if (piece_size > 0) output.append(piece.data(), static_cast<size_t>(piece_size));
        auto next_batch = llama_batch_get_one(&token, 1);
        if (llama_decode(handle->context, next_batch) != 0) break;
    }
    llama_sampler_free(sampler);
    return env->NewStringUTF(output.c_str());
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_inference_LlamaCppInferenceRuntime_00024NativeLlamaBridge_release(
        JNIEnv *, jobject, jlong pointer) {
    auto * handle = reinterpret_cast<RuntimeHandle *>(pointer);
    if (!handle) return;
    if (handle->context) llama_free(handle->context);
    if (handle->model) llama_model_free(handle->model);
    delete handle;
}
#else
extern "C" JNIEXPORT jlong JNICALL
Java_com_example_inference_LlamaCppInferenceRuntime_00024NativeLlamaBridge_load(
        JNIEnv *, jobject, jstring, jint, jint, jint, jboolean) { return -1; }
extern "C" JNIEXPORT jstring JNICALL
Java_com_example_inference_LlamaCppInferenceRuntime_00024NativeLlamaBridge_generate(
        JNIEnv * env, jobject, jlong, jstring, jint, jfloat) { return env->NewStringUTF(""); }
extern "C" JNIEXPORT void JNICALL
Java_com_example_inference_LlamaCppInferenceRuntime_00024NativeLlamaBridge_release(
        JNIEnv *, jobject, jlong) {}
#endif
