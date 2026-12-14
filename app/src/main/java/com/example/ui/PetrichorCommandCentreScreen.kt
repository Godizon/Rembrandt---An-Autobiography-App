package com.example.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountTree
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Chat
import androidx.compose.material.icons.rounded.CurrencyRupee
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.data.local.CapturedNotificationEntity
import com.example.data.local.ExpenseSplitEntity
import com.example.data.local.GmailMessageEntity
import com.example.data.local.KnownPersonEntity
import com.example.data.local.MemoryEntryEntity
import com.example.data.local.PlaceTaskEntity
import com.example.data.local.SmsRecordEntity
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun PetrichorCommandCentreScreen(
    notifications: List<CapturedNotificationEntity>,
    unreplied: List<CapturedNotificationEntity>,
    memories: List<MemoryEntryEntity>,
    people: List<KnownPersonEntity>,
    places: List<PlaceTaskEntity>,
    expenses: List<ExpenseSplitEntity>,
    sms: List<SmsRecordEntity>,
    emails: List<GmailMessageEntity>,
    onAskPetrichor: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val now = System.currentTimeMillis()
    val tomorrowStart = java.util.Calendar.getInstance().apply {
        add(java.util.Calendar.DAY_OF_YEAR, 1)
        set(java.util.Calendar.HOUR_OF_DAY, 0); set(java.util.Calendar.MINUTE, 0)
        set(java.util.Calendar.SECOND, 0); set(java.util.Calendar.MILLISECOND, 0)
    }.timeInMillis
    val tomorrowEnd = tomorrowStart + 86_400_000L
    val tomorrowSignals = notifications.filter {
        val t = it.contentText.lowercase(Locale.ROOT)
        listOf("tomorrow", "by tomorrow", "due tomorrow", "meet tomorrow").any(t::contains)
    }
    val grouped = notifications.filter { it.senderOrTitle.isNotBlank() }
        .groupBy { it.senderOrTitle.trim() }
        .mapValues { (_, rows) -> rows.sortedByDescending { it.timestamp } }
        .entries.sortedByDescending { it.value.firstOrNull()?.timestamp ?: 0L }
        .take(8)
    val monthlyExpenses = expenses.filter { it.createdAt >= now - 30L * 86_400_000L }
    val totalSpend = monthlyExpenses.sumOf { it.totalAmount }
    val unsettled = expenses.filterNot { it.isSettled }
    val transactionSms = sms.filter { it.category == "TRANSACTION" }
    val upcomingPlaceTasks = places.filter { it.isActive }

    LazyColumn(
        modifier = modifier.fillMaxSize().padding(horizontal = 18.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text("Petrichor Command Centre", style = MaterialTheme.typography.headlineMedium)
            Text("Your day, conversations, people and money — from information Rembrandt has captured.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        item {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row { Text("Tomorrow", style = MaterialTheme.typography.titleLarge); Spacer(Modifier.weight(1f)); Text(SimpleDateFormat("EEE, d MMM", Locale.getDefault()).format(Date(tomorrowStart)), color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    Text("${tomorrowSignals.size} captured message(s) mention tomorrow. ${unreplied.size} conversations are awaiting a reply.", style = MaterialTheme.typography.bodyMedium)
                    Text("Petrichor currently derives this preview from captured messages; it does not yet infer a confirmed calendar event unless a reminder was scheduled.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("Ask: What do I need to do tomorrow?", color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 4.dp))
                }
            }
        }
        item {
            SectionHeading("Follow-ups & reminders")
            SummaryCard("Pending replies", "${unreplied.size} conversations need attention", "Ask Petrichor to prioritise my pending replies", onAskPetrichor)
            SummaryCard("Tomorrow signals", "${tomorrowSignals.size} messages mention tomorrow", "Summarise my plans for tomorrow", onAskPetrichor)
            SummaryCard("Active place tasks", "${upcomingPlaceTasks.size} location-based tasks active", "What should I do when I reach my saved places?", onAskPetrichor)
        }
        item {
            SectionHeading("Conversation intelligence")
            Text("Grouped by sender from captured notifications. A notification may represent a thread summary rather than a complete chat history.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        items(grouped.toList(), key = { it.key }) { (sender, rows) ->
            Card {
                Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(sender, style = MaterialTheme.typography.titleMedium)
                    Text(rows.first().contentText.take(220), style = MaterialTheme.typography.bodyMedium)
                    Text("${rows.size} captured notification(s) · latest ${SimpleDateFormat("d MMM, h:mm a", Locale.getDefault()).format(Date(rows.first().timestamp))}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        item {
            SectionHeading("People, places & memories")
            SummaryCard("People", "${people.size} known people", "What do I know about the people I talk to?", onAskPetrichor)
            SummaryCard("Places", "${places.size} saved place task(s)", "Summarise my saved places and tasks", onAskPetrichor)
            SummaryCard("Memories", "${memories.size} memories in the current view", "What have I saved recently?", onAskPetrichor)
            Text("These are linked source collections, not yet a persistent graph of verified relationships or events.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        item {
            SectionHeading("Financial intelligence")
            SummaryCard("Tracked expense splits", "₹${"%.2f".format(Locale.ROOT, totalSpend)} in the last 30 days", "Summarise my spending this month", onAskPetrichor)
            SummaryCard("Unsettled splits", "${unsettled.size} split(s) not marked settled", "Who do I still need to settle up with?", onAskPetrichor)
            SummaryCard("Transaction SMS", "${transactionSms.size} transaction message(s) captured", "Summarise my recent transaction messages", onAskPetrichor)
            Text("Totals use recorded expense splits only. Transaction SMS are counted separately to avoid double-counting; recurring-payment detection and bank reconciliation are not yet implemented.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        item {
            SectionHeading("Email")
            Text("${emails.size} synced email record(s) available to Petrichor.", style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun SectionHeading(title: String) {
    Text(title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(top = 8.dp))
}

@Composable
private fun SummaryCard(title: String, detail: String, prompt: String, onAsk: (String) -> Unit) {
    Card(onClick = { onAsk(prompt) }) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(detail, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("Ask Petrichor", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        }
    }
}
