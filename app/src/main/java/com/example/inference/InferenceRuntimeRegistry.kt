package com.example.inference

import android.content.Context

/** Creates fresh, isolated adapters. Only one model should be resident during comparisons. */
class InferenceRuntimeRegistry(context: Context) {
    private val appContext = context.applicationContext

    fun create(runtimeId: String): InferenceRuntime = when (runtimeId) {
        "litert" -> LiteRtInferenceRuntime(appContext.cacheDir.path)
        "llama_cpp" -> LlamaCppInferenceRuntime()
        "executorch" -> ExecuTorchInferenceRuntime()
        else -> error("Unknown inference runtime: $runtimeId")
    }
}
