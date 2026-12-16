package com.example.ui

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.media.projection.MediaProjectionManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.system.VisionCaptureService
import com.example.system.VisionSessionState

@Composable
fun VisionScreen(onAskPetrichor: (String) -> Unit = {}, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val isRunning by VisionSessionState.isRunning.collectAsState()
    val recognizedText by VisionSessionState.recognizedText.collectAsState()
    val status by VisionSessionState.status.collectAsState()

    val captureLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK && result.data != null) {
            val start = Intent(context, VisionCaptureService::class.java).apply {
                action = VisionCaptureService.ACTION_START
                putExtra(VisionCaptureService.EXTRA_RESULT_CODE, result.resultCode)
                putExtra(VisionCaptureService.EXTRA_RESULT_DATA, result.data)
            }
            ContextCompat.startForegroundService(context, start)
        } else {
            VisionSessionState.failed("Screen capture was cancelled. Nothing was captured.")
        }
    }

    Column(
        modifier = modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text("Rembrandt Vision", style = MaterialTheme.typography.headlineMedium)
            Text(
                "Assist mode reads visible screen text on this device. You remain in control and perform the actions yourself.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(if (isRunning) "Session active" else "Session stopped", style = MaterialTheme.typography.titleMedium)
                Text(status, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (!isRunning) {
                    Button(
                        onClick = {
                            val manager = context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
                            captureLauncher.launch(manager.createScreenCaptureIntent())
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Start screen understanding") }
                } else {
                    OutlinedButton(
                        onClick = {
                            context.startService(Intent(context, VisionCaptureService::class.java).apply {
                                action = VisionCaptureService.ACTION_STOP
                            })
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Stop screen capture") }
                }
            }
        }

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Live screen text preview", style = MaterialTheme.typography.titleMedium)
                Text(
                    recognizedText.ifBlank { if (isRunning) "Waiting for readable text…" else "Start a session to inspect screen text." },
                    style = MaterialTheme.typography.bodySmall
                )
                if (recognizedText.isNotBlank()) {
                    TextButton(onClick = { VisionSessionState.clearText() }) {
                        Text("Clear captured text")
                    }
                }
            }
        }

        if (recognizedText.isNotBlank()) {
            Button(
                onClick = {
                    onAskPetrichor(
                        "Analyze the following text captured from my screen. Summarize what matters and suggest next steps, but do not take actions.\\n\\n" +
                            recognizedText.take(4000)
                    )
                },
                modifier = Modifier.fillMaxWidth()
            ) { Text("Ask Petrichor about this screen") }
        }

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Privacy and control", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Android asks for screen-capture consent each time a session starts. A persistent notification remains visible while capture is active. Frames are processed in memory for on-device OCR and are not saved or uploaded by this feature. Stop the session at any time.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    "This build provides screen understanding only. It does not tap controls, send messages, submit forms or perform purchases automatically.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
