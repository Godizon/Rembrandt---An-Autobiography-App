package com.example.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.weight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.data.local.CapturedNotificationEntity
import com.example.data.local.GmailMessageEntity
import com.example.data.local.SmsRecordEntity
import com.example.domain.SmartInboxCategory
import com.example.domain.SmartInboxClassifier
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SmartInboxScreen(
    notifications: List<CapturedNotificationEntity>,
    emails: List<GmailMessageEntity>,
    smsRecords: List<SmsRecordEntity> = emptyList(),
    modifier: Modifier = Modifier
) {
    var selected by rememberSaveable { mutableStateOf("All") }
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
                "Messages from notifications, Gmail and SMS are grouped by sender. Categories and commitments are suggestions based on wording; review them before acting.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(categories) { label ->
                FilterChip(
                    selected = selected == label,
                    onClick = { selected = label },
                    label = { Text(label) }
                )
            }
        }
        if (visible.isEmpty()) {
            Card(modifier = Modifier.fillMaxWidth()) {
                Text(
                    "No conversations in this category yet.",
                    modifier = Modifier.padding(18.dp),
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(visible, key = { it.key }) { conversation ->
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(conversation.sender, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    conversation.category.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            Text(conversation.preview, style = MaterialTheme.typography.bodyMedium)
                            Text(
                                "${conversation.messageCount} update(s) · ${conversation.sources.joinToString()} · ${dateFormat.format(Date(conversation.timestamp))}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (conversation.commitments.isNotEmpty()) {
                                Text("Possible promises & commitments", style = MaterialTheme.typography.labelMedium)
                                conversation.commitments.forEach { commitment ->
                                    Text("• $commitment", style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
