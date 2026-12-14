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
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.data.local.CapturedNotificationEntity
import com.example.data.local.ExpenseSplitEntity
import com.example.data.local.GmailMessageEntity
import com.example.data.local.KnownPersonEntity
import com.example.data.local.MemoryEntryEntity
import com.example.data.local.PlaceTaskEntity
import com.example.data.local.PetrichorEventEntity
import com.example.data.local.RecurringPaymentEntity
import com.example.data.local.KnowledgeNodeEntity
import com.example.data.local.KnowledgeEdgeEntity
import com.example.data.local.MessageInsightEntity
import com.example.data.local.SmartInboxCategory
import com.example.data.local.SmsRecordEntity
import com.example.data.local.RembrandtRepository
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
    events: List<PetrichorEventEntity>,
    recurringPayments: List<RecurringPaymentEntity>,
    graphNodes: List<KnowledgeNodeEntity>,
    graphEdges: List<KnowledgeEdgeEntity>,
    smartInbox: List<MessageInsightEntity>,
    onUpdateCommitment: (String, String) -> Unit,
    onConfirmEvent: (PetrichorEventEntity) -> Unit,
    onDismissEvent: (String) -> Unit,
    onConfirmRecurring: (String, Boolean) -> Unit,
    weeklyReport: RembrandtRepository.WeeklyFinancialReport?,
    onRefreshInsights: () -> Unit,
    onRefreshWeekly: () -> Unit,
    onAskPetrichor: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val now = System.currentTimeMillis()
    val weekStart = now - 7L * 86_400_000L
    val weeklyTransactions = sms.filter { it.timestamp >= weekStart && it.category == "TRANSACTION" }
    val weeklyDebits = weeklyTransactions.filter { it.direction == "DEBIT" }.sumOf { it.amount ?: 0.0 }
    val weeklyCredits = weeklyTransactions.filter { it.direction == "CREDIT" }.sumOf { it.amount ?: 0.0 }
    val weeklySplits = expenses.filter { it.createdAt >= weekStart }
    val grouped = notifications.filter { it.senderOrTitle.isNotBlank() }
        .groupBy { it.senderOrTitle.trim() }
        .mapValues { (_, rows) -> rows.sortedByDescending { it.timestamp } }
        .entries.sortedByDescending { it.value.firstOrNull()?.timestamp ?: 0L }.take(10)
    val confirmedEvents = events.filter { it.status == "CONFIRMED" || it.status == "COMPLETED" }
    val suggestedEvents = events.filter { it.status == "SUGGESTED" }
    val pending = events.filter { it.status == "SUGGESTED" }

    LazyColumn(
        modifier = modifier.fillMaxSize().padding(horizontal = 18.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text("Petrichor Command Centre", style = MaterialTheme.typography.headlineMedium)
            Text("Your day, conversations, knowledge, events and money — from locally captured information.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            TextButton(onClick = onRefreshInsights) { Text("Refresh Petrichor insights") }
        }
        item {
            SectionHeading("Personal command centre")
            SummaryCard("Pending replies", "${unreplied.size} conversations awaiting a reply", "Prioritise my pending replies", onAskPetrichor)
            SummaryCard("Upcoming / suggested events", "${pending.size} events need review · ${confirmedEvents.size} confirmed", "What do I need to do tomorrow?", onAskPetrichor)
            SummaryCard("Active place tasks", "${places.count { it.isActive }} location-based tasks", "What should I do at my saved places?", onAskPetrichor)
        }
        item {
            SectionHeading("Conversation intelligence")
            Text("Messages are grouped by sender from captured notifications. A notification may be a thread summary, not a complete chat transcript.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        item {
            SectionHeading("Smart inbox")
            SmartInboxCategory.values().forEach { category ->
                val count = smartInbox.count { it.category == category.name }
                Text("${category.label}: $count", style = MaterialTheme.typography.bodyMedium)
            }
            Text("Triage is inferred from notification text. Check the original conversation before acting on a classification.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        items(smartInbox.filter { it.commitmentText != null && it.status == "OPEN" }.take(20), key = { "commitment:" + it.id }) { insight ->
            Card {
                Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text("Waiting on ${insight.sender}", style = MaterialTheme.typography.titleMedium)
                    Text(insight.commitmentText.orEmpty(), style = MaterialTheme.typography.bodyMedium)
                    Text("${insight.appLabel} · extracted from captured message · ${(insight.confidence * 100).toInt()}% confidence", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = { onUpdateCommitment(insight.id, "COMPLETED") }) { Text("Completed") }
                        TextButton(onClick = { onUpdateCommitment(insight.id, "DISMISSED") }) { Text("Dismiss") }
                    }
                }
            }
        }
        items(grouped.toList(), key = { it.key }) { (sender, rows) ->
            Card {
                Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(sender, style = MaterialTheme.typography.titleMedium)
                    Text(rows.first().contentText.take(240), style = MaterialTheme.typography.bodyMedium)
                    Text("${rows.size} captured notification(s) · ${SimpleDateFormat("d MMM, h:mm a", Locale.getDefault()).format(Date(rows.first().timestamp))}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    TextButton(onClick = { onAskPetrichor("Summarise my recent conversation with $sender and identify open questions or follow-ups.") }) { Text("Summarise conversation") }
                }
            }
        }
        item {
            SectionHeading("Persistent knowledge graph")
            SummaryCard("Connected knowledge", "${graphNodes.size} nodes · ${graphEdges.size} evidence links", "What do I know about people, projects, places and decisions connected to Ankur?", onAskPetrichor)
            Text("Links are inferred from saved people, places and explicit memory name matches. Treat them as evidence-backed suggestions, not proof.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        item {
            SectionHeading("Verified meeting & event history")
            Text("${confirmedEvents.size} confirmed/completed · ${suggestedEvents.size} awaiting review", style = MaterialTheme.typography.bodyMedium)
        }
        items(suggestedEvents, key = { "suggested:" + it.id }) { event ->
            Card {
                Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text(event.title, style = MaterialTheme.typography.titleMedium)
                    Text(event.details.take(220), style = MaterialTheme.typography.bodySmall)
                    Text("Suggested · ${(event.confidence * 100).toInt()}% confidence · ${event.sourceApp}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = { onConfirmEvent(event) }) { Text("Confirm event") }
                        TextButton(onClick = { onDismissEvent(event.id) }) { Text("Dismiss") }
                    }
                }
            }
        }
        items(confirmedEvents, key = { "confirmed:" + it.id }) { event ->
            Card {
                Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(event.title, style = MaterialTheme.typography.titleMedium)
                    Text(event.startAt?.let { SimpleDateFormat("EEE, d MMM yyyy · h:mm a", Locale.getDefault()).format(Date(it)) } ?: "Date not confirmed", style = MaterialTheme.typography.bodySmall)
                    Text("Verified by your confirmation · ${event.status}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        item {
            SectionHeading("Recurring payments")
            Text("Candidates are inferred from at least three similar debit SMS entries and regular intervals. Confirm them before treating them as subscriptions.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        items(recurringPayments, key = { it.id }) { payment ->
            Card {
                Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(payment.payee, style = MaterialTheme.typography.titleMedium)
                    Text("₹${"%.2f".format(Locale.ROOT, payment.typicalAmount)} · ${payment.cadence.lowercase(Locale.ROOT)} · ${payment.occurrenceCount} matches · ${(payment.confidence * 100).toInt()}% confidence", style = MaterialTheme.typography.bodySmall)
                    Text("Estimated next payment: ${SimpleDateFormat("d MMM yyyy", Locale.getDefault()).format(Date(payment.nextExpectedAt ?: payment.lastPaidAt))}", style = MaterialTheme.typography.bodySmall)
                    TextButton(onClick = { onConfirmRecurring(payment.id, !payment.isConfirmed) }) { Text(if (payment.isConfirmed) "Confirmed · undo" else "Confirm recurring payment") }
                }
            }
        }
        item {
            SectionHeading("Weekly financial report")
            Card {
                Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    TextButton(onClick = onRefreshWeekly) { Text("Generate last 7 days report") }
                    if (weeklyReport == null) {
                        Text("Generate a report from captured transaction SMS.")
                    } else {
                        Text("Debits: ₹${"%.2f".format(Locale.ROOT, weeklyReport.totalDebits)}")
                        Text("Credits: ₹${"%.2f".format(Locale.ROOT, weeklyReport.totalCredits)}")
                        Text("Transactions: ${weeklyReport.transactionCount}")
                        weeklyReport.byPayee.forEach { (payee, amount) ->
                            Text("$payee — ₹${"%.2f".format(Locale.ROOT, amount)}", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    Text("Based on captured transaction SMS only. Missing SMS, cash and card transactions will not appear; this is not a bank statement.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        item {
            SectionHeading("People, places & memories")
            SummaryCard("Known people", "${people.size} people", "What do I know about the people I talk to?", onAskPetrichor)
            SummaryCard("Places", "${places.size} saved place tasks", "Summarise my saved places and tasks", onAskPetrichor)
            SummaryCard("Memories", "${memories.size} memories in the current view", "What have I saved recently?", onAskPetrichor)
            SummaryCard("Email", "${emails.size} synced email records", "Summarise my important recent emails", onAskPetrichor)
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
