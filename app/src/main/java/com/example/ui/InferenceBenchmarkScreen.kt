package com.example.ui

import android.app.ActivityManager
import android.content.Context
import android.net.Uri
import android.os.Debug
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.inference.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

private data class RuntimeBenchmarkResult(
    val runtime: String, val model: String, val backend: String,
    val loadMs: Long, val firstChunkMs: Long, val generationMs: Long,
    val estimatedTokensPerSecond: Double, val pssDeltaMb: Int,
    val availableRamDeltaMb: Long, val output: String, val error: String? = null
)

@Composable
fun InferenceBenchmarkScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val registry = remember { InferenceRuntimeRegistry(context) }
    val results = remember { mutableStateListOf<RuntimeBenchmarkResult>() }
    val profile = remember { AndroidDeviceProfile.capture(context) }
    val installedLiteRtModels = remember {
        File(context.filesDir, "local_models").listFiles()
            ?.filter { it.isFile && it.name.endsWith(".litertlm", ignoreCase = true) }
            .orEmpty()
    }
    var runtimeId by remember { mutableStateOf("litert") }
    var modelPath by remember { mutableStateOf("") }
    var tokenizerPath by remember { mutableStateOf("") }
    var preferGpu by remember { mutableStateOf(true) }
    var useMemoryMapping by remember { mutableStateOf(true) }
    var running by remember { mutableStateOf(false) }
    var importing by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf<String?>(null) }

    val modelPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            importing = true
            status = "Copying model into Rembrandt storage…"
            scope.launch {
                try {
                    modelPath = withContext(Dispatchers.IO) { copyBenchmarkAsset(context, uri) }
                    status = "Model imported."
                } catch (t: Throwable) {
                    status = t.localizedMessage ?: "Model import failed."
                } finally { importing = false }
            }
        }
    }
    val tokenizerPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            importing = true
            status = "Copying tokenizer into Rembrandt storage…"
            scope.launch {
                try {
                    tokenizerPath = withContext(Dispatchers.IO) { copyBenchmarkAsset(context, uri) }
                    status = "Tokenizer imported."
                } catch (t: Throwable) {
                    status = t.localizedMessage ?: "Tokenizer import failed."
                } finally { importing = false }
            }
        }
    }
    val format = when (runtimeId) {
        "llama_cpp" -> ModelFormat.GGUF
        "executorch" -> ModelFormat.EXECUTORCH_PTE
        else -> ModelFormat.LITERT_LM
    }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text("Inference Lab", style = MaterialTheme.typography.headlineMedium)
        Text("Run the same prompt on each local runtime and compare measurements from this phone.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        Card {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text("Device profile", style = MaterialTheme.typography.titleMedium)
                Text("${profile.manufacturer} ${profile.model}")
                Text("SoC: ${profile.socModel.ifBlank { profile.hardware }} · Android API ${profile.androidApi}")
                Text("RAM: ${profile.totalMemoryBytes / 1_073_741_824L} GB total · ${profile.availableMemoryBytes / 1_073_741_824L} GB available")
                Text("ABI: ${profile.supportedAbis.joinToString()}", style = MaterialTheme.typography.bodySmall)
            }
        }
        Text("Runtime", style = MaterialTheme.typography.titleMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(runtimeId == "litert", { runtimeId = "litert" }, label = { Text("LiteRT") })
            FilterChip(runtimeId == "llama_cpp", { runtimeId = "llama_cpp" }, label = { Text("llama.cpp") })
            FilterChip(runtimeId == "executorch", { runtimeId = "executorch" }, label = { Text("ExecuTorch") })
        }
        Text(
            when (runtimeId) {
                "llama_cpp" -> "GGUF · CPU baseline. Build with -PwithLlamaCpp=true."
                "executorch" -> "PTE + tokenizer.model · XNNPACK CPU. Android LLM API is experimental."
                else -> "LiteRT-LM · .litertlm · GPU with CPU fallback."
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (runtimeId == "litert" && installedLiteRtModels.isNotEmpty()) {
            Text("Installed LiteRT models", style = MaterialTheme.typography.titleSmall)
            installedLiteRtModels.forEach { file ->
                TextButton(onClick = { modelPath = file.absolutePath }, enabled = !running && !importing) {
                    Text(file.name)
                }
            }
        }
        OutlinedTextField(modelPath, { modelPath = it }, Modifier.fillMaxWidth(), label = { Text("Model file path") }, singleLine = true)
        Button(onClick = { modelPicker.launch(arrayOf("*/*")) }, enabled = !running && !importing, modifier = Modifier.fillMaxWidth()) {
            Text("Choose model file")
        }
        if (runtimeId == "executorch") {
            OutlinedTextField(tokenizerPath, { tokenizerPath = it }, Modifier.fillMaxWidth(), label = { Text("Tokenizer file path") }, singleLine = true)
            Button(onClick = { tokenizerPicker.launch(arrayOf("*/*")) }, enabled = !running, modifier = Modifier.fillMaxWidth()) {
                Text("Choose tokenizer.model")
            }
        }
        if (runtimeId == "llama_cpp") {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Memory-map GGUF weights")
                Switch(useMemoryMapping, { useMemoryMapping = it }, enabled = !running && !importing)
            }
            Text("Enabled: model weights are file-backed and paged by Android. Disabled: llama.cpp reads model data without mmap. Storage-backed paging can reduce eager RAM use but may lower speed.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (runtimeId == "litert") {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Prefer GPU with CPU fallback")
                Switch(preferGpu, { preferGpu = it }, enabled = !running && !importing)
            }
        }
        Button(
            onClick = {
                running = true
                status = "Loading model and running benchmark…"
                scope.launch {
                    val result = withContext(Dispatchers.IO) {
                        runCatching {
                            val runtime = registry.create(runtimeId)
                            try {
                                val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
                                val before = ActivityManager.MemoryInfo().also(am::getMemoryInfo).availMem
                                val load = runtime.load(ModelLoadRequest(
                                    modelPath = modelPath.trim(),
                                    format = format,
                                    preferAccelerator = runtimeId == "litert" && preferGpu,
                                    auxiliaryPath = tokenizerPath.takeIf { runtimeId == "executorch" },
                                    useMemoryMapping = runtimeId == "llama_cpp" && useMemoryMapping
                                ))
                                if (!load.loaded) {
                                    return@runCatching RuntimeBenchmarkResult(runtime.descriptor.displayName, File(modelPath).name, load.selectedBackend, load.initializationMillis, 0, 0, 0.0, 0, 0, "", load.errorMessage)
                                }
                                val debug = Debug.MemoryInfo()
                                Debug.getMemoryInfo(debug)
                                val pssBefore = debug.totalPss
                                val started = System.nanoTime()
                                var firstChunk = 0L
                                val output = StringBuilder()
                                runtime.generate(GenerationRequest(
                                    prompt = "Explain in three concise bullet points how an on-device assistant should distinguish a verified fact from an inference.",
                                    maxNewTokens = 160,
                                    temperature = 0.2f,
                                    taskLabel = "benchmark"
                                )).collect { chunk ->
                                    if (firstChunk == 0L) firstChunk = (System.nanoTime() - started) / 1_000_000L
                                    output.append(chunk)
                                }
                                val generationMs = ((System.nanoTime() - started) / 1_000_000L).coerceAtLeast(1L)
                                Debug.getMemoryInfo(debug)
                                val after = ActivityManager.MemoryInfo().also(am::getMemoryInfo).availMem
                                val estimatedTokens = (output.length / 4.0).coerceAtLeast(1.0)
                                RuntimeBenchmarkResult(
                                    runtime.descriptor.displayName, File(modelPath).name, load.selectedBackend,
                                    load.initializationMillis, firstChunk, generationMs,
                                    estimatedTokens / (generationMs / 1000.0),
                                    (debug.totalPss - pssBefore).coerceAtLeast(0) / 1024,
                                    (before - after) / (1024L * 1024L), output.toString()
                                )
                            } finally { runtime.unload() }
                        }.getOrElse { e ->
                            RuntimeBenchmarkResult(runtimeId, File(modelPath).name, "Error", 0, 0, 0, 0.0, 0, 0, "", e.localizedMessage ?: "Benchmark failed.")
                        }
                    }
                    results.add(0, result)
                    status = result.error ?: "Benchmark completed."
                    running = false
                }
            },
            enabled = !running && !importing && modelPath.isNotBlank() && (runtimeId != "executorch" || tokenizerPath.isNotBlank()),
            modifier = Modifier.fillMaxWidth()
        ) {
            if (running) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp) else Text("Run benchmark")
        }
        status?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
        if (results.isNotEmpty()) {
            Text("Results", style = MaterialTheme.typography.titleLarge)
            Text("Tokens/sec is estimated from output characters ÷ 4. First chunk is not token-level TTFT for the current llama.cpp bridge.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            results.forEach { item ->
                Card {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text(item.runtime, style = MaterialTheme.typography.titleMedium)
                        Text(item.model, style = MaterialTheme.typography.bodySmall)
                        Text("Backend: ${item.backend}")
                        if (item.error != null) Text(item.error, color = MaterialTheme.colorScheme.error)
                        else {
                            Text("Load: ${item.loadMs} ms · First chunk: ${item.firstChunkMs} ms")
                            Text("Generation: ${item.generationMs} ms · ~${String.format(Locale.US, "%.1f", item.estimatedTokensPerSecond)} tokens/s")
                            Text("PSS delta: ${item.pssDeltaMb} MB · Available RAM delta: ${item.availableRamDeltaMb} MB")
                            Text(item.output.take(900), style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }
        Text("Use the same model family, quantization, prompt, context length and background-app conditions before comparing runtimes. LiteRT, GGUF and PTE artifacts are not interchangeable.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

private fun copyBenchmarkAsset(context: Context, uri: Uri): String {
    val dir = File(context.filesDir, "inference_models").apply { mkdirs() }
    val displayName = context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
        if (cursor.moveToFirst()) cursor.getString(0) else null
    }
    val rawName = displayName?.takeIf { it.isNotBlank() }
        ?: uri.lastPathSegment?.substringAfterLast('/')?.substringAfterLast(':')
        ?: "model.bin"
    val safeName = rawName.replace(Regex("[^A-Za-z0-9._-]"), "_").ifBlank { "model.bin" }
    val target = File(dir, safeName)
    context.contentResolver.openInputStream(uri)?.use { input ->
        target.outputStream().use { output -> input.copyTo(output) }
    } ?: error("Unable to read selected file.")
    return target.absolutePath
}
