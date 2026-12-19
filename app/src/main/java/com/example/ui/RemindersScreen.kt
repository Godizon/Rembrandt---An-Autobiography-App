package com.example.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.animation.fadeIn
import android.content.Intent
import android.provider.AlarmClock
import android.widget.Toast
import androidx.compose.animation.expandVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.system.ScheduledPetrichorReminder
import com.example.system.PetrichorReminderScheduler
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@Composable
fun RemindersScreen(modifier: Modifier = Modifier) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val reminders = remember { mutableStateListOf<ScheduledPetrichorReminder>() }
    var openedReminder by remember { mutableStateOf<ScheduledPetrichorReminder?>(null) }
    LaunchedEffect(Unit) {
        reminders.clear()
        reminders.addAll(PetrichorReminderScheduler.getPending(context).sortedBy { it.triggerAtMillis })
    }
    val todayStart = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }.timeInMillis
    val tomorrowStart = todayStart + 86_400_000L
    val today = reminders.filter { it.triggerAtMillis in todayStart until tomorrowStart }
    val later = reminders.filter { it.triggerAtMillis >= tomorrowStart }

    Column(modifier.fillMaxSize().padding(horizontal = 18.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)) {
        StudioScreenHeader(
            eyebrow = "MEMORY STUDIO · TIME",
            title = "Reminders",
            description = "A quiet list of what you asked to remember.",
            trailing = {
                androidx.compose.material3.OutlinedButton(onClick = {
                    try {
                        context.startActivity(Intent(AlarmClock.ACTION_SET_ALARM).putExtra(AlarmClock.EXTRA_SKIP_UI, false))
                    } catch (_: Exception) {
                        Toast.makeText(context, "No clock app is available to set an alarm.", Toast.LENGTH_SHORT).show()
                    }
                }) {
                    Icon(Icons.Rounded.Alarm, contentDescription = null, modifier = Modifier.size(18.dp))
                    androidx.compose.foundation.layout.Spacer(Modifier.size(6.dp))
                    Text("Add alarm")
                }
            }
        )
        if (reminders.isEmpty()) {
            AnimatedVisibility(visible = true, enter = fadeIn() + expandVertically()) {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
                    Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Surface(shape = CircleShape, color = MaterialTheme.colorScheme.secondaryContainer) {
                            Icon(Icons.Rounded.Alarm, contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(14.dp).size(28.dp))
                        }
                        Text("A little breathing room", style = MaterialTheme.typography.titleLarge)
                        Text("When Petrichor schedules something for you, it will appear here. You can review or cancel it at any time.",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(9.dp),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 90.dp)) {
                if (today.isNotEmpty()) {
                    item { ReminderSectionHeading("Today", "${today.size} scheduled") }
                    items(today, key = { it.id }) { reminder ->
                        ReminderCard(reminder, onOpen = { openedReminder = reminder }) {
                            PetrichorReminderScheduler.cancel(context, reminder.id)
                            reminders.remove(reminder)
                        }
                    }
                }
                if (later.isNotEmpty()) {
                    item { ReminderSectionHeading("Coming up", "${later.size} scheduled") }
                    items(later, key = { it.id }) { reminder ->
                        ReminderCard(reminder, onOpen = { openedReminder = reminder }) {
                            PetrichorReminderScheduler.cancel(context, reminder.id)
                            reminders.remove(reminder)
                        }
                    }
                }
            }
        }
    }
    openedReminder?.let { reminder ->
        StudioMemoryDetailSheet(
            title = reminder.title,
            category = "Scheduled reminder",
            source = "Petrichor · On this device",
            timestamp = SimpleDateFormat("EEEE, d MMMM yyyy · h:mm a", Locale.getDefault()).format(Date(reminder.triggerAtMillis)),
            onDismiss = { openedReminder = null },
            content = {
                Text("This reminder is scheduled locally on this device. You can cancel it here at any time.",
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            },
            secondaryAction = { OutlinedButton(onClick = { openedReminder = null }) { Text("Keep reminder") } },
            primaryAction = { androidx.compose.material3.Button(onClick = {
                PetrichorReminderScheduler.cancel(context, reminder.id)
                reminders.removeAll { it.id == reminder.id }
                openedReminder = null
            }) { Text("Cancel reminder") } }
        )
    }
}

@Composable
private fun ReminderSectionHeading(title: String, count: String) {
    Row(Modifier.fillMaxWidth().padding(top = 5.dp, bottom = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = MaterialTheme.typography.titleLarge)
        Text(count, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun ReminderCard(reminder: ScheduledPetrichorReminder, onOpen: () -> Unit, onCancel: () -> Unit) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
        Row(Modifier.fillMaxWidth().padding(start = 15.dp, end = 8.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primaryContainer) {
                Icon(Icons.Rounded.Alarm, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.padding(9.dp).size(19.dp))
            }
            Column(Modifier.weight(1f).clickable(onClick = onOpen).padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(reminder.title, style = MaterialTheme.typography.titleSmall)
                Text(SimpleDateFormat("EEE, d MMM yyyy · h:mm a", Locale.getDefault()).format(Date(reminder.triggerAtMillis)),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            IconButton(onClick = onCancel) {
                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Cancel reminder",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
