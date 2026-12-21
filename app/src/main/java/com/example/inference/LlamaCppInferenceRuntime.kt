package com.example.inference

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn

/** GGUF adapter backed by the optional llama.cpp JNI library built from native/llama. */
class LlamaCppInferenceRuntime : InferenceRuntime {
    override val descriptor = RuntimeDescriptor(
        id = "llama_cpp",
        displayName = "llama.cpp",
        supportedFormats = setOf(ModelFormat.GGUF),
        capabilities = RuntimeCapabilities(cpu = true)
    )

    @Volatile private var handle: Long = 0L
    @Volatile private var loadedBackend = "CPU"

    override suspend fun load(request: ModelLoadRequest): RuntimeLoadResult {
        require(request.format == ModelFormat.GGUF) { "llama.cpp requires a GGUF model." }
        require(request.modelPath.endsWith(".gguf", true)) { "Select a .gguf model file." }
        val started = System.nanoTime()
        unload()
        return try {
            val loaded = NativeLlamaBridge.load(
                request.modelPath,
                contextSize = 2048,
                threads = (Runtime.getRuntime().availableProcessors() - 1).coerceAtLeast(2),
                gpuLayers = 0,
                useMemoryMapping = request.useMemoryMapping
            )
            if (loaded == -1L) {
                RuntimeLoadResult(false, "Not built", (System.nanoTime() - started) / 1_000_000L, "llama.cpp is disabled in this APK. Rebuild with -PwithLlamaCpp=true.")
            } else if (loaded <= 0L) {
                RuntimeLoadResult(false, "Unavailable", (System.nanoTime() - started) / 1_000_000L, "llama.cpp could not load this GGUF model.")
            } else {
                handle = loaded
                loadedBackend = "CPU"
                RuntimeLoadResult(true, loadedBackend, (System.nanoTime() - started) / 1_000_000L)
            }
        } catch (t: UnsatisfiedLinkError) {
            RuntimeLoadResult(false, "Not built", (System.nanoTime() - started) / 1_000_000L, "llama.cpp native library is not packaged. Build with -PwithLlamaCpp=true.")
        } catch (t: Throwable) {
            RuntimeLoadResult(false, "Unavailable", (System.nanoTime() - started) / 1_000_000L, t.localizedMessage ?: "llama.cpp initialization failed")
        }
    }

    override fun generate(request: GenerationRequest): Flow<String> = flow {
        check(handle != 0L) { "llama.cpp model is not loaded." }
        emit(NativeLlamaBridge.generate(handle, request.prompt, request.maxNewTokens.coerceIn(1, 1024), request.temperature.coerceIn(0.0f, 2.0f)))
    }.flowOn(Dispatchers.IO)

    override suspend fun unload() {
        val old = handle
        handle = 0L
        if (old != 0L) runCatching { NativeLlamaBridge.release(old) }
    }

    private object NativeLlamaBridge {
        init { System.loadLibrary("rembrandt_llama_jni") }
        external fun load(path: String, contextSize: Int, threads: Int, gpuLayers: Int, useMemoryMapping: Boolean): Long
        external fun generate(handle: Long, prompt: String, maxTokens: Int, temperature: Float): String
        external fun release(handle: Long)
    }
}
