package com.example.ui

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.system.PetrichorReminderScheduler
import com.example.system.ScheduledPetrichorReminder
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun RemindersScreen(
    showHeader: Boolean = true,
    onReminderCancelled: ((ScheduledPetrichorReminder, () -> Unit) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val reminders = remember { mutableStateListOf<ScheduledPetrichorReminder>() }
    var openedReminder by remember { mutableStateOf<ScheduledPetrichorReminder?>(null) }
    var showCreateSheet by remember { mutableStateOf(false) }

    fun reloadReminders() {
        reminders.clear()
        reminders.addAll(PetrichorReminderScheduler.getPending(context).sortedBy { it.triggerAtMillis })
    }

    LaunchedEffect(Unit) { reloadReminders() }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                reloadReminders()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    fun cancelWithUndo(reminder: ScheduledPetrichorReminder) {
        PetrichorReminderScheduler.cancel(context, reminder.id)
        reminders.removeAll { it.id == reminder.id }
        val undoAction: () -> Unit = {
            if (reminder.triggerAtMillis > System.currentTimeMillis()) {
                PetrichorReminderScheduler.schedule(context, reminder)
                reloadReminders()
            }
        }
        if (onReminderCancelled != null) {
            onReminderCancelled(reminder, undoAction)
        } else {
            Toast.makeText(context, "Reminder cancelled", Toast.LENGTH_SHORT).show()
        }
    }

    val todayStart = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis
    val tomorrowStart = todayStart + 86_400_000L
    val today = reminders.filter { it.triggerAtMillis in todayStart until tomorrowStart }
    val later = reminders.filter { it.triggerAtMillis >= tomorrowStart }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = if (showHeader) 16.dp else 6.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (showHeader) {
            StudioScreenHeader(
                eyebrow = "MEMORY STUDIO · TIME",
                title = "Reminders",
                description = "A quiet list of what you asked to remember.",
                trailing = {
                    Button(
                        onClick = { showCreateSheet = true },
                        modifier = Modifier.testTag("add_reminder_button")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("New")
                    }
                }
            )
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "${reminders.size} scheduled locally",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Button(
                    onClick = { showCreateSheet = true },
                    modifier = Modifier.testTag("add_reminder_button")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("New reminder")
                }
            }
        }

        if (reminders.isEmpty()) {
            AnimatedVisibility(visible = true, enter = fadeIn() + expandVertically()) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        Modifier.fillMaxWidth().padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Image(
                            painter = painterResource(R.drawable.img_empty_reminders_1797697060226),
                            contentDescription = stringResource(R.string.cd_empty_reminders),
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(148.dp)
                                .clip(MaterialTheme.shapes.medium)
                        )
                        Text("A little breathing room", style = MaterialTheme.typography.titleLarge)
                        Text(
                            "Create a local reminder here or ask Petrichor to schedule one. You can review or cancel anytime.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                        OutlinedButton(onClick = { showCreateSheet = true }) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Create your first reminder")
                        }
                    }
                }
            }
        } else {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(9.dp),
                contentPadding = PaddingValues(bottom = 104.dp)
            ) {
                if (today.isNotEmpty()) {
                    item { ReminderSectionHeading("Today", "${today.size} scheduled") }
                    items(today, key = { it.id }) { reminder ->
                        ReminderCard(reminder, onOpen = { openedReminder = reminder }) {
                            cancelWithUndo(reminder)
                        }
                    }
                }
                if (later.isNotEmpty()) {
                    item { ReminderSectionHeading("Coming up", "${later.size} scheduled") }
                    items(later, key = { it.id }) { reminder ->
                        ReminderCard(reminder, onOpen = { openedReminder = reminder }) {
                            cancelWithUndo(reminder)
                        }
                    }
                }
            }
        }
    }

    if (showCreateSheet) {
        CreateReminderSheet(
            onDismiss = { showCreateSheet = false },
            onSave = { title, triggerAtMillis ->
                val item = ScheduledPetrichorReminder(
                    id = UUID.randomUUID().toString(),
                    title = title.trim(),
                    triggerAtMillis = triggerAtMillis
                )
                runCatching {
                    PetrichorReminderScheduler.schedule(context, item)
                    reloadReminders()
                    showCreateSheet = false
                }.onFailure { err ->
                    Toast.makeText(
                        context,
                        "Could not schedule reminder: ${err.localizedMessage ?: "error"}",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        )
    }

    openedReminder?.let { reminder ->
        StudioMemoryDetailSheet(
            title = reminder.title,
            category = "Scheduled reminder",
            source = "Rembrandt · On this device",
            timestamp = SimpleDateFormat("EEEE, d MMMM yyyy · h:mm a", Locale.getDefault()).format(Date(reminder.triggerAtMillis)),
            onDismiss = { openedReminder = null },
            content = {
                Text(
                    "This reminder is scheduled locally on this device. You can cancel it here at any time.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            secondaryAction = { OutlinedButton(onClick = { openedReminder = null }) { Text("Keep reminder") } },
            primaryAction = {
                Button(onClick = {
                    cancelWithUndo(reminder)
                    openedReminder = null
                }) { Text("Cancel reminder") }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun CreateReminderSheet(
    onDismiss: () -> Unit,
    onSave: (String, Long) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var selectedTime by remember {
        mutableLongStateOf(System.currentTimeMillis() + 60L * 60L * 1000L)
    }
    var selectedPreset by remember { mutableStateOf("In 1h") }
    val dateFormat = remember { SimpleDateFormat("EEE, d MMM · h:mm a", Locale.getDefault()) }

    fun tonightAt(hour: Int): Long {
        val cal = Calendar.getInstance()
        cal.set(Calendar.HOUR_OF_DAY, hour)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        if (cal.timeInMillis <= System.currentTimeMillis()) {
            cal.add(Calendar.DAY_OF_YEAR, 1)
        }
        return cal.timeInMillis
    }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 20.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text("NEW REMINDER", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.tertiary)
            Text("Schedule a quiet nudge", style = MaterialTheme.typography.headlineSmall)
            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                label = { Text("What should I remind you about?") },
                placeholder = { Text("e.g., Call Amma, send invoice") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("new_reminder_title_input")
            )
            Text("Quick times", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(
                    "In 30m" to (System.currentTimeMillis() + 30L * 60L * 1000L),
                    "In 1h" to (System.currentTimeMillis() + 60L * 60L * 1000L),
                    "Tonight 8pm" to tonightAt(20),
                    "Tomorrow 9am" to (Calendar.getInstance().apply {
                        add(Calendar.DAY_OF_YEAR, 1)
                        set(Calendar.HOUR_OF_DAY, 9); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0)
                    }.timeInMillis)
                ).forEach { (label, millis) ->
                    FilterChip(
                        selected = selectedPreset == label,
                        onClick = {
                            selectedPreset = label
                            selectedTime = millis
                        },
                        label = { Text(label) }
                    )
                }
            }
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    IconButton(
                        onClick = {
                            val candidate = selectedTime - 30L * 60L * 1000L
                            if (candidate > System.currentTimeMillis() + 60_000L) {
                                selectedTime = candidate
                                selectedPreset = "Custom"
                            }
                        }
                    ) {
                        Icon(Icons.Rounded.Remove, contentDescription = "30 minutes earlier")
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(dateFormat.format(Date(selectedTime)), style = MaterialTheme.typography.titleSmall)
                        Text("Fine-tune in 30-min steps", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    IconButton(
                        onClick = {
                            selectedTime += 30L * 60L * 1000L
                            selectedPreset = "Custom"
                        }
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = "30 minutes later")
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End)
            ) {
                TextButton(onClick = onDismiss) { Text("Cancel") }
                Button(
                    onClick = { onSave(title, selectedTime) },
                    enabled = title.trim().isNotEmpty() && selectedTime > System.currentTimeMillis(),
                    modifier = Modifier.testTag("save_reminder_button")
                ) {
                    Text("Save reminder")
                }
            }
        }
    }
}

@Composable
private fun ReminderSectionHeading(title: String, count: String) {
    Row(
        Modifier.fillMaxWidth().padding(top = 5.dp, bottom = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(title, style = MaterialTheme.typography.titleLarge)
        Text(count, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun ReminderCard(reminder: ScheduledPetrichorReminder, onOpen: () -> Unit, onCancel: () -> Unit) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
        Row(
            Modifier.fillMaxWidth().padding(start = 15.dp, end = 4.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primaryContainer) {
                Icon(
                    Icons.Rounded.Alarm,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.padding(9.dp).size(19.dp)
                )
            }
            Column(
                Modifier.weight(1f).clickable(onClick = onOpen).padding(horizontal = 12.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(reminder.title, style = MaterialTheme.typography.titleSmall)
                Text(
                    SimpleDateFormat("EEE, d MMM yyyy · h:mm a", Locale.getDefault()).format(Date(reminder.triggerAtMillis)),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(onClick = onCancel) {
                Icon(
                    Icons.Rounded.DeleteOutline,
                    contentDescription = "Cancel reminder",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
