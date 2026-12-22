package com.example.ui

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Contacts
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.MarkChatUnread
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.local.AppFilter
import com.example.data.local.CapturedNotificationEntity
import com.example.data.local.ContactWatchRuleEntity
import com.example.data.local.DeliveryMode
import com.example.data.local.ExpenseSplitEntity
import com.example.data.local.KnownPersonEntity
import com.example.data.local.NotificationCategory
import com.example.data.local.RembrandtSettings
import com.example.data.local.SmsRecordEntity
import com.example.data.local.currentDayKey
import com.example.data.local.formatTimeShort
import com.example.domain.DeviceContact
import com.example.domain.LocalJournalSummarizer
import com.example.domain.PeopleResolver
import java.io.File

enum class WatchersMode {
    ALL,
    REPLIES_ONLY,
    UPI_ONLY
}

private enum class WatchersTab(val label: String) {
    REPLIES("Reply Watchdog"),
    UPI("UPI & Splits")
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WatchersScreen(
    settings: RembrandtSettings,
    unrepliedMessages: List<CapturedNotificationEntity>,
    watchRules: List<ContactWatchRuleEntity>,
    expenses: List<ExpenseSplitEntity>,
    smsRecords: List<SmsRecordEntity>,
    deviceContacts: List<DeviceContact>,
    knownPeople: List<KnownPersonEntity>,
    hasContactsPermission: Boolean,
    notificationAccessGranted: Boolean,
    listenerConnected: Boolean,
    onRescanActiveNotifications: () -> Unit,
    onContactsPermissionChanged: () -> Unit,
    onConfirmContact: (String, DeviceContact) -> Unit,
    onLinkNicknameToKnown: (String, KnownPersonEntity) -> Unit,
    onSaveUnknownPerson: (String, String, String) -> Unit,
    onDeleteKnownPerson: (String) -> Unit,
    onAddWatchRule: (String, AppFilter, Int, DeliveryMode) -> Unit,
    onToggleWatchRule: (String, Boolean) -> Unit,
    onDeleteWatchRule: (String) -> Unit,
    onMarkReplied: (String) -> Unit,
    onDraftReply: (CapturedNotificationEntity) -> Unit,
    onMarkNotificationSpamOrPromo: (CapturedNotificationEntity) -> Unit,
    onNudgeNow: (CapturedNotificationEntity) -> Unit,
    onUpdateUpiMode: (DeliveryMode) -> Unit,
    onOpenNewExpense: () -> Unit,
    onAttachBillToExpense: (String, Uri) -> Unit,
    onToggleExpenseSettled: (String, Boolean) -> Unit,
    onDeleteExpense: (String) -> Unit,
    mode: WatchersMode = WatchersMode.ALL,
    showHeader: Boolean = true,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var selectedTab by remember {
        mutableStateOf(
            if (mode == WatchersMode.UPI_ONLY) WatchersTab.UPI else WatchersTab.REPLIES
        )
    }
    val activeTab = when (mode) {
        WatchersMode.REPLIES_ONLY -> WatchersTab.REPLIES
        WatchersMode.UPI_ONLY -> WatchersTab.UPI
        WatchersMode.ALL -> selectedTab
    }
    var showAddRuleDialog by remember { mutableStateOf(false) }
    var showPeopleDirectory by remember { mutableStateOf(false) }
    var showBatteryGuideDialog by remember { mutableStateOf(false) }
    var attachTargetExpenseId by remember { mutableStateOf<String?>(null) }
    var openedWatchRule by remember { mutableStateOf<ContactWatchRuleEntity?>(null) }

    val billPhotoPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        val expenseId = attachTargetExpenseId
        if (uri != null && expenseId != null) {
            onAttachBillToExpense(expenseId, uri)
        }
        attachTargetExpenseId = null
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        if (showHeader || mode == WatchersMode.ALL) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (showHeader) {
                        StudioScreenHeader(
                            eyebrow = "MEMORY STUDIO · WATCHERS",
                            title = "Watchers",
                            description = "Keep track of replies, people and shared expenses."
                        )
                    }
                    if (mode == WatchersMode.ALL) {
                        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                            WatchersTab.entries.forEachIndexed { idx, tab ->
                                SegmentedButton(
                                    selected = activeTab == tab,
                                    onClick = { selectedTab = tab },
                                    shape = SegmentedButtonDefaults.itemShape(idx, WatchersTab.entries.size)
                                ) {
                                    Text(tab.label)
                                }
                            }
                        }
                    }
                }
            }
        }

        if (activeTab == WatchersTab.REPLIES) {
            if (!notificationAccessGranted || !listenerConnected) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = if (!notificationAccessGranted) {
                                MaterialTheme.colorScheme.errorContainer
                            } else {
                                MaterialTheme.colorScheme.secondaryContainer
                            }
                        ),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.WarningAmber,
                                    contentDescription = null,
                                    tint = if (!notificationAccessGranted) {
                                        MaterialTheme.colorScheme.onErrorContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSecondaryContainer
                                    }
                                )
                                Text(
                                    text = if (!notificationAccessGranted) {
                                        "Notification Reader is OFF"
                                    } else {
                                        "Notification Reader paused by OS"
                                    },
                                    style = MaterialTheme.typography.titleMedium,
                                    color = if (!notificationAccessGranted) {
                                        MaterialTheme.colorScheme.onErrorContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSecondaryContainer
                                    }
                                )
                            }
                            Text(
                                text = if (!notificationAccessGranted) {
                                    "Rembrandt cannot see WhatsApp or Gmail notifications yet. Turn on Notification Access for Rembrandt.\nTip (Android 13+ / ColorOS): if the toggle is greyed out, tap App Info → ⋮ (top right) → Allow restricted settings."
                                } else {
                                    "Notification Access is on, but the phone OS hasn't bound the reader after an update or background sleep. Tap Reconnect & Scan to pull existing unread chats."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = if (!notificationAccessGranted) {
                                    MaterialTheme.colorScheme.onErrorContainer
                                } else {
                                    MaterialTheme.colorScheme.onSecondaryContainer
                                }
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                if (!notificationAccessGranted) {
                                    Button(
                                        onClick = {
                                            context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                                        },
                                        modifier = Modifier.testTag("enable_notification_reader_button")
                                    ) {
                                        Text("Enable Reader")
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            val appInfoIntent = Intent(
                                                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                                Uri.parse("package:${context.packageName}")
                                            )
                                            context.startActivity(appInfoIntent)
                                        }
                                    ) {
                                        Text("App Info")
                                    }
                                } else {
                                    Button(
                                        onClick = onRescanActiveNotifications,
                                        modifier = Modifier.testTag("reconnect_listener_button")
                                    ) {
                                        Text("Reconnect & Scan")
                                    }
                                    OutlinedButton(
                                        onClick = { showBatteryGuideDialog = true }
                                    ) {
                                        Text("Prevent Sleep")
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                                        }
                                    ) {
                                        Text("Reader Settings")
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = MaterialTheme.shapes.medium,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text("How WhatsApp & Mail Watchdog works", style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = "• Pick from Contacts for exact name + phone matching, or enter a WhatsApp group name / email sender.\n• Group chats are identified automatically: watching a contact catches their messages inside groups too, and watching a group name catches any message in that group.\n• Swiping a notification away keeps the reminder active until you open/reply in the app or tap Mark Replied.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Contact & Gmail Rules (${watchRules.size})",
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = { showPeopleDirectory = true }) {
                        Text("People (${knownPeople.size})")
                    }
                    Button(
                        onClick = { showAddRuleDialog = true },
                        modifier = Modifier.testTag("add_watch_rule_button")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Add")
                    }
                }
            }

            if (watchRules.isEmpty()) {
                item {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = MaterialTheme.shapes.medium,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text("No reply rules yet", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = "Add contacts from WhatsApp, Gmail senders, or keywords like \"invoice\" so Rembrandt overlays a reminder if you haven't replied in 10 minutes.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                items(watchRules, key = { it.id }) { rule ->
                    val filterLabel = AppFilter.entries.firstOrNull { it.name == rule.appFilter }?.label
                        ?: rule.appFilter
                    val modeLabel = DeliveryMode.entries.firstOrNull { it.name == rule.deliveryMode }?.label
                        ?: rule.deliveryMode
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f).clickable { openedWatchRule = rule }) {
                                Text(rule.contactName, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    text = "$filterLabel · ${rule.delayMinutes}m grace · $modeLabel",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text("View rule", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.tertiary)
                            }
                            Switch(
                                checked = rule.isEnabled,
                                onCheckedChange = { onToggleWatchRule(rule.id, it) }
                            )
                            IconButton(onClick = { onDeleteWatchRule(rule.id) }) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete rule")
                            }
                        }
                    }
                }
            }

            item {
                Spacer(Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Awaiting Reply (${unrepliedMessages.size})",
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(
                        onClick = onRescanActiveNotifications,
                        modifier = Modifier.testTag("scan_active_shade_button")
                    ) {
                        Icon(
                            Icons.Rounded.Refresh,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text("Scan Shade")
                    }
                }
            }

            if (unrepliedMessages.isEmpty()) {
                item {
                    Text(
                        text = "All caught up — no pending WhatsApp, Gmail, or SMS messages waiting for a reply.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                items(unrepliedMessages, key = { it.id }) { msg ->
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        imageVector = if (msg.category == NotificationCategory.EMAIL.name) {
                                            Icons.Rounded.Email
                                        } else {
                                            Icons.Rounded.MarkChatUnread
                                        },
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = "${msg.senderOrTitle} · ${msg.appLabel}",
                                        style = MaterialTheme.typography.titleSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Text(
                                    text = formatTimeShort(msg.timestamp),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                text = msg.contentText,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (msg.wasSwipedAway) {
                                Text(
                                    text = "Notification swiped away • reminder still active",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                OutlinedButton(onClick = { onDraftReply(msg) }) {
                                    Icon(Icons.Rounded.Email, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Draft Reply")
                                }
                                OutlinedButton(onClick = { onNudgeNow(msg) }) {
                                    Icon(Icons.Rounded.NotificationsActive, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Nudge")
                                }
                                Button(onClick = { onMarkReplied(msg.id) }) {
                                    Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Mark Replied")
                                }
                                TextButton(onClick = { onMarkNotificationSpamOrPromo(msg) }) {
                                    Text("Promo/Spam")
                                }
                            }
                        }
                    }
                }
            }
        } else {
            // UPI & Splits tab
            item {
                val monthPrefix = currentDayKey().take(7)
                val monthlyExpenseTotal = LocalJournalSummarizer.calculateMonthlyExpenseTotal(
                    monthPrefix = monthPrefix,
                    smsRecords = smsRecords,
                    expenses = expenses
                )
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("This Month's Expenses Summary", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = "Logged UPI splits + non-spam debit SMS",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = "₹${LocalJournalSummarizer.formatMoney(monthlyExpenseTotal)}",
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Post-UPI Payment Prompt Mode",
                            style = MaterialTheme.typography.titleSmall
                        )
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            DeliveryMode.entries.forEach { mode ->
                                FilterChip(
                                    selected = settings.upiPromptMode == mode,
                                    onClick = { onUpdateUpiMode(mode) },
                                    label = { Text(mode.label) }
                                )
                            }
                        }
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "UPI Expenses & Splits (${expenses.size})",
                        style = MaterialTheme.typography.titleLarge
                    )
                    Button(
                        onClick = onOpenNewExpense,
                        modifier = Modifier.testTag("log_upi_expense_button")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Log / Split")
                    }
                }
            }

            if (expenses.isEmpty()) {
                item {
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = MaterialTheme.shapes.medium,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text("No UPI expenses recorded yet", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = "When GPay, PhonePe, Paytm, or BHIM fires a payment notification, Rembrandt asks if you want to split it and attach a bill photo.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                items(expenses, key = { it.id }) { expense ->
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        Icons.Rounded.Payments,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.secondary
                                    )
                                    Column {
                                        Text(expense.merchant, style = MaterialTheme.typography.titleMedium)
                                        Text(
                                            text = "${expense.upiApp} · ${formatTimeShort(expense.createdAt)}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                Text(
                                    text = "₹${LocalJournalSummarizer.formatMoney(expense.totalAmount)}",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }

                            if (expense.peopleCount > 1) {
                                val who = if (expense.participants.isNotBlank()) " with ${expense.participants}" else ""
                                Text(
                                    text = "Split ${expense.peopleCount} ways · ₹${LocalJournalSummarizer.formatMoney(expense.perPersonAmount)} each$who",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.tertiary
                                )
                            }

                            expense.billPhotoPath?.let { path ->
                                AsyncImage(
                                    model = File(path),
                                    contentDescription = "Receipt photo for ${expense.merchant}",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(130.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedButton(onClick = {
                                    attachTargetExpenseId = expense.id
                                    billPhotoPicker.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                }) {
                                    Icon(Icons.Rounded.ReceiptLong, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(if (expense.billPhotoPath == null) "Attach Bill" else "Replace Bill")
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    if (expense.peopleCount > 1) {
                                        FilterChip(
                                            selected = expense.isSettled,
                                            onClick = { onToggleExpenseSettled(expense.id, !expense.isSettled) },
                                            label = { Text(if (expense.isSettled) "Settled" else "Pending") }
                                        )
                                    }
                                    IconButton(onClick = { onDeleteExpense(expense.id) }) {
                                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete expense")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    openedWatchRule?.let { rule ->
        val filterLabel = AppFilter.entries.firstOrNull { it.name == rule.appFilter }?.label ?: rule.appFilter
        val modeLabel = DeliveryMode.entries.firstOrNull { it.name == rule.deliveryMode }?.label ?: rule.deliveryMode
        StudioMemoryDetailSheet(
            title = rule.contactName,
            category = if (rule.isEnabled) "Reply watcher active" else "Reply watcher paused",
            source = "Watchers · $filterLabel",
            timestamp = "${rule.delayMinutes} minute grace period",
            onDismiss = { openedWatchRule = null },
            content = {
                Text("HOW THIS WATCHER WORKS", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.tertiary)
                Text("Rembrandt watches matching $filterLabel notifications for this contact, group or sender. If no reply is detected within ${rule.delayMinutes} minutes, it uses the selected alert style: $modeLabel.", style = MaterialTheme.typography.bodyMedium)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Watcher enabled")
                    Switch(checked = rule.isEnabled, onCheckedChange = { onToggleWatchRule(rule.id, it); openedWatchRule = rule.copy(isEnabled = it) })
                }
            },
            tertiaryAction = { TextButton(onClick = { onDeleteWatchRule(rule.id); openedWatchRule = null }) { Text("Delete rule") } },
            secondaryAction = { OutlinedButton(onClick = { openedWatchRule = null }) { Text("Close") } }
        )
    }

    if (showAddRuleDialog) {
        AddWatchRuleDialog(
            defaultMode = settings.defaultReplyMode,
            deviceContacts = deviceContacts,
            knownPeople = knownPeople,
            hasContactsPermission = hasContactsPermission,
            onContactsPermissionChanged = onContactsPermissionChanged,
            onConfirmContact = onConfirmContact,
            onLinkNicknameToKnown = onLinkNicknameToKnown,
            onSaveUnknownPerson = onSaveUnknownPerson,
            onDismiss = { showAddRuleDialog = false },
            onSave = { name, filter, delayMins, mode ->
                onAddWatchRule(name, filter, delayMins, mode)
                showAddRuleDialog = false
            }
        )
    }

    if (showPeopleDirectory) {
        PeopleDirectoryDialog(
            knownPeople = knownPeople,
            onDeletePerson = onDeleteKnownPerson,
            onDismiss = { showPeopleDirectory = false }
        )
    }

    if (showBatteryGuideDialog) {
        AlertDialog(
            onDismissRequest = { showBatteryGuideDialog = false },
            icon = { Icon(Icons.Rounded.WarningAmber, contentDescription = null) },
            title = { Text("Keep Reader Active in Background") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Phone OS battery savers (especially Xiaomi / HyperOS, Oppo, Realme, Samsung) suspend the Notification Reader when the app is closed for some time.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(
                        text = "To keep it running continuously without interruption:\n" +
                            "1. Battery Saver: Set to 'No restrictions'\n" +
                            "2. Autostart: Turn ON in App Info (Xiaomi / Oppo / Vivo)\n" +
                            "3. Lock in Recents: In the app switcher, long-press Rembrandt and tap the Lock icon",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val appInfoIntent = Intent(
                            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            Uri.parse("package:${context.packageName}")
                        )
                        context.startActivity(appInfoIntent)
                        showBatteryGuideDialog = false
                    }
                ) {
                    Text("Open App Info")
                }
            },
            dismissButton = {
                TextButton(onClick = { showBatteryGuideDialog = false }) {
                    Text("Close")
                }
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AddWatchRuleDialog(
    defaultMode: DeliveryMode,
    deviceContacts: List<DeviceContact>,
    knownPeople: List<KnownPersonEntity>,
    hasContactsPermission: Boolean,
    onContactsPermissionChanged: () -> Unit,
    onConfirmContact: (String, DeviceContact) -> Unit,
    onLinkNicknameToKnown: (String, KnownPersonEntity) -> Unit,
    onSaveUnknownPerson: (String, String, String) -> Unit,
    onDismiss: () -> Unit,
    onSave: (String, AppFilter, Int, DeliveryMode) -> Unit
) {
    var contactName by remember { mutableStateOf("") }
    var linkedNote by remember { mutableStateOf<String?>(null) }
    var showContactPicker by remember { mutableStateOf(false) }
    var appFilter by remember { mutableStateOf(AppFilter.WHATSAPP) }
    var delayMinutes by remember { mutableIntStateOf(10) }
    var deliveryMode by remember { mutableStateOf(defaultMode) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Watch Contact, Group, or Sender") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = { showContactPicker = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("pick_watch_contact_button")
                ) {
                    Icon(Icons.Rounded.Contacts, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Pick from Contacts (${deviceContacts.size})")
                }
                OutlinedTextField(
                    value = contactName,
                    onValueChange = {
                        contactName = it
                        linkedNote = null
                    },
                    label = { Text("Contact, group name, or email sender") },
                    placeholder = { Text("e.g. Rohan Sharma, Family Group, invoice") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("watch_rule_name_input")
                )
                linkedNote?.let { note ->
                    Text(
                        text = note,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.tertiary
                    )
                }
                val typedNames = remember(contactName) {
                    PeopleResolver.extractParticipantNames(contactName)
                }
                if (typedNames.isNotEmpty() && linkedNote == null) {
                    PeopleResolutionSection(
                        detectedNames = typedNames.take(1),
                        deviceContacts = deviceContacts,
                        knownPeople = knownPeople,
                        hasContactsPermission = hasContactsPermission,
                        onContactsPermissionChanged = onContactsPermissionChanged,
                        onConfirmContact = { alias, contact ->
                            onConfirmContact(alias, contact)
                            linkedNote = "Matched phonebook contact (${contact.phoneOrHandle.ifBlank { contact.displayName }})"
                        },
                        onLinkNicknameToKnown = { nick, person ->
                            onLinkNicknameToKnown(nick, person)
                            linkedNote = "Linked nickname \"$nick\" to ${person.displayName}"
                        },
                        onSaveUnknownPerson = onSaveUnknownPerson,
                        onNameNormalized = { _, resolved -> contactName = resolved }
                    )
                }
                Text("App", style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    AppFilter.entries.forEach { filter ->
                        FilterChip(
                            selected = appFilter == filter,
                            onClick = { appFilter = filter },
                            label = { Text(filter.label) }
                        )
                    }
                }
                Text("Remind if unreplied after", style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(1, 5, 10, 15, 30, 60, 120).forEach { mins ->
                        FilterChip(
                            selected = delayMinutes == mins,
                            onClick = { delayMinutes = mins },
                            label = { Text(if (mins >= 60) "${mins / 60}h" else "${mins}m") }
                        )
                    }
                }
                OutlinedTextField(
                    value = delayMinutes.toString(),
                    onValueChange = { raw -> raw.toIntOrNull()?.let { delayMinutes = it.coerceIn(1, 10080) } },
                    label = { Text("Custom minutes (1–10080)") },
                    supportingText = { Text("Set any delay from 1 minute to 7 days.") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Alert Style", style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    DeliveryMode.entries.forEach { mode ->
                        FilterChip(
                            selected = deliveryMode == mode,
                            onClick = { deliveryMode = mode },
                            label = { Text(mode.label) }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(contactName, appFilter, delayMinutes, deliveryMode) },
                enabled = contactName.isNotBlank(),
                modifier = Modifier.testTag("save_watch_rule_button")
            ) {
                Text("Save Rule")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )

    if (showContactPicker) {
        ContactPickerDialog(
            deviceContacts = deviceContacts,
            knownPeople = knownPeople,
            hasContactsPermission = hasContactsPermission,
            onContactsPermissionChanged = onContactsPermissionChanged,
            onSelectContact = { contact ->
                onConfirmContact(contact.displayName, contact)
                contactName = contact.displayName
                linkedNote = "Linked to contact (${contact.phoneOrHandle.ifBlank { "phonebook" }})"
                showContactPicker = false
            },
            onSelectKnownPerson = { person ->
                contactName = person.displayName
                val extra = buildList {
                    if (person.phoneOrHandle.isNotBlank()) add(person.phoneOrHandle)
                    if (person.nicknameList().isNotEmpty()) add("aka ${person.nicknameList().joinToString(", ")}")
                }.joinToString(" • ")
                linkedNote = if (extra.isNotBlank()) "Linked ($extra)" else "Linked saved person"
                showContactPicker = false
            },
            onDismiss = { showContactPicker = false }
        )
    }
}
