package com.example.ui

import com.example.BuildConfig

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.local.DeliveryMode
import com.example.data.local.RembrandtSettings
import com.example.data.local.currentDayKey
import com.example.data.local.formatTimeShort
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    settings: RembrandtSettings,
    permissionHealth: PermissionHealth,
    onRefreshPermissions: () -> Unit,
    onUpdateDigestTime: (Int, Int) -> Unit,
    onUpdateReplyMode: (DeliveryMode) -> Unit,
    onUpdateUpiMode: (DeliveryMode) -> Unit,
    onSetMonitorWhatsApp: (Boolean) -> Unit,
    onSetMonitorGmail: (Boolean) -> Unit,
    onSetMonitorMessages: (Boolean) -> Unit,
    onSetMonitorUpi: (Boolean) -> Unit,
    onSetFilterOtps: (Boolean) -> Unit,
    onTestWhatsApp: () -> Unit,
    onTestGmail: () -> Unit,
    onTestUpi: () -> Unit,
    onExportArchiveJson: suspend () -> String,
    onExportMarkdown: suspend () -> String,
    onImportArchiveJson: (String) -> Unit,
    localLlmLabel: String,
    onOpenPetrichor: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        onRefreshPermissions()
    }

    val bgLocationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) {
        onRefreshPermissions()
    }

    val exportJsonLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val payload = onExportArchiveJson()
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(payload.toByteArray())
                    }
                }
            }
        }
    }

    val exportMdLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/markdown")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val md = onExportMarkdown()
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(md.toByteArray())
                    }
                }
            }
        }
    }

    val importJsonLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val text = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                }
                if (!text.isNullOrBlank()) {
                    onImportArchiveJson(text)
                }
            }
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Column {
                Text("Memory Shield & Settings", style = MaterialTheme.typography.displaySmall)
                Text(
                    text = "Everything stays on-device by default. Grant permissions only for the triggers you want.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Petrichor On-Phone AI",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                        Text(
                            text = localLlmLabel,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                    Button(onClick = onOpenPetrichor) {
                        Text("Open Petrichor")
                    }
                }
            }
        }

        // 1. Permission Health
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Permission Health", style = MaterialTheme.typography.titleLarge)
                        TextButton(onClick = onRefreshPermissions) { Text("Recheck") }
                    }
                    PermissionRow(
                        title = "Notification Reader",
                        subtitle = "WhatsApp, Gmail & UPI capture",
                        granted = permissionHealth.notificationAccess,
                        onAction = {
                            context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                        }
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    PermissionRow(
                        title = "Background Sleep & Autostart",
                        subtitle = "Set Battery Saver to 'No restrictions' in App Info so OS doesn't kill the reader",
                        granted = true,
                        actionLabel = "App Info",
                        onAction = {
                            val appInfoIntent = Intent(
                                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                Uri.parse("package:${context.packageName}")
                            )
                            context.startActivity(appInfoIntent)
                        }
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    PermissionRow(
                        title = "Floating Overlays",
                        subtitle = "Required only for screen overlay cards (otherwise uses Heads-Up)",
                        granted = permissionHealth.overlayGranted,
                        onAction = {
                            val intent = Intent(
                                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                Uri.parse("package:${context.packageName}")
                            )
                            context.startActivity(intent)
                        }
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    PermissionRow(
                        title = "Foreground Location",
                        subtitle = "Tags notes & expenses with your current place",
                        granted = permissionHealth.foregroundLocation,
                        onAction = {
                            permLauncher.launch(
                                arrayOf(
                                    Manifest.permission.ACCESS_FINE_LOCATION,
                                    Manifest.permission.ACCESS_COARSE_LOCATION
                                )
                            )
                        }
                    )
                    if (permissionHealth.foregroundLocation && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        PermissionRow(
                            title = "Background Geofencing",
                            subtitle = "Triggers place tasks even while app is closed",
                            granted = permissionHealth.backgroundLocation,
                            onAction = {
                                bgLocationLauncher.launch(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
                            }
                        )
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    PermissionRow(
                        title = "Microphone & Alerts",
                        subtitle = "Voice memos & heads-up notifications",
                        granted = permissionHealth.microphoneGranted && permissionHealth.postNotificationsGranted,
                        onAction = {
                            val list = buildList {
                                add(Manifest.permission.RECORD_AUDIO)
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    add(Manifest.permission.POST_NOTIFICATIONS)
                                }
                            }.toTypedArray()
                            permLauncher.launch(list)
                        }
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    PermissionRow(
                        title = "SMS History Reader",
                        subtitle = "Scans past SMS for bank transactions & promotions",
                        granted = permissionHealth.readSmsGranted,
                        onAction = {
                            permLauncher.launch(arrayOf(Manifest.permission.READ_SMS))
                        }
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    PermissionRow(
                        title = "Call History for Petrichor",
                        subtitle = "Read recent incoming, outgoing and missed-call metadata locally",
                        granted = permissionHealth.readCallLogGranted,
                        onAction = { permLauncher.launch(arrayOf(Manifest.permission.READ_CALL_LOG)) }
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    PermissionRow(
                        title = "Contacts Matcher",
                        subtitle = "Matches split & mentioned names to your phonebook",
                        granted = permissionHealth.readContactsGranted,
                        onAction = {
                            permLauncher.launch(arrayOf(Manifest.permission.READ_CONTACTS))
                        }
                    )
                }
            }
        }

        // 2. Monitored Apps & Privacy
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("Captured Sources & Privacy", style = MaterialTheme.typography.titleLarge)
                    ToggleRow("WhatsApp & Business", settings.monitorWhatsApp, onSetMonitorWhatsApp)
                    ToggleRow("Gmail Inbox Notifications", settings.monitorGmail, onSetMonitorGmail)
                    ToggleRow("Messages, SMS & Telegram", settings.monitorMessages, onSetMonitorMessages)
                    ToggleRow("UPI Payment Alerts", settings.monitorUpi, onSetMonitorUpi)
                    ToggleRow("Filter out OTPs & promo spam", settings.filterOtps, onSetFilterOtps)
                }
            }
        }

        // 3. Evening Digest & Default Alert Modes
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Schedule, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(8.dp))
                        Text("Evening Local Digest Time", style = MaterialTheme.typography.titleMedium)
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(19 to 30, 20 to 30, 21 to 30, 22 to 0).forEach { (h, m) ->
                            val selected = settings.eveningDigestHour == h && settings.eveningDigestMinute == m
                            FilterChip(
                                selected = selected,
                                onClick = { onUpdateDigestTime(h, m) },
                                label = { Text("%02d:%02d".format(h, m)) }
                            )
                        }
                    }

                    Text("Default Missed-Reply Mode", style = MaterialTheme.typography.titleSmall)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        DeliveryMode.entries.forEach { mode ->
                            FilterChip(
                                selected = settings.defaultReplyMode == mode,
                                onClick = { onUpdateReplyMode(mode) },
                                label = { Text(mode.label) }
                            )
                        }
                    }

                    Text("Default UPI Split Prompt Mode", style = MaterialTheme.typography.titleSmall)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        DeliveryMode.entries.forEach { mode ->
                            FilterChip(
                                selected = settings.upiPromptMode == mode,
                                onClick = { onUpdateUpiMode(mode) },
                                label = { Text(mode.label) }
                            )
                        }
                    }
                }
            }
        }

        // 4. Test Triggers Sandbox
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Test Overlays & Alerts", style = MaterialTheme.typography.titleLarge)
                    Text(
                        text = "Verify how Rembrandt behaves without waiting for real messages or payments.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Button(
                        onClick = onTestWhatsApp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("test_whatsapp_button")
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Simulate WhatsApp Missed Reply")
                    }
                    OutlinedButton(
                        onClick = onTestGmail,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("test_gmail_button")
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Simulate Gmail Priority Email")
                    }
                    OutlinedButton(
                        onClick = onTestUpi,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("test_upi_button")
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Simulate UPI Payment & Split")
                    }
                }
            }
        }

        // 5. Local Backup & Cross-Device Export/Import
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Offline Backup & Device Transfer", style = MaterialTheme.typography.titleLarge)
                    Text(
                        text = if (settings.lastBackupAt > 0L) {
                            "Last archive exported at ${formatTimeShort(settings.lastBackupAt)}"
                        } else {
                            "Export your memories, rules, splits, and place tasks as an encrypted-safe local file to move across devices."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = { exportJsonLauncher.launch("rembrandt_backup_${currentDayKey()}.json") },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Export JSON")
                        }
                        OutlinedButton(
                            onClick = { importJsonLauncher.launch(arrayOf("application/json", "*/*")) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.FileUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Import")
                        }
                    }
                    OutlinedButton(
                        onClick = { exportMdLauncher.launch("rembrandt_journal_${currentDayKey()}.md") },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Export Today's Journal (.md)")
                    }
                }
            }
        }

        item {
            Text(
                text = "Rembrandt  •  v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 12.dp)
            )
        }
    }
}

@Composable
private fun PermissionRow(
    title: String,
    subtitle: String,
    granted: Boolean,
    actionLabel: String? = null,
    onAction: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(
            imageVector = if (granted) Icons.Rounded.CheckCircle else Icons.Rounded.WarningAmber,
            contentDescription = null,
            tint = if (granted) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.secondary
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (actionLabel != null) {
            TextButton(onClick = onAction) {
                Text(actionLabel)
            }
        } else if (granted) {
            Text(
                text = "Active",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.tertiary
            )
        } else {
            TextButton(onClick = onAction) {
                Text("Grant")
            }
        }
    }
}

@Composable
private fun ToggleRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
