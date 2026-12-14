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
import com.example.data.local.PetrichorEventEntity
import com.example.data.local.RecurringPaymentEntity
import com.example.data.local.KnowledgeNodeEntity
import com.example.data.local.KnowledgeEdgeEntity
import com.example.data.local.PetrichorEventEntity
import com.example.data.local.RecurringPaymentEntity
import com.example.data.local.KnowledgeNodeEntity
import com.example.data.local.KnowledgeEdgeEntity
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
    onConfirmEvent: (PetrichorEventEntity) -> Unit,
    onDismissEvent: (String) -> Unit,
    onConfirmRecurring: (String, Boolean) -> Unit,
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
    val weekStart = now - 7L * 86_400_000L
    val weeklySplits = expenses.filter { it.createdAt >= weekStart }
    val weeklyTotal = weeklySplits.sumOf { it.totalAmount }
    val eventSignals = notifications.filter { n ->
        val body = n.contentText.lowercase(Locale.ROOT)
        listOf("meeting", "meet", "appointment", "interview", "deadline", "review", "call").any(body::contains)
    }.take(12)
    val confirmedEvents = events.filter { it.status == "CONFIRMED" }
    val suggestedEvents = events.filter { it.status == "SUGGESTED" }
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
            SectionHeading("Knowledge graph")
            SummaryCard("Connected knowledge", "${graphNodes.size} nodes · ${graphEdges.size} evidence links", "What do I know about Ankur and the projects we discussed?", onAskPetrichor)
            Text("Links are created from explicit saved people, places and memory name matches. They are evidence links, not proof of a relationship.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        item {
            SectionHeading("Meetings & event history")
            Text("${confirmedEvents.size} confirmed event(s) · ${suggestedEvents.size} awaiting review", style = MaterialTheme.typography.bodyMedium)
        }
        items(suggestedEvents, key = { "event:" + it.id }) { event ->
            Card {
                Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(event.title, style = MaterialTheme.typography.titleMedium)
                    Text(event.details.take(220), style = MaterialTheme.typography.bodySmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        androidx.compose.material3.TextButton(onClick = { onConfirmEvent(event) }) { Text("Confirm event") }
                        androidx.compose.material3.TextButton(onClick = { onDismissEvent(event.id) }) { Text("Dismiss") }
                    }
                }
            }
        }
        items(confirmedEvents, key = { "confirmed:" + it.id }) { event ->
            SummaryCard("Confirmed · ${event.title}", event.startAt?.let { SimpleDateFormat("EEE, d MMM · h:mm a", Locale.getDefault()).format(Date(it)) } ?: "Date not confirmed", "What meetings have I confirmed recently?", onAskPetrichor)
        }
        if (eventSignals.isNotEmpty()) {
            item {
                Text("Potential event messages (${eventSignals.size}) are shown as leads only. Confirming a lead will save it to event history.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            items(eventSignals, key = { "lead:" + it.id }) { signal ->
                Card {
                    Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(signal.senderOrTitle, style = MaterialTheme.typography.titleSmall)
                        Text(signal.contentText.take(180), style = MaterialTheme.typography.bodySmall)
                        androidx.compose.material3.TextButton(onClick = {
                            onConfirmEvent(PetrichorEventEntity(
                                id = "event:" + signal.id,
                                title = signal.contentText.lineSequence().firstOrNull()?.take(100).orEmpty().ifBlank { "Event from message" },
                                details = signal.contentText,
                                sourceApp = signal.appLabel,
                                sourceId = signal.id,
                                status = "CONFIRMED",
                                confidence = 0.6f
                            ))
                        }) { Text("Add to verified history") }
                    }
                }
            }
        }
        item {
            SectionHeading("Recurring payments")
            Text("Detected from repeated debit transaction SMS with similar payee, amount and intervals. Review before treating a pattern as a subscription.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        items(recurringPayments, key = { "recurring:" + it.id }) { payment ->
            Card {
                Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(payment.payee, style = MaterialTheme.typography.titleMedium)
                    Text("₹${"%.2f".format(Locale.ROOT, payment.typicalAmount)} · ${payment.cadence.lowercase()} · ${payment.occurrenceCount} matches · ${(payment.confidence * 100).toInt()}% confidence", style = MaterialTheme.typography.bodySmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        androidx.compose.material3.TextButton(onClick = { onConfirmRecurring(payment.id, true) }) { Text(if (payment.isConfirmed) "Confirmed" else "Confirm") }
                        androidx.compose.material3.TextButton(onClick = { onConfirmRecurring(payment.id, false) }) { Text("Not recurring") }
                    }
                }
            }
        }
        item {
            SectionHeading("Weekly financial report")
            SummaryCard("Recorded expense splits", "₹${"%.2f".format(Locale.ROOT, weeklyTotal)} over the last 7 days · ${weeklySplits.size} split(s)", "Prepare my weekly financial report", onAskPetrichor)
            SummaryCard("Transaction SMS", "${transactionSms.count { it.timestamp >= weekStart }} debit/credit transaction messages this week", "Summarise my weekly bank and UPI transactions", onAskPetrichor)
            Text("The weekly report uses expense splits and transaction SMS as separate signals. It does not yet reconcile both sources or calculate a bank-account balance.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
            SectionHeading("Verified meeting & event history")
            Text("Events from messages are suggestions until you confirm them. Review the source before treating a date as a commitment.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        items(events.take(12), key = { it.id }) { event ->
            Card {
                Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text(event.title, style = MaterialTheme.typography.titleMedium)
                    Text(event.details.take(240), style = MaterialTheme.typography.bodyMedium)
                    Text("Status: ${event.status} · confidence ${(event.confidence * 100).toInt()}%", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        androidx.compose.material3.TextButton(onClick = { onConfirmEvent(event.id, "CONFIRMED") }) { Text("Confirm") }
                        androidx.compose.material3.TextButton(onClick = { onConfirmEvent(event.id, "DISMISSED") }) { Text("Dismiss") }
                        if (event.status == "CONFIRMED") androidx.compose.material3.TextButton(onClick = { onConfirmEvent(event.id, "COMPLETED") }) { Text("Completed") }
                    }
                }
            }
        }
        item {
            SectionHeading("Recurring payments")
            Text("Detected from repeated debit SMS with similar payees, amounts and intervals. Confirm before relying on the estimate.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        items(recurringPayments, key = { it.id }) { payment ->
            Card {
                Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(payment.payee, style = MaterialTheme.typography.titleMedium)
                    Text("₹${"%.2f".format(Locale.ROOT, payment.typicalAmount)} · ${payment.cadence.lowercase(Locale.ROOT)} · ${payment.occurrenceCount} payments", style = MaterialTheme.typography.bodyMedium)
                    Text("Estimated next payment: ${SimpleDateFormat("d MMM yyyy", Locale.getDefault()).format(Date(payment.nextExpectedAt ?: payment.lastPaidAt))}", style = MaterialTheme.typography.bodySmall)
                    androidx.compose.material3.TextButton(onClick = { onConfirmRecurring(payment.id, !payment.isConfirmed) }) { Text(if (payment.isConfirmed) "Confirmed · tap to undo" else "Confirm recurring payment") }
                }
            }
        }
        item {
            SectionHeading("Weekly financial report")
            androidx.compose.material3.TextButton(onClick = onRefreshWeekly) { Text("Generate last 7 days report") }
            if (weeklyReport != null) {
                Text("Debits ₹${"%.2f".format(Locale.ROOT, weeklyReport.totalDebits)} · Credits ₹${"%.2f".format(Locale.ROOT, weeklyReport.totalCredits)} · ${weeklyReport.transactionCount} transactions", style = MaterialTheme.typography.bodyMedium)
                weeklyReport.byPayee.forEach { (payee, amount) ->
                    Text("$payee — ₹${"%.2f".format(Locale.ROOT, amount)}", style = MaterialTheme.typography.bodySmall)
                }
                Text("Based on captured transaction SMS only; missing SMS or cash/card transactions will not appear.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        item {
            SectionHeading("Knowledge graph")
            Text("${knowledgeNodes.size} nodes · ${knowledgeEdges.size} relationships", style = MaterialTheme.typography.bodyMedium)
            androidx.compose.material3.TextButton(onClick = { onAskPetrichor("Rebuild my personal knowledge graph and summarise the connections.") }) { Text("Ask Petrichor to rebuild and explain") }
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
