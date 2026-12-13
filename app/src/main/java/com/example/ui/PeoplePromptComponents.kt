package com.example.ui

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AlternateEmail
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Contacts
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.HelpOutline
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.KnownPersonEntity
import com.example.domain.DeviceContact
import com.example.domain.NameResolution
import com.example.domain.PeopleResolver
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PeopleResolutionSection(
    detectedNames: List<String>,
    deviceContacts: List<DeviceContact>,
    knownPeople: List<KnownPersonEntity>,
    hasContactsPermission: Boolean,
    onContactsPermissionChanged: () -> Unit,
    onConfirmContact: (aliasUsed: String, contact: DeviceContact) -> Unit,
    onLinkNicknameToKnown: (nickname: String, person: KnownPersonEntity) -> Unit,
    onSaveUnknownPerson: (name: String, relationshipOrNote: String, phoneOrHandle: String) -> Unit,
    onNameNormalized: ((oldName: String, resolvedDisplayName: String) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    var skippedContactsForQueries by remember { mutableStateOf<Set<String>>(emptySet()) }
    var nicknameTargetQuery by remember { mutableStateOf<String?>(null) }
    var describeTargetQuery by remember { mutableStateOf<String?>(null) }

    val contactsPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) {
        onContactsPermissionChanged()
    }

    if (detectedNames.isEmpty() && hasContactsPermission) {
        return
    }

    val resolutions = remember(detectedNames, deviceContacts, knownPeople, skippedContactsForQueries) {
        detectedNames.map { name ->
            PeopleResolver.resolveName(
                query = name,
                contacts = deviceContacts,
                knownPeople = knownPeople,
                skipContactsForQueries = skippedContactsForQueries
            )
        }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (!hasContactsPermission && detectedNames.isNotEmpty()) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        Icons.Rounded.Contacts,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Allow Contacts access so Rembrandt can check if ${detectedNames.first()} is in your phonebook.",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(
                        onClick = { contactsPermLauncher.launch(Manifest.permission.READ_CONTACTS) },
                        modifier = Modifier.testTag("grant_contacts_inline_button")
                    ) {
                        Text("Allow")
                    }
                }
            }
        }

        val knownItems = resolutions.filterIsInstance<NameResolution.Known>()
        if (knownItems.isNotEmpty()) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                knownItems.forEach { res ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.tertiaryContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                Icons.Rounded.CheckCircle,
                                contentDescription = "Confirmed person",
                                tint = MaterialTheme.colorScheme.tertiary,
                                modifier = Modifier.size(16.dp)
                            )
                            val label = buildString {
                                if (res.matchedViaNickname && !res.query.equals(res.person.displayName, ignoreCase = true)) {
                                    append("${res.query} → ")
                                }
                                append(res.person.displayName)
                                if (res.person.relationshipOrNote.isNotBlank()) {
                                    append(" (${res.person.relationshipOrNote})")
                                }
                            }
                            Text(label, style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }
        }

        resolutions.filterIsInstance<NameResolution.ContactCandidates>().forEach { res ->
            val top = res.candidates.first()
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            Icons.Rounded.Contacts,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Is \"${res.query}\" ${top.displayName}?",
                                style = MaterialTheme.typography.titleSmall
                            )
                            if (top.phoneOrHandle.isNotBlank()) {
                                Text(
                                    text = top.phoneOrHandle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                onConfirmContact(res.query, top)
                                onNameNormalized?.invoke(res.query, top.displayName)
                            },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            modifier = Modifier.testTag("confirm_contact_${res.query}")
                        ) {
                            Text("Yes, it's ${top.displayName.substringBefore(' ')}")
                        }
                        OutlinedButton(
                            onClick = {
                                skippedContactsForQueries = skippedContactsForQueries + res.query.lowercase(Locale.ROOT)
                            },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            modifier = Modifier.testTag("reject_contact_${res.query}")
                        ) {
                            Text("Someone else")
                        }
                    }
                    if (res.candidates.size > 1) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            res.candidates.drop(1).forEach { alt ->
                                FilterChip(
                                    selected = false,
                                    onClick = {
                                        onConfirmContact(res.query, alt)
                                        onNameNormalized?.invoke(res.query, alt.displayName)
                                    },
                                    label = { Text("Or ${alt.displayName}?") }
                                )
                            }
                        }
                    }
                }
            }
        }

        resolutions.filterIsInstance<NameResolution.Unknown>().forEach { res ->
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f)),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.5f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            Icons.Rounded.HelpOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Who is \"${res.query}\"? Not found in your contacts.",
                            style = MaterialTheme.typography.titleSmall
                        )
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        OutlinedButton(
                            onClick = { nicknameTargetQuery = res.query },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            modifier = Modifier.testTag("link_nickname_${res.query}")
                        ) {
                            Icon(Icons.Rounded.AlternateEmail, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Nickname for someone")
                        }
                        Button(
                            onClick = { describeTargetQuery = res.query },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            modifier = Modifier.testTag("describe_person_${res.query}")
                        ) {
                            Icon(Icons.Rounded.PersonAdd, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Tell Rembrandt")
                        }
                    }
                }
            }
        }
    }

    nicknameTargetQuery?.let { nickname ->
        LinkNicknameDialog(
            nickname = nickname,
            deviceContacts = deviceContacts,
            knownPeople = knownPeople,
            hasContactsPermission = hasContactsPermission,
            onRequestContacts = { contactsPermLauncher.launch(Manifest.permission.READ_CONTACTS) },
            onSelectContact = { contact ->
                onConfirmContact(nickname, contact)
                onNameNormalized?.invoke(nickname, contact.displayName)
                nicknameTargetQuery = null
            },
            onSelectKnownPerson = { person ->
                onLinkNicknameToKnown(nickname, person)
                onNameNormalized?.invoke(nickname, person.displayName)
                nicknameTargetQuery = null
            },
            onDismiss = { nicknameTargetQuery = null }
        )
    }

    describeTargetQuery?.let { personName ->
        DescribeUnknownPersonDialog(
            initialName = personName,
            onSave = { finalName, relation, phone ->
                onSaveUnknownPerson(finalName, relation, phone)
                if (!finalName.equals(personName, ignoreCase = true)) {
                    onNameNormalized?.invoke(personName, finalName)
                }
                describeTargetQuery = null
            },
            onDismiss = { describeTargetQuery = null }
        )
    }
}

@Composable
fun LinkNicknameDialog(
    nickname: String,
    deviceContacts: List<DeviceContact>,
    knownPeople: List<KnownPersonEntity>,
    hasContactsPermission: Boolean,
    onRequestContacts: () -> Unit,
    onSelectContact: (DeviceContact) -> Unit,
    onSelectKnownPerson: (KnownPersonEntity) -> Unit,
    onDismiss: () -> Unit
) {
    var search by remember { mutableStateOf("") }
    val q = search.trim().lowercase(Locale.ROOT)
    val filteredKnown = knownPeople.filter {
        q.isBlank() || it.displayName.lowercase(Locale.ROOT).contains(q)
    }
    val filteredContacts = deviceContacts.filter { c ->
        (q.isBlank() || c.displayName.lowercase(Locale.ROOT).contains(q)) &&
            filteredKnown.none { k -> k.displayName.equals(c.displayName, ignoreCase = true) }
    }.take(30)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Who goes by \"$nickname\"?") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    placeholder = { Text("Search contacts or saved people…") },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (!hasContactsPermission) {
                    TextButton(onClick = onRequestContacts) {
                        Text("Load device contacts")
                    }
                }
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 260.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (filteredKnown.isNotEmpty()) {
                        items(filteredKnown, key = { "known_${it.id}" }) { person ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onSelectKnownPerson(person) }
                                    .padding(vertical = 8.dp, horizontal = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(person.displayName, style = MaterialTheme.typography.titleSmall)
                                    val sub = person.relationshipOrNote.ifBlank { person.phoneOrHandle }
                                    if (sub.isNotBlank()) {
                                        Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                                Text("Saved", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.tertiary)
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        }
                    }
                    items(filteredContacts, key = { "contact_${it.lookupKey}" }) { contact ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelectContact(contact) }
                                .padding(vertical = 8.dp, horizontal = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(contact.displayName, style = MaterialTheme.typography.titleSmall)
                                if (contact.phoneOrHandle.isNotBlank()) {
                                    Text(
                                        contact.phoneOrHandle,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Text("Contact", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    }
                    if (filteredKnown.isEmpty() && filteredContacts.isEmpty()) {
                        item {
                            Text(
                                text = "No matching contacts found. Tap Cancel and choose \"Tell Rembrandt\" to add $nickname manually.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(vertical = 12.dp)
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DescribeUnknownPersonDialog(
    initialName: String,
    onSave: (name: String, relationshipOrNote: String, phoneOrHandle: String) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf(initialName) }
    var relation by remember { mutableStateOf("") }
    var phoneOrHandle by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Who is \"$initialName\"?") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Save a quick note so Rembrandt recognizes this person next time.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Full name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("Friend", "Family", "Colleague", "Neighbor", "Doctor", "Vendor").forEach { tag ->
                        FilterChip(
                            selected = relation.equals(tag, ignoreCase = true),
                            onClick = { relation = tag },
                            label = { Text(tag) }
                        )
                    }
                }
                OutlinedTextField(
                    value = relation,
                    onValueChange = { relation = it },
                    label = { Text("How do you know them?") },
                    placeholder = { Text("e.g. College roommate, Plumber") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = phoneOrHandle,
                    onValueChange = { phoneOrHandle = it },
                    label = { Text("Phone or handle (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(name.trim(), relation.trim(), phoneOrHandle.trim()) },
                enabled = name.isNotBlank() && (relation.isNotBlank() || phoneOrHandle.isNotBlank() || name != initialName)
            ) {
                Text("Remember Person")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun PeopleDirectoryDialog(
    knownPeople: List<KnownPersonEntity>,
    onDeletePerson: (String) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Remembered People & Nicknames (${knownPeople.size})") },
        text = {
            if (knownPeople.isEmpty()) {
                Text(
                    text = "When you split an expense or mention someone in a note, Rembrandt links contacts and nicknames here automatically.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 300.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(knownPeople, key = { it.id }) { person ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(person.displayName, style = MaterialTheme.typography.titleSmall)
                                val aliases = person.nicknameList()
                                val detail = buildList {
                                    if (aliases.isNotEmpty()) add("aka ${aliases.joinToString(", ")}")
                                    if (person.relationshipOrNote.isNotBlank()) add(person.relationshipOrNote)
                                    if (person.phoneOrHandle.isNotBlank()) add(person.phoneOrHandle)
                                }.joinToString(" • ")
                                if (detail.isNotBlank()) {
                                    Text(
                                        text = detail,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            IconButton(onClick = { onDeletePerson(person.id) }) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Remove person")
                            }
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Done") }
        }
    )
}

@Composable
fun ContactPickerDialog(
    deviceContacts: List<DeviceContact>,
    knownPeople: List<KnownPersonEntity>,
    hasContactsPermission: Boolean,
    onContactsPermissionChanged: () -> Unit,
    onSelectContact: (DeviceContact) -> Unit,
    onSelectKnownPerson: (KnownPersonEntity) -> Unit,
    onDismiss: () -> Unit
) {
    var search by remember { mutableStateOf("") }
    val contactsPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) {
        onContactsPermissionChanged()
    }

    val q = search.trim().lowercase(Locale.ROOT)
    val filteredKnown = knownPeople.filter { p ->
        q.isBlank() ||
            p.displayName.lowercase(Locale.ROOT).contains(q) ||
            p.phoneOrHandle.lowercase(Locale.ROOT).contains(q) ||
            p.nicknameList().any { it.lowercase(Locale.ROOT).contains(q) }
    }
    val filteredContacts = deviceContacts.filter { c ->
        (q.isBlank() ||
            c.displayName.lowercase(Locale.ROOT).contains(q) ||
            c.phoneOrHandle.lowercase(Locale.ROOT).contains(q)) &&
            filteredKnown.none { k -> k.displayName.equals(c.displayName, ignoreCase = true) }
    }.take(60)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Select Contact to Watch") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    placeholder = { Text("Search name, phone, or nickname…") },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("contact_picker_search")
                )
                if (!hasContactsPermission) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "Grant Contacts permission to pick directly from your phonebook.",
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.weight(1f)
                            )
                            Button(
                                onClick = { contactsPermLauncher.launch(Manifest.permission.READ_CONTACTS) },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                modifier = Modifier.testTag("picker_grant_contacts_button")
                            ) {
                                Text("Allow")
                            }
                        }
                    }
                }
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 280.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (filteredKnown.isNotEmpty()) {
                        items(filteredKnown, key = { "pick_known_${it.id}" }) { person ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onSelectKnownPerson(person) }
                                    .padding(vertical = 8.dp, horizontal = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(person.displayName, style = MaterialTheme.typography.titleSmall)
                                    val detail = buildList {
                                        val aliases = person.nicknameList()
                                        if (aliases.isNotEmpty()) add("aka ${aliases.joinToString(", ")}")
                                        if (person.phoneOrHandle.isNotBlank()) add(person.phoneOrHandle)
                                    }.joinToString(" • ")
                                    if (detail.isNotBlank()) {
                                        Text(
                                            detail,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                Text("Linked", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.tertiary)
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        }
                    }
                    items(filteredContacts, key = { "pick_contact_${it.lookupKey}" }) { contact ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelectContact(contact) }
                                .padding(vertical = 8.dp, horizontal = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(contact.displayName, style = MaterialTheme.typography.titleSmall)
                                if (contact.phoneOrHandle.isNotBlank()) {
                                    Text(
                                        contact.phoneOrHandle,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Text("Contact", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    }
                    if (filteredKnown.isEmpty() && filteredContacts.isEmpty()) {
                        item {
                            Text(
                                text = if (hasContactsPermission) {
                                    "No contacts match \"$search\". You can type any WhatsApp group name or sender manually."
                                } else {
                                    "Tap Allow above to browse phonebook contacts."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(vertical = 10.dp)
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}

