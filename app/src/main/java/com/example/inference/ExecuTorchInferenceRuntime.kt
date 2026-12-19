package com.example.inference

import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import org.pytorch.executorch.extension.llm.LlmGenerationConfig
import org.pytorch.executorch.extension.llm.LlmModule
import org.pytorch.executorch.extension.llm.LlmCallback

/**
 * ExecuTorch LLM adapter. Requires a matching .pte export and tokenizer.model.
 * The upstream Android LLM Java API is experimental; keep this adapter isolated.
 */
class ExecuTorchInferenceRuntime : InferenceRuntime {
    override val descriptor = RuntimeDescriptor(
        id = "executorch",
        displayName = "ExecuTorch",
        supportedFormats = setOf(ModelFormat.EXECUTORCH_PTE),
        capabilities = RuntimeCapabilities(cpu = true, vulkan = false)
    )

    @Volatile private var module: LlmModule? = null

    override suspend fun load(request: ModelLoadRequest): RuntimeLoadResult {
        require(request.format == ModelFormat.EXECUTORCH_PTE) { "ExecuTorch requires a .pte model." }
        val tokenizer = request.auxiliaryPath?.takeIf { it.isNotBlank() }
            ?: return RuntimeLoadResult(false, "Unavailable", 0, "Select the tokenizer.model file as well.")
        require(request.modelPath.endsWith(".pte", true)) { "Select an ExecuTorch .pte model." }
        val started = System.nanoTime()
        return try {
            unload()
            val candidate = LlmModule(request.modelPath, tokenizer, 0.35f)
            val status = candidate.load()
            if (status != 0) {
                candidate.stop()
                RuntimeLoadResult(false, "XNNPACK / CPU", (System.nanoTime() - started) / 1_000_000L, "ExecuTorch load returned status $status")
            } else {
                module = candidate
                RuntimeLoadResult(true, "XNNPACK / CPU", (System.nanoTime() - started) / 1_000_000L)
            }
        } catch (t: Throwable) {
            RuntimeLoadResult(false, "Unavailable", (System.nanoTime() - started) / 1_000_000L, t.localizedMessage ?: "ExecuTorch initialization failed")
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    override fun generate(request: GenerationRequest): Flow<String> = callbackFlow {
        val active = module ?: run {
            close(IllegalStateException("ExecuTorch model is not loaded."))
            return@callbackFlow
        }
        val config = LlmGenerationConfig.create()
            .seqLen(2048)
            .maxNewTokens(request.maxNewTokens.coerceIn(1, 1024))
            .temperature(request.temperature.coerceIn(0.0f, 2.0f))
            .echo(false)
            .build()
        val worker = launch(Dispatchers.IO) {
            try {
                active.generate(request.prompt, config, object : LlmCallback {
                    override fun onResult(token: String) {
                        trySend(token)
                    }
                    override fun onStats(statsJson: String) = Unit
                    override fun onError(errorCode: Int, message: String) {
                        close(IllegalStateException("ExecuTorch error $errorCode: $message"))
                    }
                })
                close()
            } catch (t: Throwable) {
                close(t)
            }
        }
        awaitClose {
            active.stop()
            worker.cancel()
        }
    }

    override suspend fun unload() {
        module?.let { runCatching { it.stop() }; runCatching { it.resetContext() } }
        module = null
    }
}
