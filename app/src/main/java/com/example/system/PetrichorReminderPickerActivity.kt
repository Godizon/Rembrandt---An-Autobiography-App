package com.example.system

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DatePickerState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.data.local.RembrandtRepository
import com.example.domain.MessageDateTimeInference
import com.example.ui.theme.RembrandtTheme
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class PetrichorReminderPickerActivity : ComponentActivity() {
    private val activityScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    @OptIn(ExperimentalMaterial3Api::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val messageText = intent.getStringExtra(EXTRA_MESSAGE_TEXT).orEmpty()
        val sourceId = intent.getStringExtra(EXTRA_SOURCE_ID).orEmpty()
        val sourceApp = intent.getStringExtra(EXTRA_SOURCE_APP).orEmpty()
        val title = intent.getStringExtra(EXTRA_EVENT_TITLE).orEmpty()
            .ifBlank { messageText.lineSequence().firstOrNull().orEmpty().take(120) }
            .ifBlank { "A moment to remember" }
        val suppliedAt = intent.getLongExtra(EXTRA_DETECTED_AT, 0L)
        if (messageText.isBlank()) {
            finish()
            return
        }
        val inference = MessageDateTimeInference.infer(messageText)
        val initialAt = suppliedAt.takeIf { it > System.currentTimeMillis() }
            ?: inference?.timestampMillis
            ?: Calendar.getInstance().apply {
                add(Calendar.DAY_OF_YEAR, 1)
                set(Calendar.HOUR_OF_DAY, 9)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }.timeInMillis

        setContent {
            RembrandtTheme {
                ReminderMomentPicker(
                    title = title,
                    message = messageText,
                    initialAt = initialAt,
                    inferredPhrase = inference?.matchedPhrase,
                    hasInference = suppliedAt > System.currentTimeMillis() || inference != null,
                    onCancel = { finish() },
                    onConfirm = { triggerAt ->
                        saveReminder(title, messageText, sourceId, sourceApp, triggerAt)
                    }
                )
            }
        }
    }

    private fun saveReminder(title: String, messageText: String, sourceId: String, sourceApp: String, triggerAt: Long) {
        PetrichorReminderScheduler.schedule(
            applicationContext,
            ScheduledPetrichorReminder(UUID.randomUUID().toString(), title, triggerAt)
        )
        activityScope.launch {
            withContext(Dispatchers.IO) {
                RembrandtRepository(applicationContext).saveConfirmedEventFromNotification(
                    sourceId = sourceId,
                    title = title,
                    details = messageText,
                    sourceApp = sourceApp,
                    startAt = triggerAt
                )
            }
            Toast.makeText(this@PetrichorReminderPickerActivity, "Saved to your reminders.", Toast.LENGTH_SHORT).show()
            finish()
        }
    }

    override fun onDestroy() {
        activityScope.cancel()
        super.onDestroy()
    }

    companion object {
        const val EXTRA_MESSAGE_TEXT = "picker_message_text"
        const val EXTRA_SOURCE_ID = "picker_source_id"
        const val EXTRA_SOURCE_APP = "picker_source_app"
        const val EXTRA_EVENT_TITLE = "picker_event_title"
        const val EXTRA_DETECTED_AT = "picker_detected_at"
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReminderMomentPicker(
    title: String,
    message: String,
    initialAt: Long,
    inferredPhrase: String?,
    hasInference: Boolean,
    onCancel: () -> Unit,
    onConfirm: (Long) -> Unit
) {
    val initial = remember(initialAt) { Calendar.getInstance().apply { timeInMillis = initialAt } }
    val utcDateMillis = remember(initialAt) {
        Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC")).apply {
            set(initial.get(Calendar.YEAR), initial.get(Calendar.MONTH), initial.get(Calendar.DAY_OF_MONTH), 0, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }
    val dateState = rememberDatePickerState(initialSelectedDateMillis = utcDateMillis)
    val timeState = rememberTimePickerState(
        initialHour = initial.get(Calendar.HOUR_OF_DAY),
        initialMinute = initial.get(Calendar.MINUTE),
        is24Hour = false
    )
    var selectedTab by remember { mutableStateOf("DATE") }
    val preview = remember(dateState.selectedDateMillis, timeState.hour, timeState.minute) {
        val selectedUtc = Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC")).apply {
            timeInMillis = dateState.selectedDateMillis ?: utcDateMillis
        }
        Calendar.getInstance().apply {
            set(Calendar.YEAR, selectedUtc.get(Calendar.YEAR))
            set(Calendar.MONTH, selectedUtc.get(Calendar.MONTH))
            set(Calendar.DAY_OF_MONTH, selectedUtc.get(Calendar.DAY_OF_MONTH))
            set(Calendar.HOUR_OF_DAY, timeState.hour)
            set(Calendar.MINUTE, timeState.minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text("MEMORY STUDIO · A MOMENT", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.tertiary)
            Text("Set the moment", style = MaterialTheme.typography.headlineLarge)
            Text(
                if (hasInference) "Petrichor found a possible date or time in this message. Review it before saving."
                else "No clear date or time was found. Choose the moment you want to remember.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    Text("FROM THE CONVERSATION", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.tertiary)
                    Text(title, style = MaterialTheme.typography.titleMedium)
                    Text(message.take(240), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (hasInference) {
                        Text(
                            text = inferredPhrase?.takeIf { it.isNotBlank() }?.let { "Detected: $it" } ?: "Detected date and time",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.tertiary
                        )
                    } else {
                        Text("No clear date or time found. Choose one below.", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.secondary)
                    }
                }
            }

            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        SimpleDateFormat("EEEE, d MMMM", Locale.getDefault()).format(Date(preview)),
                        style = MaterialTheme.typography.headlineSmall
                    )
                    Text(
                        SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date(preview)),
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (selectedTab == "DATE") {
                            OutlinedButton(onClick = { selectedTab = "TIME" }) {
                                androidx.compose.material3.Icon(Icons.Rounded.Schedule, contentDescription = null)
                                Text(" Adjust time")
                            }
                        } else {
                            OutlinedButton(onClick = { selectedTab = "DATE" }) {
                                androidx.compose.material3.Icon(Icons.Rounded.CalendarMonth, contentDescription = null)
                                Text(" Adjust date")
                            }
                        }
                    }
                }
            }

            if (selectedTab == "DATE") {
                DatePicker(state = dateState, showModeToggle = false, title = { Text("Choose a day") })
                TextButton(onClick = {
                    val tomorrow = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, 1) }
                    val millis = Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC")).apply {
                        set(tomorrow.get(Calendar.YEAR), tomorrow.get(Calendar.MONTH), tomorrow.get(Calendar.DAY_OF_MONTH), 0, 0, 0)
                    }.timeInMillis
                    dateState.selectedDateMillis = millis
                }) { Text("Tomorrow") }
            } else {
                TimePicker(state = timeState)
            }

            Spacer(Modifier.height(4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                TextButton(onClick = onCancel, modifier = Modifier.weight(1f)) { Text("Not now") }
                Button(
                    onClick = { if (preview > System.currentTimeMillis()) onConfirm(preview) },
                    enabled = preview > System.currentTimeMillis(),
                    modifier = Modifier.weight(1f)
                ) { Text("Save reminder") }
            }
        }
    }
}
