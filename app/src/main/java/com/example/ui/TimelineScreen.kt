package com.example.ui

import android.content.Intent
import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.OfflineBolt
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.local.CapturedNotificationEntity
import com.example.data.local.DailyDigestEntity
import com.example.data.local.MemoryEntryEntity
import com.example.data.local.MemoryType
import com.example.data.local.currentDayKey
import com.example.data.local.formatDayHeader
import com.example.data.local.formatTimeShort
import com.example.domain.LocalJournalSummarizer
import java.io.File
import kotlinx.coroutines.launch

@Composable
fun TimelineScreen(
    selectedDayKey: String,
    activeDays: List<String>,
    searchQuery: String,
    digest: DailyDigestEntity?,
    memories: List<MemoryEntryEntity>,
    dayNotifications: List<CapturedNotificationEntity>,
    playingAudioPath: String?,
    permissionHealth: PermissionHealth,
    onSelectDay: (String) -> Unit,
    onSearchChange: (String) -> Unit,
    onRefreshDigest: () -> Unit,
    onTogglePlayAudio: (String) -> Unit,
    onDeleteMemory: (String) -> Unit,
    onOpenCapture: () -> Unit,
    onOpenPetrichor: () -> Unit,
    onOpenMoney: () -> Unit = {},
    requestedMemoryId: String? = null,
    onMemoryRequestConsumed: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val listState = rememberLazyListState()
    val coroutineScope = rememberCoroutineScope()
    var showSearch by remember { mutableStateOf(false) }
    var digestExpanded by remember { mutableStateOf(false) }
    var signalsExpanded by remember { mutableStateOf(false) }
    var openedMemoryId by rememberSaveable { mutableStateOf<String?>(null) }

    val dayChoices = remember(activeDays, selectedDayKey) {
        val today = currentDayKey()
        val yesterday = currentDayKey(System.currentTimeMillis() - 86_400_000L)
        (listOf(today, yesterday, selectedDayKey) + activeDays).distinct().sortedDescending()
    }
    val daySpendTotal = remember(memories) {
        memories.mapNotNull { it.amount }.filter { it > 0.0 }.sum()
    }
    val digestIndex = if (!permissionHealth.notificationAccess) 2 else 1
    val trailHeaderIndex = digestIndex + 1
    val signalsIndex = trailHeaderIndex + 1 + maxOf(1, memories.size)

    LaunchedEffect(requestedMemoryId, memories) {
        if (requestedMemoryId != null) {
            val match = memories.firstOrNull { it.id == requestedMemoryId }
            if (match != null) {
                openedMemoryId = match.id
                onMemoryRequestConsumed()
            }
        }
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val useDualPane = maxWidth >= 840.dp
        val selectedMemory = remember(memories, openedMemoryId) {
            openedMemoryId?.let { id -> memories.firstOrNull { it.id == id } }
        }

        Row(modifier = Modifier.fillMaxSize()) {
            LazyColumn(
                state = listState,
                modifier = Modifier.weight(if (useDualPane) 0.56f else 1f).fillMaxHeight(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 104.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
        // 1. Editorial Masthead
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "MEMORY STUDIO · JOURNAL",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.tertiary
                        )
                        Text(
                            text = "Rembrandt",
                            style = MaterialTheme.typography.displaySmall,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                Icons.Rounded.OfflineBolt,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.tertiary,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = "A living record of your days · ${formatDayHeader(selectedDayKey)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        AssistChip(
                            onClick = onOpenPetrichor,
                            label = { Text("Petrichor") },
                            leadingIcon = {
                                Icon(
                                    Icons.Rounded.AutoAwesome,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            modifier = Modifier.testTag("masthead_petrichor_button")
                        )
                        IconButton(
                            onClick = {
                                showSearch = !showSearch
                                if (!showSearch) onSearchChange("")
                            },
                            modifier = Modifier.testTag("toggle_search_button")
                        ) {
                            Icon(
                                imageVector = if (showSearch) Icons.Rounded.Close else Icons.Rounded.Search,
                                contentDescription = "Search memories"
                            )
                        }
                    }
                }

                AnimatedVisibility(visible = showSearch) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = onSearchChange,
                        placeholder = { Text("Search notes, places, people...") },
                        singleLine = true,
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) {
                                IconButton(onClick = { onSearchChange("") }) {
                                    Icon(Icons.Rounded.Close, contentDescription = "Clear search")
                                }
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("timeline_search_input")
                    )
                }

                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(dayChoices) { day ->
                        FilterChip(
                            selected = day == selectedDayKey && searchQuery.isBlank(),
                            onClick = {
                                onSearchChange("")
                                onSelectDay(day)
                            },
                            label = { Text(formatDayHeader(day)) }
                        )
                    }
                }
            }
        }

        // 2. Notification Access Prompt Banner (if disabled)
        if (!permissionHealth.notificationAccess) {
            item {
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            Icons.Rounded.NotificationsActive,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Enable Notification Memory Reader",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                            Text(
                                text = "Reads WhatsApp, Gmail & UPI alerts locally to build your evening journal.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f)
                            )
                        }
                        TextButton(
                            onClick = {
                                context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                            }
                        ) {
                            Text("Enable")
                        }
                    }
                }
            }
        }

        // 3. Daily Journal Digest Hero Card
        item {
            DailyDigestHeroCard(
                digest = digest,
                notificationCount = dayNotifications.size,
                entryCount = memories.size,
                totalSpent = daySpendTotal,
                expanded = digestExpanded,
                onToggleExpand = { digestExpanded = !digestExpanded },
                onRefreshDigest = onRefreshDigest,
                onClickEntries = {
                    coroutineScope.launch { listState.animateScrollToItem(trailHeaderIndex) }
                },
                onClickSignals = {
                    if (dayNotifications.isNotEmpty()) {
                        signalsExpanded = true
                        coroutineScope.launch { listState.animateScrollToItem(signalsIndex) }
                    }
                },
                onClickSpent = onOpenMoney
            )
        }

        // 4. Chronological Timeline Header
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (searchQuery.isBlank()) "Chronological Trail" else "Search Results (${memories.size})",
                    style = MaterialTheme.typography.titleLarge
                )
                Text(
                    text = "${memories.size} entries",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // 5. Empty State or Memory Cards
        if (memories.isEmpty()) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    shape = MaterialTheme.shapes.large,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Image(
                            painter = painterResource(R.drawable.img_empty_timeline),
                            contentDescription = stringResource(R.string.cd_empty_journal),
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(160.dp)
                                .clip(MaterialTheme.shapes.medium)
                        )
                        Text(
                            text = if (searchQuery.isBlank()) "Your daily canvas is open" else "No matching memories",
                            style = MaterialTheme.typography.headlineSmall
                        )
                        Text(
                            text = "Tap + to save a quick note, record a voice reflection, or snap a bill. Incoming WhatsApp, Gmail & UPI signals also flow here automatically.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Button(
                            onClick = onOpenCapture,
                            modifier = Modifier.testTag("empty_capture_button")
                        ) {
                            Text("Capture First Memory")
                        }
                    }
                }
            }
        } else {
            items(memories, key = { it.id }) { entry ->
                MemoryTimelineCard(
                    entry = entry,
                    isPlayingAudio = playingAudioPath != null && playingAudioPath == entry.audioPath,
                    onTogglePlayAudio = onTogglePlayAudio,
                    onDelete = { onDeleteMemory(entry.id) },
                    onOpen = { openedMemoryId = entry.id }
                )
            }
        }

        // 6. Captured Signals Drawer (WhatsApp / Gmail / UPI raw local log for this day)
        if (dayNotifications.isNotEmpty() && searchQuery.isBlank()) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { signalsExpanded = !signalsExpanded },
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = "Captured Signals (${dayNotifications.size})",
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Text(
                                    text = "WhatsApp, Gmail, UPI & app notifications stored locally",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Icon(
                                imageVector = if (signalsExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                contentDescription = "Toggle captured signals"
                            )
                        }

                        AnimatedVisibility(visible = signalsExpanded) {
                            Column(
                                modifier = Modifier.padding(top = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                dayNotifications.take(15).forEach { notif ->
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = "${notif.appLabel} · ${notif.senderOrTitle}",
                                            style = MaterialTheme.typography.labelLarge,
                                            modifier = Modifier.weight(1f),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = formatTimeShort(notif.timestamp),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Text(
                                        text = notif.contentText,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
            }

            if (useDualPane) {
                VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Box(
                    modifier = Modifier
                        .weight(0.44f)
                        .fillMaxHeight()
                        .padding(24.dp),
                    contentAlignment = if (selectedMemory == null) Alignment.Center else Alignment.TopStart
                ) {
                    if (selectedMemory == null) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Surface(
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                shape = RoundedCornerShape(18.dp)
                            ) {
                                Icon(
                                    Icons.Rounded.AutoStories,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.padding(16.dp).size(28.dp)
                                )
                            }
                            Text("Select a memory", style = MaterialTheme.typography.titleLarge)
                            Text(
                                "Read notes, play voice reflections, and inspect photos alongside your timeline.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                        }
                    } else {
                        val type = MemoryType.entries.firstOrNull { it.name == selectedMemory.type } ?: MemoryType.NOTE
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Text(
                                "MEMORY DETAIL",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.tertiary
                            )
                            Text(
                                selectedMemory.title.ifBlank { type.name.replace('_', ' ').lowercase().replaceFirstChar { it.uppercase() } },
                                style = MaterialTheme.typography.headlineMedium
                            )
                            Surface(
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Text(type.name.replace('_', ' '), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSecondaryContainer)
                                    Text(
                                        "${selectedMemory.sourceApp?.takeIf { it.isNotBlank() } ?: "Journal capture"} · ${formatDayHeader(selectedMemory.dayKey)} · ${formatTimeShort(selectedMemory.createdAt)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                }
                            }
                            if (selectedMemory.body.isNotBlank()) {
                                Text(selectedMemory.body, style = MaterialTheme.typography.bodyLarge)
                            }
                            if (!selectedMemory.photoPath.isNullOrBlank()) {
                                AsyncImage(
                                    model = File(selectedMemory.photoPath),
                                    contentDescription = selectedMemory.title.ifBlank { "Attached memory photo" },
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxWidth().height(260.dp).clip(RoundedCornerShape(16.dp))
                                )
                            }
                            if (!selectedMemory.audioPath.isNullOrBlank()) {
                                Surface(
                                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth().clickable { onTogglePlayAudio(selectedMemory.audioPath) }
                                ) {
                                    Row(
                                        Modifier.padding(14.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Icon(
                                            if (playingAudioPath == selectedMemory.audioPath) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                            contentDescription = stringResource(R.string.cd_play_voice)
                                        )
                                        Text(
                                            if (playingAudioPath == selectedMemory.audioPath) "Playing voice memo" else "Play voice memo (${selectedMemory.audioDurationSec}s)",
                                            style = MaterialTheme.typography.labelLarge
                                        )
                                    }
                                }
                            }
                            if (!selectedMemory.placeName.isNullOrBlank()) {
                                Text("Place · ${selectedMemory.placeName}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.tertiary)
                            }
                            if (selectedMemory.amount != null && selectedMemory.amount > 0.0) {
                                Text("Amount · ₹${LocalJournalSummarizer.formatMoney(selectedMemory.amount)}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.secondary)
                            }
                            TextButton(onClick = { onDeleteMemory(selectedMemory.id); openedMemoryId = null }) {
                                Text("Delete memory")
                            }
                        }
                    }
                }
            }
        }

        if (!useDualPane) {
            selectedMemory?.let { entry ->
                val type = MemoryType.entries.firstOrNull { it.name == entry.type } ?: MemoryType.NOTE
                StudioMemoryDetailSheet(
                    title = entry.title.ifBlank { type.name.replace('_', ' ').lowercase().replaceFirstChar { it.uppercase() } },
                    category = type.name.replace('_', ' '),
                    source = entry.sourceApp?.takeIf { it.isNotBlank() } ?: "Journal capture",
                    timestamp = "${formatDayHeader(entry.dayKey)} · ${formatTimeShort(entry.createdAt)}",
                    onDismiss = { openedMemoryId = null },
                    content = {
                        if (entry.body.isNotBlank()) Text(entry.body, style = MaterialTheme.typography.bodyLarge)
                        if (!entry.photoPath.isNullOrBlank()) {
                            AsyncImage(model = File(entry.photoPath), contentDescription = entry.title.ifBlank { "Attached memory photo" }, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxWidth().height(220.dp).clip(RoundedCornerShape(14.dp)))
                        }
                        if (!entry.audioPath.isNullOrBlank()) {
                            Surface(color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f), shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth().clickable { onTogglePlayAudio(entry.audioPath) }) {
                                Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Icon(if (playingAudioPath == entry.audioPath) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, contentDescription = null)
                                    Text(if (playingAudioPath == entry.audioPath) "Playing voice memo" else "Play voice memo (${entry.audioDurationSec}s)", style = MaterialTheme.typography.labelLarge)
                                }
                            }
                        }
                        if (!entry.placeName.isNullOrBlank()) Text("Place · ${entry.placeName}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.tertiary)
                        if (entry.amount != null && entry.amount > 0.0) Text("Amount · ₹${LocalJournalSummarizer.formatMoney(entry.amount)}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.secondary)
                    },
                    tertiaryAction = { TextButton(onClick = { onDeleteMemory(entry.id); openedMemoryId = null }) { Text("Delete memory") } }
                )
            }
        }
    }
}

@Composable
private fun DailyDigestHeroCard(
    digest: DailyDigestEntity?,
    notificationCount: Int,
    entryCount: Int,
    totalSpent: Double,
    expanded: Boolean,
    onToggleExpand: () -> Unit,
    onRefreshDigest: () -> Unit,
    onClickEntries: () -> Unit,
    onClickSignals: () -> Unit,
    onClickSpent: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        shape = MaterialTheme.shapes.large,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(108.dp)
            ) {
                Image(
                    painter = painterResource(R.drawable.img_journal_banner),
                    contentDescription = stringResource(R.string.cd_journal_banner),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    Color.Black.copy(alpha = 0.15f),
                                    Color.Black.copy(alpha = 0.65f)
                                )
                            )
                        )
                )
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "EVENING JOURNAL DIGEST",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.secondaryContainer
                        )
                        Text(
                            text = digest?.headline ?: "$notificationCount signals ready to summarize",
                            style = MaterialTheme.typography.titleLarge,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Surface(
                        color = MaterialTheme.colorScheme.primary,
                        shape = CircleShape
                    ) {
                        IconButton(
                            onClick = onRefreshDigest,
                            modifier = Modifier
                                .testTag("refresh_digest_button")
                        ) {
                            Icon(
                                Icons.Rounded.Refresh,
                                contentDescription = stringResource(R.string.cd_refresh_digest),
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }

            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (digest == null) {
                    Text(
                        text = "Your local TextRank journal digest runs automatically each evening, or tap Refresh anytime to weave today's chats, Gmail, expenses, and notes into a summary.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Button(
                        onClick = onRefreshDigest,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary
                        ),
                        modifier = Modifier.testTag("generate_digest_button")
                    ) {
                        Icon(Icons.Rounded.AutoStories, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Summarize Day Locally")
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        DigestStatTile(
                            label = "ENTRIES",
                            value = entryCount.toString(),
                            valueColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            onClick = onClickEntries,
                            modifier = Modifier.weight(1f).testTag("digest_stat_entries")
                        )
                        DigestStatTile(
                            label = "SIGNALS",
                            value = notificationCount.toString(),
                            valueColor = MaterialTheme.colorScheme.tertiary,
                            onClick = onClickSignals,
                            enabled = notificationCount > 0,
                            modifier = Modifier.weight(1f).testTag("digest_stat_signals")
                        )
                        DigestStatTile(
                            label = "SPENT",
                            value = if (totalSpent > 0.0) "₹${LocalJournalSummarizer.formatMoney(totalSpent)}" else "—",
                            valueColor = MaterialTheme.colorScheme.secondary,
                            onClick = onClickSpent,
                            modifier = Modifier.weight(1f).testTag("digest_stat_spent")
                        )
                    }
                    Text(
                        text = digest.narrative,
                        style = MaterialTheme.typography.bodyLarge
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(onClick = onToggleExpand)
                            .padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (expanded) "Hide breakdown & takeaways" else "Read chats, Gmail, spending & takeaways",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Icon(
                            imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = "Expand digest",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }

                    AnimatedVisibility(visible = expanded) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            DigestClusterRow("Conversations", digest.conversationsSummary)
                            DigestClusterRow("Gmail & Inbox", digest.gmailSummary)
                            DigestClusterRow("Spending & Splits", digest.spendingSummary)
                            DigestClusterRow("Places & Notes", digest.placesNotesSummary)
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            Text(
                                text = "KEY EXTRACTED TAKEAWAYS",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = digest.keyTakeaways,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Synthesized locally at ${formatTimeShort(digest.generatedAt)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DigestStatTile(
    label: String,
    value: String,
    valueColor: Color,
    onClick: () -> Unit,
    enabled: Boolean = true,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(12.dp),
        modifier = modifier.heightIn(min = 54.dp)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
                if (enabled) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                        modifier = Modifier.size(12.dp)
                    )
                }
            }
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = valueColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun DigestClusterRow(label: String, detail: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = label.uppercase(),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.secondary
        )
        Text(
            text = detail,
            style = MaterialTheme.typography.bodyMedium
        )
    }
}

@Composable
private fun MemoryTimelineCard(
    entry: MemoryEntryEntity,
    isPlayingAudio: Boolean,
    onTogglePlayAudio: (String) -> Unit,
    onDelete: () -> Unit,
    onOpen: () -> Unit
) {
    val type = MemoryType.entries.firstOrNull { it.name == entry.type } ?: MemoryType.NOTE
    val accentColor = when (type) {
        MemoryType.EXPENSE -> MaterialTheme.colorScheme.secondary
        MemoryType.PLACE_EVENT -> MaterialTheme.colorScheme.tertiary
        MemoryType.VOICE -> MaterialTheme.colorScheme.primary
        MemoryType.PHOTO -> MaterialTheme.colorScheme.secondary
        else -> MaterialTheme.colorScheme.primary
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth().clickable(onClick = onOpen)
    ) {
        Row(modifier = Modifier.fillMaxWidth().height(androidx.compose.foundation.layout.IntrinsicSize.Min)) {
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .fillMaxHeight()
                    .background(accentColor)
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Surface(
                            color = accentColor.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = entry.sourceApp ?: type.name.replace('_', ' '),
                                style = MaterialTheme.typography.labelSmall,
                                color = accentColor,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                        Text(
                            text = formatTimeShort(entry.createdAt),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(
                        onClick = onDelete
                    ) {
                        Icon(
                            Icons.Rounded.DeleteOutline,
                            contentDescription = stringResource(R.string.cd_delete_entry),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                if (entry.title.isNotBlank()) {
                    Text(
                        text = entry.title,
                        style = MaterialTheme.typography.titleMedium
                    )
                }

                if (entry.body.isNotBlank()) {
                    Text(
                        text = entry.body,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 4,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (!entry.audioPath.isNullOrBlank()) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onTogglePlayAudio(entry.audioPath) }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = if (isPlayingAudio) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = stringResource(R.string.cd_play_voice),
                                tint = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Text(
                                text = if (isPlayingAudio) "Playing voice memo..." else "Play voice memo (${entry.audioDurationSec}s)",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }
                }

                if (!entry.photoPath.isNullOrBlank()) {
                    AsyncImage(
                        model = File(entry.photoPath),
                        contentDescription = entry.title.ifBlank { "Attached memory photo" },
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(165.dp)
                            .clip(RoundedCornerShape(12.dp))
                    )
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (!entry.placeName.isNullOrBlank()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                Icons.Rounded.Place,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.tertiary,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = entry.placeName,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.tertiary
                            )
                        }
                    }
                    if (entry.amount != null && entry.amount > 0.0) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                Icons.Rounded.Payments,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = "₹${LocalJournalSummarizer.formatMoney(entry.amount)}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.secondary
                            )
                        }
                    }
                }
            }
        }
    }
}
