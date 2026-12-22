package com.example.inference

import kotlinx.coroutines.flow.Flow

/** Runtime-neutral boundary for on-device language-model inference. */
interface InferenceRuntime {
    val descriptor: RuntimeDescriptor
    suspend fun load(request: ModelLoadRequest): RuntimeLoadResult
    fun generate(request: GenerationRequest): Flow<String>
    suspend fun unload()
}

data class RuntimeDescriptor(
    val id: String,
    val displayName: String,
    val supportedFormats: Set<ModelFormat>,
    val capabilities: RuntimeCapabilities
)

data class RuntimeCapabilities(
    val cpu: Boolean,
    val vulkan: Boolean = false,
    val openCl: Boolean = false,
    val qualcommQnn: Boolean = false,
    val litertGpu: Boolean = false
)

enum class ModelFormat { GGUF, LITERT_LM, EXECUTORCH_PTE }

data class ModelLoadRequest(
    val modelPath: String,
    val format: ModelFormat,
    val preferAccelerator: Boolean = true,
    val maxMemoryBytes: Long? = null,
    /** Required by runtimes whose model artifact references a separate tokenizer/config file. */
    val auxiliaryPath: String? = null,
    /** llama.cpp: allow file-backed model mapping instead of eagerly reading all weights. */
    val useMemoryMapping: Boolean = true
)

data class RuntimeLoadResult(
    val loaded: Boolean,
    val selectedBackend: String,
    val initializationMillis: Long,
    val errorMessage: String? = null
)

data class GenerationRequest(
    val prompt: String,
    val maxNewTokens: Int,
    val temperature: Float,
    val taskLabel: String
)
