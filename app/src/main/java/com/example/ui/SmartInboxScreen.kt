package com.example.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.data.local.CapturedNotificationEntity
import com.example.data.local.GmailMessageEntity
import com.example.data.local.SmsRecordEntity
import com.example.domain.SmartInboxCategory
import com.example.domain.SmartInboxClassifier
import com.example.domain.SmartInboxConversation
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SmartInboxScreen(
    notifications: List<CapturedNotificationEntity>,
    emails: List<GmailMessageEntity>,
    smsRecords: List<SmsRecordEntity> = emptyList(),
    onArchive: (List<String>) -> Unit = {},
    onMarkReplied: (List<String>) -> Unit = {},
    onSnooze: (List<String>, Long) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier
) {
    var selected by rememberSaveable { mutableStateOf("All") }
    var openedConversation by remember { mutableStateOf<SmartInboxConversation?>(null) }
    val conversations = remember(notifications, emails, smsRecords) {
        SmartInboxClassifier.conversations(notifications, emails, smsRecords)
    }
    val categories = listOf("All") + SmartInboxCategory.entries.map { it.label }
    val visible = conversations.filter { selected == "All" || it.category.label == selected }
    val dateFormat = remember { SimpleDateFormat("d MMM · h:mm a", Locale.getDefault()) }

    Column(
        modifier = modifier.fillMaxSize().padding(horizontal = 18.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Smart Inbox", style = MaterialTheme.typography.headlineMedium)
            Text(
                "A working queue for conversations, not just notifications. Open any item to review and update it.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(categories, key = { it }) { label ->
                FilterChip(
                    selected = selected == label,
                    onClick = { selected = label },
                    label = { Text(label) }
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("${visible.size} conversations", style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("Tap a conversation to manage it", style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        AnimatedVisibility(
            visible = visible.isEmpty(),
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically()
        ) {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("You're all caught up", style = MaterialTheme.typography.titleMedium)
                    Text("Nothing is waiting in this category right now.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(visible, key = { it.key }) { conversation ->
                Card(
                    modifier = Modifier.fillMaxWidth().animateContentSize().clickable {
                        openedConversation = conversation
                    },
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Top
                        ) {
                            Text(conversation.sender, modifier = Modifier.weight(1f),
                                style = MaterialTheme.typography.titleMedium, maxLines = 2)
                            Surface(color = MaterialTheme.colorScheme.secondaryContainer,
                                shape = MaterialTheme.shapes.small) {
                                Text(conversation.category.label,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer)
                            }
                        }
                        Text(conversation.preview, style = MaterialTheme.typography.bodyMedium, maxLines = 2)
                        Row(verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("${conversation.messageCount} updates",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("·", color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(conversation.sources.joinToString(),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1)
                            Text("·", color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(dateFormat.format(Date(conversation.timestamp)),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (conversation.commitments.isNotEmpty()) {
                            Text("Possible commitments", style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary)
                            conversation.commitments.take(2).forEach { commitment ->
                                Text("• $commitment", style = MaterialTheme.typography.bodySmall, maxLines = 2)
                            }
                        }
                        Text("Open conversation  →", style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }
    }

    openedConversation?.let { conversation ->
        AlertDialog(
            onDismissRequest = { openedConversation = null },
            title = {
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(conversation.sender, style = MaterialTheme.typography.titleLarge)
                    Text(conversation.category.label, style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary)
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.widthIn(max = 520.dp)) {
                    Text("Recent messages", style = MaterialTheme.typography.labelLarge)
                    conversation.messageExcerpts.forEach { excerpt ->
                        Surface(color = MaterialTheme.colorScheme.surfaceContainerLow,
                            shape = MaterialTheme.shapes.medium) {
                            Text(excerpt, modifier = Modifier.fillMaxWidth().padding(10.dp),
                                style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                    if (conversation.commitments.isNotEmpty()) {
                        Text("Possible promises & commitments", style = MaterialTheme.typography.labelLarge)
                        conversation.commitments.forEach { Text("• $it", style = MaterialTheme.typography.bodySmall) }
                    }
                    Text(
                        if (conversation.notificationIds.isEmpty())
                            "Actions for this source are limited. Connect its supported account or notification access to manage it here."
                        else "Changes are saved on this device.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TextButton(onClick = {
                        onMarkReplied(conversation.notificationIds)
                        openedConversation = null
                    }, enabled = conversation.notificationIds.isNotEmpty()) { Text("I replied") }
                    Button(onClick = {
                        onArchive(conversation.notificationIds)
                        openedConversation = null
                    }, enabled = conversation.notificationIds.isNotEmpty()) { Text("Mark handled") }
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(onClick = {
                        onSnooze(conversation.notificationIds, 60L * 60L * 1000L)
                        openedConversation = null
                    }, enabled = conversation.notificationIds.isNotEmpty()) { Text("Snooze 1h") }
                    TextButton(onClick = { openedConversation = null }) { Text("Close") }
                }
            }
        )
    }
}
