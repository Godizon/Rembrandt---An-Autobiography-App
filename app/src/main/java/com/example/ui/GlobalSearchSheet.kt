package com.example.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.CapturedNotificationEntity
import com.example.data.local.GmailMessageEntity
import com.example.data.local.KnownPersonEntity
import com.example.data.local.MemoryEntryEntity
import com.example.data.local.PlaceTaskEntity
import com.example.data.local.SmsRecordEntity
import com.example.data.local.formatTimeShort

sealed interface GlobalSearchSelection {
    data class Memory(val memoryId: String, val dayKey: String) : GlobalSearchSelection
    data class Notification(val notificationId: String) : GlobalSearchSelection
    data class Email(val emailId: String) : GlobalSearchSelection
    data class Sms(val smsId: String) : GlobalSearchSelection
    data class Place(val placeId: String) : GlobalSearchSelection
    data class AskPetrichor(val prompt: String) : GlobalSearchSelection
}

private data class SearchResultItem(
    val id: String,
    val title: String,
    val snippet: String,
    val source: String,
    val icon: ImageVector,
    val selection: GlobalSearchSelection
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GlobalSearchSheet(
    memories: List<MemoryEntryEntity>,
    notifications: List<CapturedNotificationEntity>,
    emails: List<GmailMessageEntity>,
    smsRecords: List<SmsRecordEntity>,
    places: List<PlaceTaskEntity>,
    people: List<KnownPersonEntity>,
    onSelectResult: (GlobalSearchSelection) -> Unit,
    onDismiss: () -> Unit
) {
    var query by rememberSaveable { mutableStateOf("") }
    val trimmed = query.trim()

    val results = remember(trimmed, memories, notifications, emails, smsRecords, places, people) {
        if (trimmed.isBlank()) {
            emptyList()
        } else {
            buildList {
                memories.filter {
                    it.title.contains(trimmed, true) || it.body.contains(trimmed, true) || it.placeName.orEmpty().contains(trimmed, true)
                }.take(6).forEach { m ->
                    add(
                        SearchResultItem(
                            id = "mem_${m.id}",
                            title = m.title.ifBlank { "Journal entry" },
                            snippet = m.body.ifBlank { m.placeName.orEmpty() },
                            source = "Journal · ${formatTimeShort(m.createdAt)}",
                            icon = Icons.Rounded.AutoStories,
                            selection = GlobalSearchSelection.Memory(m.id, m.dayKey)
                        )
                    )
                }
                notifications.filter {
                    it.senderOrTitle.contains(trimmed, true) || it.contentText.contains(trimmed, true)
                }.take(6).forEach { n ->
                    add(
                        SearchResultItem(
                            id = "notif_${n.id}",
                            title = n.senderOrTitle,
                            snippet = n.contentText,
                            source = "${n.appLabel} · ${formatTimeShort(n.timestamp)}",
                            icon = Icons.Rounded.Forum,
                            selection = GlobalSearchSelection.Notification(n.id)
                        )
                    )
                }
                emails.filter {
                    it.subject.contains(trimmed, true) || it.senderName.contains(trimmed, true) || it.snippet.contains(trimmed, true)
                }.take(5).forEach { e ->
                    add(
                        SearchResultItem(
                            id = "mail_${e.id}",
                            title = e.subject.ifBlank { e.senderName },
                            snippet = e.snippet.ifBlank { e.senderName },
                            source = "Gmail · ${e.senderName}",
                            icon = Icons.Rounded.Email,
                            selection = GlobalSearchSelection.Email(e.id)
                        )
                    )
                }
                smsRecords.filter {
                    it.address.contains(trimmed, true) || it.body.contains(trimmed, true)
                }.take(5).forEach { s ->
                    add(
                        SearchResultItem(
                            id = "sms_${s.id}",
                            title = s.address,
                            snippet = s.body,
                            source = "SMS · ${formatTimeShort(s.timestamp)}",
                            icon = Icons.Rounded.Sms,
                            selection = GlobalSearchSelection.Sms(s.id)
                        )
                    )
                }
                places.filter {
                    it.placeName.contains(trimmed, true) || it.title.contains(trimmed, true)
                }.take(4).forEach { p ->
                    add(
                        SearchResultItem(
                            id = "place_${p.id}",
                            title = p.title,
                            snippet = p.placeName,
                            source = "Place errand",
                            icon = Icons.Rounded.Place,
                            selection = GlobalSearchSelection.Place(p.id)
                        )
                    )
                }
                people.filter {
                    it.displayName.contains(trimmed, true) || it.relationshipOrNote.contains(trimmed, true)
                }.take(4).forEach { person ->
                    add(
                        SearchResultItem(
                            id = "person_${person.id}",
                            title = person.displayName,
                            snippet = person.relationshipOrNote.ifBlank { "Known contact" },
                            source = "Person",
                            icon = Icons.Rounded.Person,
                            selection = GlobalSearchSelection.AskPetrichor(
                                "What do I know about ${person.displayName} from my recent conversations and memories?"
                            )
                        )
                    )
                }
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("global_search_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                "SEARCH ARCHIVE",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.tertiary
            )
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("People, messages, emails, places, notes…") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { query = "" }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Clear search")
                        }
                    }
                },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("global_search_input")
            )

            if (trimmed.isBlank()) {
                Text(
                    "Instant private search across ${memories.size} memories, ${notifications.size} alerts, ${emails.size} emails, ${smsRecords.size} SMS, and ${places.size} places.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Card(
                    onClick = {
                        onDismiss()
                        onSelectResult(
                            GlobalSearchSelection.AskPetrichor(
                                "Search my local memories, messages, and emails for \"$trimmed\" and summarise what matters."
                            )
                        )
                    },
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            "Ask Petrichor about \"$trimmed\"",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                if (results.isEmpty()) {
                    Text(
                        "No exact local matches found for \"$trimmed\". Try asking Petrichor above.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 8.dp)
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxWidth().heightIn(max = 360.dp),
                        contentPadding = PaddingValues(bottom = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(results, key = { it.id }) { item ->
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        onDismiss()
                                        onSelectResult(item.selection)
                                    }
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    verticalAlignment = Alignment.Top
                                ) {
                                    Icon(
                                        item.icon,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.padding(top = 2.dp).size(20.dp)
                                    )
                                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(
                                            item.title,
                                            style = MaterialTheme.typography.titleSmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (item.snippet.isNotBlank()) {
                                            Text(
                                                item.snippet,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Text(
                                            item.source,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.tertiary
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onDismiss) { Text("Close") }
            }
        }
    }
}
