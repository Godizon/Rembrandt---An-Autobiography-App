package com.example.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.OfflineBolt
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import kotlinx.coroutines.delay
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.formatTimeShort
import com.example.domain.LocalModelPreset
import com.example.domain.PetrichorMemoryContext
import com.example.system.LocalLlmStatus
import java.util.Locale

private val quickPrompts = listOf(
    "How much did I spend this month?",
    "Who haven't I replied to?",
    "Who owes me on splits?",
    "Summarize my day",
    "What are my place errands?"
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PetrichorScreen(
    messages: List<PetrichorChatMessage>,
    llmStatus: LocalLlmStatus,
    onNavigateBack: () -> Unit,
    onEnsureModelLoaded: () -> Unit,
    onSendMessage: (String) -> Unit,
    onStopGeneration: () -> Unit,
    onResetChat: () -> Unit,
    onDownloadPreset: (LocalModelPreset) -> Unit,
    onCancelDownload: () -> Unit,
    onImportModelUri: (Uri) -> Unit,
    onLoadModel: (String) -> Unit,
    onUnloadModel: () -> Unit,
    onSetPreferGpu: (Boolean) -> Unit,
    onDeleteModel: (String) -> Unit,
    startVoiceOnOpen: Boolean = false,
    onAssistantVoiceStarted: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val imeVisible = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    var inputText by remember { mutableStateOf("") }
    var showModelSheet by remember { mutableStateOf(false) }
    var speakingMessageId by remember { mutableStateOf<String?>(null) }
    var ttsReady by remember { mutableStateOf(false) }
    var isListening by remember { mutableStateOf(false) }
    var speechRecognizer by remember { mutableStateOf<SpeechRecognizer?>(null) }
    var speechStatus by remember { mutableStateOf<String?>(null) }
    val speechPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) speechRecognizer = startLocalEnglishRecognition(context, { isListening = it }, { inputText = it }, { speechStatus = it })
        else speechStatus = "Microphone permission is required for voice typing."
    }
    val listState = rememberLazyListState()

    // Voice status is transient feedback, not a permanent line in the composer.
    LaunchedEffect(speechStatus) {
        val status = speechStatus ?: return@LaunchedEffect
        delay(if (status.contains("ready", ignoreCase = true)) 2_000L else 5_000L)
        if (speechStatus == status) speechStatus = null
    }

    val tts = remember {
        var engine: TextToSpeech? = null
        engine = TextToSpeech(context.applicationContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                engine?.language = Locale.getDefault()
                ttsReady = true
            }
        }
        engine
    }

    DisposableEffect(Unit) {
        onDispose {
            runCatching {
                tts.stop()
                tts.shutdown()
            }
        }
    }

    LaunchedEffect(Unit) {
        onEnsureModelLoaded()
    }

    LaunchedEffect(startVoiceOnOpen) {
        if (startVoiceOnOpen) {
            onAssistantVoiceStarted()
            val hasMicPermission = ContextCompat.checkSelfPermission(
                context, Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
            if (hasMicPermission) {
                speechRecognizer = startLocalEnglishRecognition(
                    context,
                    { isListening = it },
                    { inputText = it },
                    { speechStatus = it }
                )
            } else {
                speechPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            }
        }
    }

    // Only react to a new message, never to every streamed token. Scrolling on
    // every token repeatedly retargets the animation and makes the transcript jitter.
    LaunchedEffect(messages.lastOrNull()?.id) {
        if (messages.isNotEmpty()) {
            val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1
            val wasNearBottom = lastVisible >= listState.layoutInfo.totalItemsCount - 2
            if (wasNearBottom || listState.layoutInfo.totalItemsCount <= 1) {
                listState.animateScrollToItem(messages.lastIndex)
            }
        }
    }

    val modelPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            onImportModelUri(uri)
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize().imePadding(),
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                title = {
                    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                        Text("MEMORY STUDIO · ASSISTANT", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.tertiary)
                        Text("Petrichor", style = MaterialTheme.typography.titleLarge)
                        Text(
                            text = if (llmStatus.isLoaded) {
                                "${llmStatus.activeModelName} · ${llmStatus.activeBackendLabel}"
                            } else if (llmStatus.isLoading) {
                                llmStatus.activeBackendLabel
                            } else {
                                "Instant Local Memory (Free & Offline)"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                },
                actions = {
                    AssistChip(
                        onClick = { showModelSheet = true },
                        label = {
                            Text(
                                text = if (llmStatus.isLoaded) "LLM Active" else "Local LLM",
                                maxLines = 1
                            )
                        },
                        leadingIcon = {
                            if (llmStatus.isLoading || llmStatus.downloadProgress != null) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Icon(Icons.Rounded.Memory, contentDescription = null, modifier = Modifier.size(16.dp))
                            }
                        },
                        modifier = Modifier.testTag("petrichor_model_manager_chip")
                    )
                    IconButton(onClick = onResetChat) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "New Petrichor chat")
                    }
                }
            )
        }
    ) { innerPadding ->
        Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            if (!llmStatus.isLoaded && llmStatus.downloadProgress == null) {
                Surface(
                    onClick = { showModelSheet = true },
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    shape = MaterialTheme.shapes.medium,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            Icons.Rounded.OfflineBolt,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (llmStatus.installedModels.isEmpty()) {
                                    "Upgrade to Full On-Phone LLM (Free)"
                                } else {
                                    "Load Downloaded .litertlm Brain"
                                },
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                            Text(
                                text = if (llmStatus.installedModels.isEmpty()) {
                                    "Selected primary model: Qwen3.5 4B Mixed INT4 (~2.75 GB). Runs locally with the existing LiteRT-LM engine."
                                } else {
                                    "Tap to load ${llmStatus.installedModels.first().displayName} into on-device memory."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                    }
                }
            }

            llmStatus.downloadProgress?.let { dl ->
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = MaterialTheme.shapes.medium,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(dl.statusText, style = MaterialTheme.typography.labelLarge)
                            TextButton(onClick = onCancelDownload) {
                                Text("Cancel")
                            }
                        }
                        if (dl.totalBytes > 0L) {
                            LinearProgressIndicator(
                                progress = { dl.progressFraction },
                                modifier = Modifier.fillMaxWidth()
                            )
                        } else {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        }
                    }
                }
            }

            llmStatus.errorMessage?.let { err ->
                Text(
                    text = err,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                )
            }

            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(messages, key = { it.id }) { msg ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = if (msg.isUser) Arrangement.End else Arrangement.Start
                    ) {
                        Surface(
                            color = if (msg.isUser) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant
                            },
                            contentColor = if (msg.isUser) {
                                MaterialTheme.colorScheme.onPrimary
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                            shape = RoundedCornerShape(
                                topStart = 18.dp,
                                topEnd = 18.dp,
                                bottomStart = if (msg.isUser) 18.dp else 4.dp,
                                bottomEnd = if (msg.isUser) 4.dp else 18.dp
                            ),
                            border = if (msg.isUser) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier
                                .fillMaxWidth(0.84f)
                                .widthIn(max = 560.dp)
                                .then(if (msg.isStreaming) Modifier else Modifier.animateContentSize())
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = if (msg.isStreaming && msg.text.isBlank()) "Gathering the thread…" else msg.text,
                                    style = MaterialTheme.typography.bodyMedium
                                )
                                if (msg.isStreaming) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(7.dp), verticalAlignment = Alignment.CenterVertically) {
                                        CircularProgressIndicator(modifier = Modifier.size(12.dp), strokeWidth = 1.7.dp)
                                        Text("Thinking on this device", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.tertiary)
                                    }
                                }
                                if (!msg.isUser) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = buildString {
                                                append(msg.sourceTag.ifBlank { "On-Device" })
                                                append(" · ")
                                                append(formatTimeShort(msg.timestamp))
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.weight(1f),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (!msg.isStreaming && ttsReady && msg.text.isNotBlank()) {
                                            IconButton(
                                                onClick = {
                                                    if (speakingMessageId == msg.id) {
                                                        tts.stop()
                                                        speakingMessageId = null
                                                    } else {
                                                        speakingMessageId = msg.id
                                                        tts.speak(msg.text, TextToSpeech.QUEUE_FLUSH, null, msg.id)
                                                    }
                                                },
                                                modifier = Modifier
                                            ) {
                                                Icon(
                                                    imageVector = if (speakingMessageId == msg.id) {
                                                        Icons.Rounded.Stop
                                                    } else {
                                                        Icons.AutoMirrored.Rounded.VolumeUp
                                                    },
                                                    contentDescription = "Speak reply on device",
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (!imeVisible) LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(quickPrompts) { prompt ->
                    AssistChip(
                        onClick = {
                            if (!llmStatus.isGenerating) {
                                onSendMessage(prompt)
                            }
                        },
                        label = { Text(prompt, maxLines = 1) }
                    )
                }
            }

            Surface(
                tonalElevation = 2.dp,
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    speechStatus?.let { status ->
                        Text(
                            status,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 6.dp)
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = inputText,
                            onValueChange = { inputText = it },
                            placeholder = { Text("Ask Petrichor anything offline...") },
                            maxLines = 3,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("petrichor_input_field")
                        )
                        IconButton(
                            onClick = {
                                if (isListening) {
                                    speechRecognizer?.cancel()
                                    speechRecognizer?.destroy()
                                    speechRecognizer = null
                                    isListening = false
                                    speechStatus = "Listening stopped."
                                } else if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                                    speechRecognizer = startLocalEnglishRecognition(context, { isListening = it }, { inputText = it }, { speechStatus = it })
                                } else speechPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            },
                            enabled = !llmStatus.isGenerating
                        ) {
                            Icon(
                                imageVector = if (isListening) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                                contentDescription = if (isListening) "Stop voice typing" else "Start offline English voice typing"
                            )
                        }
                        if (llmStatus.isGenerating) {
                            Button(
                                onClick = onStopGeneration,
                                modifier = Modifier.testTag("petrichor_stop_button")
                            ) {
                                Icon(Icons.Rounded.Stop, contentDescription = "Stop generating")
                            }
                        } else {
                            Button(
                                onClick = {
                                    val text = inputText.trim()
                                    if (text.isNotBlank()) {
                                        inputText = ""
                                        onSendMessage(text)
                                    }
                                },
                                enabled = inputText.isNotBlank(),
                                modifier = Modifier.testTag("petrichor_send_button")
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "Send to Petrichor")
                            }
                        }
                    }
                }
            }
        }

        if (llmStatus.isLoading) {
            val reducedMotion = rememberReducedMotion()
            val pulse = if (reducedMotion) {
                1f
            } else {
                val transition = rememberInfiniteTransition(label = "petrichor-warming")
                val value by transition.animateFloat(
                    initialValue = 0.9f,
                    targetValue = 1.08f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(durationMillis = 850),
                        repeatMode = RepeatMode.Reverse
                    ),
                    label = "petrichor-pulse"
                )
                value
            }
            Surface(
                color = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                shape = RoundedCornerShape(16.dp),
                tonalElevation = 4.dp,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(horizontal = 16.dp, vertical = 12.dp)
                    .fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size((22f * pulse).dp)
                    )
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "Waking Petrichor locally…",
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            text = "You can still read your messages while the on-device model warms up.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                    CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
                }
            }
        }
        }
    }

    if (showModelSheet) {
        LocalModelManagerSheet(
            status = llmStatus,
            onDownloadPreset = onDownloadPreset,
            onCancelDownload = onCancelDownload,
            onPickLocalFile = {
                modelPickerLauncher.launch(arrayOf("*/*"))
            },
            onLoadModel = onLoadModel,
            onUnloadModel = onUnloadModel,
            onSetPreferGpu = onSetPreferGpu,
            onDeleteModel = onDeleteModel,
            onDismiss = { showModelSheet = false }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun LocalModelManagerSheet(
    status: LocalLlmStatus,
    onDownloadPreset: (LocalModelPreset) -> Unit,
    onCancelDownload: () -> Unit,
    onPickLocalFile: () -> Unit,
    onLoadModel: (String) -> Unit,
    onUnloadModel: () -> Unit,
    onSetPreferGpu: (Boolean) -> Unit,
    onDeleteModel: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text("Petrichor On-Phone Brains", style = MaterialTheme.typography.headlineSmall)
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close")
                }
            }

            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant,
                shape = MaterialTheme.shapes.medium,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Text(
                    text = "Powered by Google LiteRT-LM on your phone's processor/GPU. Completely free, zero API keys, zero cloud servers. Downloaded weights live privately inside Rembrandt storage and can be deleted anytime.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(12.dp)
                )
            }

            Text("Hardware Accelerator", style = MaterialTheme.typography.titleSmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = status.preferGpu,
                    onClick = { onSetPreferGpu(true) },
                    label = { Text("GPU + CPU Fallback (Faster)") }
                )
                FilterChip(
                    selected = !status.preferGpu,
                    onClick = { onSetPreferGpu(false) },
                    label = { Text("CPU Only (Safest)") }
                )
            }

            if (status.isLoaded) {
                OutlinedButton(
                    onClick = onUnloadModel,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Unload ${status.activeModelName} from RAM")
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Text("Recommended Free Open-Weight Models", style = MaterialTheme.typography.titleMedium)
            Text("Qwen3.5 4B Mixed INT4 is the selected primary model. It is memory-intensive on an 8 GB phone; keep GPU + CPU fallback enabled and use Qwen3 0.6B if memory pressure or load failures occur.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

            PetrichorMemoryContext.presets.forEach { preset ->
                val installed = status.installedModels.firstOrNull { it.fileName == preset.fileName }
                val isDownloadingThis = status.downloadProgress?.presetId == preset.id
                val isActive = installed != null && status.activeModelPath == installed.absolutePath && status.isLoaded

                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("${preset.name} (${preset.sizeLabel})", style = MaterialTheme.typography.titleSmall)
                            if (isActive) {
                                Icon(
                                    Icons.Rounded.CheckCircle,
                                    contentDescription = "Active",
                                    tint = MaterialTheme.colorScheme.tertiary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        Text(
                            text = preset.summary,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (isDownloadingThis) {
                            status.downloadProgress?.let { dl ->
                                Text(dl.statusText, style = MaterialTheme.typography.labelSmall)
                                if (dl.totalBytes > 0L) {
                                    LinearProgressIndicator(progress = { dl.progressFraction }, modifier = Modifier.fillMaxWidth())
                                } else {
                                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                                }
                            }
                            OutlinedButton(onClick = onCancelDownload) {
                                Text("Cancel Download")
                            }
                        } else if (installed != null) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Button(
                                    onClick = { onLoadModel(installed.absolutePath) },
                                    enabled = !isActive && !status.isLoading
                                ) {
                                    Text(
                                        when {
                                            isActive -> "Active (${status.activeBackendLabel})"
                                            status.isLoading -> "Loading…"
                                            else -> "Load into RAM"
                                        }
                                    )
                                }
                                IconButton(onClick = { onDeleteModel(installed.absolutePath) }) {
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete model file")
                                }
                            }
                        } else {
                            Button(
                                onClick = { onDownloadPreset(preset) },
                                enabled = status.downloadProgress == null
                            ) {
                                Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Download ${preset.sizeLabel}")
                            }
                        }
                    }
                }
            }

            val customModels = status.installedModels.filter { model ->
                PetrichorMemoryContext.presets.none { it.fileName == model.fileName }
            }
            if (customModels.isNotEmpty()) {
                Text("Imported Models", style = MaterialTheme.typography.titleMedium)
                customModels.forEach { custom ->
                    val isActive = status.activeModelPath == custom.absolutePath && status.isLoaded
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = MaterialTheme.shapes.small,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(custom.displayName, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = "${custom.sizeBytes / (1024 * 1024)} MB",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Button(
                                onClick = { onLoadModel(custom.absolutePath) },
                                enabled = !isActive && !status.isLoading
                            ) {
                                Text(if (isActive) "Active" else "Load")
                            }
                            IconButton(onClick = { onDeleteModel(custom.absolutePath) }) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete custom model")
                            }
                        }
                    }
                }
            }

            OutlinedButton(
                onClick = onPickLocalFile,
                enabled = status.downloadProgress == null,
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Import .litertlm File From Phone Storage")
            }
        }
    }
}

private fun startLocalEnglishRecognition(
    context: android.content.Context,
    onListening: (Boolean) -> Unit,
    onText: (String) -> Unit,
    onStatus: (String?) -> Unit
): SpeechRecognizer? {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || !SpeechRecognizer.isOnDeviceRecognitionAvailable(context)) {
        onStatus("On-device English speech recognition isn't available on this phone. No cloud fallback was used.")
        return null
    }
    try {
        val recognizer = SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
        recognizer.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) { onListening(true); onStatus("Listening in English on this device…") }
            override fun onBeginningOfSpeech() = Unit
            override fun onRmsChanged(rmsdB: Float) = Unit
            override fun onBufferReceived(buffer: ByteArray?) = Unit
            override fun onEndOfSpeech() { onListening(false); onStatus("Transcribing on this device…") }
            override fun onError(error: Int) {
                onListening(false)
                val message = when (error) {
                    13 -> "Offline English speech data isn't installed or ready. Download English offline speech recognition in your phone's system speech settings, then retry."
                    12 -> "This speech service doesn't support English (India). Choose the English (India) language pack in system speech settings."
                    9 -> "Microphone permission is missing. Allow microphone access and retry."
                    8 -> "Speech recognition is busy. Wait a moment and retry."
                    6, 7 -> "I couldn't hear clear speech. Try again in a quieter place."
                    else -> "Speech recognition failed (error $error). Check the system speech service and retry."
                }
                onStatus(message)
                recognizer.destroy()
            }
            override fun onResults(results: Bundle?) {
                onListening(false)
                val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                if (!text.isNullOrBlank()) { onText(text); onStatus("English (India) transcription ready.") }
                else onStatus("No speech was recognised. Try again.")
                recognizer.destroy()
            }
            override fun onPartialResults(partialResults: Bundle?) {
                val partial = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                if (!partial.isNullOrBlank()) onText(partial)
            }
            override fun onEvent(eventType: Int, params: Bundle?) = Unit
        })
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-IN")
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "en-IN")
            putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        }
        recognizer.startListening(intent)
        return recognizer
    } catch (error: Exception) {
        onListening(false)
        onStatus("Could not start on-device voice typing: " + (error.localizedMessage ?: "speech service unavailable"))
        return null
    }
}
