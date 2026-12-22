package com.example.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowForward
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.Eco
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Timeline
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.CapturedNotificationEntity
import com.example.data.local.ExpenseSplitEntity
import com.example.data.local.GmailMessageEntity
import com.example.data.local.KnownPersonEntity
import com.example.data.local.MemoryEntryEntity
import com.example.data.local.MessageInsightEntity
import com.example.data.local.PlaceTaskEntity
import com.example.data.local.PetrichorEventEntity
import com.example.data.local.RecurringPaymentEntity
import com.example.data.local.KnowledgeNodeEntity
import com.example.data.local.KnowledgeEdgeEntity
import com.example.data.local.SmsRecordEntity
import com.example.data.local.RembrandtRepository
import com.example.domain.ContextualActionRouter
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
    smartInbox: List<MessageInsightEntity> = emptyList(),
    onUpdateCommitment: (String, String) -> Unit = { _, _ -> },
    onConfirmEvent: (PetrichorEventEntity) -> Unit,
    onDismissEvent: (String) -> Unit,
    onConfirmRecurring: (String, Boolean) -> Unit,
    weeklyReport: RembrandtRepository.WeeklyFinancialReport?,
    onRefreshInsights: () -> Unit,
    onRefreshWeekly: () -> Unit,
    onAskPetrichor: (String) -> Unit,
    onReviewCapturedText: (String, String) -> Unit,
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
    val actionableEmails = emails.sortedByDescending { it.timestamp }
        .mapNotNull { email -> ContextualActionRouter.suggest(email)?.let { email to it } }
        .take(8)
    val attentionCount = unreplied.size + suggestedEvents.size + actionableEmails.size
    val greeting = when (java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)) {
        in 5..11 -> "Good morning"
        in 12..16 -> "Good afternoon"
        else -> "Good evening"
    }
    val dateLabel = SimpleDateFormat("EEEE, d MMMM", Locale.getDefault()).format(Date(now))

    var conversationsExpanded by rememberSaveable { mutableStateOf(false) }
    var emailsExpanded by rememberSaveable { mutableStateOf(false) }
    var eventsExpanded by rememberSaveable { mutableStateOf(false) }
    var paymentsExpanded by rememberSaveable { mutableStateOf(false) }
    var financeExpanded by rememberSaveable { mutableStateOf(false) }
    var knowledgeExpanded by rememberSaveable { mutableStateOf(false) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(
            start = 18.dp, end = 18.dp, top = 18.dp, bottom = 104.dp
        ),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("REMBRANDT  /  PERSONAL JOURNAL", style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary)
                        Text(greeting, style = MaterialTheme.typography.headlineMedium)
                        Text(dateLabel, style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Surface(shape = CircleShape, color = MaterialTheme.colorScheme.tertiaryContainer,
                        modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Rounded.Eco, contentDescription = "Rembrandt",
                            tint = MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier = Modifier.padding(12.dp))
                    }
                }
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("A little more clarity for today", style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onPrimaryContainer)
                        Text(
                            if (attentionCount == 0) "Your queue is clear. Keep capturing the moments worth remembering."
                            else "$attentionCount things may need your attention. Start with what matters; the rest can wait.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Button(onClick = {
                                onAskPetrichor("Review my day. Prioritise what needs attention, explain why, and ask before taking any action.")
                            }) { Text("Plan my day") }
                            TextButton(onClick = onRefreshInsights) {
                                Text("Refresh")
                            }
                        }
                    }
                }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(9.dp), modifier = Modifier.fillMaxWidth()) {
                OverviewTile("Replies", unreplied.size.toString(), Icons.Rounded.Forum, Modifier.weight(1f))
                OverviewTile("Events", suggestedEvents.size.toString(), Icons.Rounded.CalendarMonth, Modifier.weight(1f))
                OverviewTile("Places", places.count { it.isActive }.toString(), Icons.Rounded.Place, Modifier.weight(1f))
            }
        }
        item {
            SectionHeading("Your next steps", "A short list, not another dashboard.")
            if (unreplied.isNotEmpty()) {
                PriorityCard("Reply when you're ready", "${unreplied.size} conversations are waiting for a response.",
                    "Help me prioritise my pending replies", onAskPetrichor, Icons.Rounded.Forum)
            }
            if (suggestedEvents.isNotEmpty()) {
                PriorityCard("Review suggested events", "${suggestedEvents.size} possible events need your confirmation.",
                    "Review my suggested events and explain what needs confirmation", onAskPetrichor, Icons.Rounded.CalendarMonth)
            }
            if (actionableEmails.isNotEmpty()) {
                PriorityCard("Email follow-ups", "${actionableEmails.size} actionable emails may need a next step.",
                    "Review my actionable email follow-ups. Ask before drafting or scheduling anything.", onAskPetrichor, Icons.Rounded.Email)
            }
            if (unreplied.isEmpty() && suggestedEvents.isEmpty() && actionableEmails.isEmpty()) {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
                    Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary)
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("Nothing urgent is waiting", style = MaterialTheme.typography.titleMedium)
                            Text("Your attention queue is clear for now.", style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
        item {
            val commitments = smartInbox.filter { it.commitmentText != null && it.status == "OPEN" }
                .sortedBy { it.dueAt ?: it.sourceTimestamp }
                .take(10)
            if (commitments.isNotEmpty()) {
                SectionHeading("Waiting on someone", "Follow-ups extracted from captured messages. Verify the original conversation.")
                commitments.forEach { insight ->
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
                        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            Text(insight.commitmentText.orEmpty(), style = MaterialTheme.typography.bodyMedium)
                            Text("${insight.sender} · ${insight.appLabel} · ${(insight.confidence * 100).toInt()}% confidence",
                                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                TextButton(onClick = { onUpdateCommitment(insight.id, "DONE") }) { Text("Completed") }
                                TextButton(onClick = { onUpdateCommitment(insight.id, "DISMISSED") }) { Text("Dismiss") }
                            }
                        }
                    }
                }
            }
        }
        item {
            SectionHeading("Explore your life archive", "Open a collection only when you need it.")
            CollectionRow("Conversations", "${grouped.size} recent sender groups", Icons.Rounded.Forum,
                conversationsExpanded) { conversationsExpanded = !conversationsExpanded }
            AnimatedVisibility(conversationsExpanded, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    grouped.forEach { (sender, rows) ->
                        Card {
                            Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                Text(sender, style = MaterialTheme.typography.titleMedium)
                                Text(rows.first().contentText.take(180), style = MaterialTheme.typography.bodyMedium,
                                    maxLines = 3, overflow = TextOverflow.Ellipsis)
                                Text("${rows.size} captured updates · ${SimpleDateFormat("d MMM, h:mm a", Locale.getDefault()).format(Date(rows.first().timestamp))}",
                                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                ContextualActionRouter.suggest(rows.first())?.let { action ->
                                    Text(action.explanation, style = MaterialTheme.typography.bodySmall)
                                    TextButton(onClick = { onReviewCapturedText(rows.first().contentText, "notification from $sender") }) { Text("Review with Petrichor") }
                                }
                                TextButton(onClick = { onAskPetrichor("Summarise my recent conversation with $sender and identify open questions or follow-ups.") }) {
                                    Text("Explore conversation")
                                }
                            }
                        }
                    }
                    if (grouped.isEmpty()) EmptyCollection("Captured conversations will appear here.")
                }
            }
            CollectionRow("Email follow-ups", "${actionableEmails.size} actionable messages", Icons.Rounded.Email,
                emailsExpanded) { emailsExpanded = !emailsExpanded }
            AnimatedVisibility(emailsExpanded, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    actionableEmails.forEach { (email, action) ->
                        Card {
                            Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(email.subject.ifBlank { "Email from ${email.senderName}" }, style = MaterialTheme.typography.titleMedium)
                                Text(email.senderName, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(action.explanation, style = MaterialTheme.typography.bodySmall)
                                TextButton(onClick = { onReviewCapturedText(
                                    listOf(email.subject, email.bodyText, email.snippet).filter { it.isNotBlank() }.distinct().joinToString("\n"),
                                    "email from ${email.senderName}"
                                ) }) { Text("Review with Petrichor") }
                            }
                        }
                    }
                    if (actionableEmails.isEmpty()) EmptyCollection("Actionable email suggestions will appear here.")
                }
            }
            CollectionRow("Events & meetings", "${suggestedEvents.size} to review · ${confirmedEvents.size} confirmed",
                Icons.Rounded.CalendarMonth, eventsExpanded) { eventsExpanded = !eventsExpanded }
            AnimatedVisibility(eventsExpanded, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    suggestedEvents.forEach { event ->
                        Card {
                            Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                Text(event.title, style = MaterialTheme.typography.titleMedium)
                                Text(event.details.take(200), style = MaterialTheme.typography.bodySmall)
                                Text("Suggested · ${(event.confidence * 100).toInt()}% confidence · ${event.sourceApp}",
                                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    TextButton(onClick = { onConfirmEvent(event) }) { Text("Confirm") }
                                    TextButton(onClick = { onDismissEvent(event.id) }) { Text("Dismiss") }
                                }
                            }
                        }
                    }
                    confirmedEvents.take(5).forEach { event ->
                        Card {
                            Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(event.title, style = MaterialTheme.typography.titleSmall)
                                Text(event.startAt?.let { SimpleDateFormat("EEE, d MMM · h:mm a", Locale.getDefault()).format(Date(it)) }
                                    ?: "Date not confirmed", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                    if (suggestedEvents.isEmpty() && confirmedEvents.isEmpty()) EmptyCollection("Confirmed and suggested events will appear here.")
                }
            }
            CollectionRow("Recurring payments", "${recurringPayments.size} detected patterns", Icons.Rounded.Payments,
                paymentsExpanded) { paymentsExpanded = !paymentsExpanded }
            AnimatedVisibility(paymentsExpanded, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Patterns are inferred from repeated transaction messages. Confirm each one before treating it as a subscription.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    recurringPayments.forEach { payment ->
                        Card {
                            Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(payment.payee, style = MaterialTheme.typography.titleMedium)
                                Text("₹${"%.2f".format(Locale.ROOT, payment.typicalAmount)} · ${payment.cadence.lowercase(Locale.ROOT)} · ${payment.occurrenceCount} matches",
                                    style = MaterialTheme.typography.bodySmall)
                                Text("Estimated next payment: ${SimpleDateFormat("d MMM yyyy", Locale.getDefault()).format(Date(payment.nextExpectedAt ?: payment.lastPaidAt))}",
                                    style = MaterialTheme.typography.bodySmall)
                                TextButton(onClick = { onConfirmRecurring(payment.id, !payment.isConfirmed) }) {
                                    Text(if (payment.isConfirmed) "Confirmed · undo" else "Confirm pattern")
                                }
                            }
                        }
                    }
                    if (recurringPayments.isEmpty()) EmptyCollection("Repeated payment patterns will appear here when detected.")
                }
            }
            CollectionRow("Weekly money", "Transactions, splits and trends", Icons.Rounded.Payments,
                financeExpanded) { financeExpanded = !financeExpanded }
            AnimatedVisibility(financeExpanded, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
                Card {
                    Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                        TextButton(onClick = onRefreshWeekly) { Text("Generate last 7 days report") }
                        if (weeklyReport == null) Text("Generate a summary from captured transaction SMS.")
                        else {
                            Text("Debits  ₹${"%.2f".format(Locale.ROOT, weeklyReport.totalDebits)}", style = MaterialTheme.typography.titleMedium)
                            Text("Credits  ₹${"%.2f".format(Locale.ROOT, weeklyReport.totalCredits)}")
                            Text("${weeklyReport.transactionCount} transactions", style = MaterialTheme.typography.bodySmall)
                            weeklyReport.byPayee.take(6).forEach { (payee, amount) ->
                                Text("$payee  ·  ₹${"%.2f".format(Locale.ROOT, amount)}", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                        Text("Based on captured transaction SMS only; it is not a bank statement.",
                            style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            CollectionRow("People, places & memories", "${people.size} people · ${places.size} places · ${memories.size} memories",
                Icons.Rounded.Timeline, knowledgeExpanded) { knowledgeExpanded = !knowledgeExpanded }
            AnimatedVisibility(knowledgeExpanded, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SummaryCard("Connected knowledge", "${graphNodes.size} nodes · ${graphEdges.size} evidence links",
                        "What do I know about people, projects, places and decisions connected to my memories?", onAskPetrichor)
                    SummaryCard("People", "${people.size} known people", "What do I know about the people I talk to?", onAskPetrichor)
                    SummaryCard("Places", "${places.size} saved place tasks", "Summarise my saved places and tasks", onAskPetrichor)
                    SummaryCard("Memories", "${memories.size} memories in the current view", "What have I saved recently?", onAskPetrichor)
                    SummaryCard("Email archive", "${emails.size} synced email records", "Summarise my important recent emails", onAskPetrichor)
                }
            }
        }
        item {
            Text("Everything here is based on captured local data. Suggested events and recurring payments remain unconfirmed until you approve them.",
                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 6.dp))
        }
    }
}

@Composable
private fun OverviewTile(label: String, value: String, icon: ImageVector, modifier: Modifier = Modifier) {
    Card(modifier = modifier) {
        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(19.dp))
            Text(value, style = MaterialTheme.typography.headlineSmall)
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun SectionHeading(title: String, subtitle: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp), modifier = Modifier.padding(top = 3.dp, bottom = 4.dp)) {
        Text(title, style = MaterialTheme.typography.titleLarge)
        Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun PriorityCard(title: String, detail: String, prompt: String, onAsk: (String) -> Unit, icon: ImageVector) {
    Card(onClick = { onAsk(prompt) }, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().padding(13.dp), horizontalArrangement = Arrangement.spacedBy(11.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Surface(shape = CircleShape, color = MaterialTheme.colorScheme.secondaryContainer) {
                Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.padding(10.dp).size(20.dp))
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, style = MaterialTheme.typography.titleSmall)
                Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Icon(Icons.Rounded.ArrowForward, contentDescription = "Review", tint = MaterialTheme.colorScheme.primary)
        }
    }
}

@Composable
private fun CollectionRow(title: String, detail: String, icon: ImageVector, expanded: Boolean, onClick: () -> Unit) {
    Card(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(11.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(21.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, style = MaterialTheme.typography.titleSmall)
                Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(if (expanded) "−" else "+", style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.primary)
        }
    }
}

@Composable
private fun EmptyCollection(message: String) {
    Text(message, modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun SummaryCard(title: String, detail: String, prompt: String, onAsk: (String) -> Unit) {
    Card(onClick = { onAsk(prompt) }, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(detail, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("Ask Petrichor", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        }
    }
}
