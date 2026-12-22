package com.example.ui

import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.AppFilter
import com.example.data.local.CapturedNotificationEntity
import com.example.data.local.ContactWatchRuleEntity
import com.example.data.local.DeliveryMode
import com.example.data.local.EmailGenre
import com.example.data.local.ExpenseSplitEntity
import com.example.data.local.GmailMessageEntity
import com.example.data.local.KnownPersonEntity
import com.example.data.local.RembrandtSettings
import com.example.data.local.SmsCategory
import com.example.data.local.SmsRecordEntity
import com.example.domain.DeviceContact
import com.example.domain.SmartInboxConversation
import com.example.system.CallLogRecord
import com.example.system.GmailSyncClient

enum class InboxHubSegment(val label: String) {
    ATTENTION("Attention"),
    WATCHDOG("Watchdog"),
    ARCHIVE("Archive")
}

@Composable
fun InboxHubScreen(
    allRecentNotifications: List<CapturedNotificationEntity>,
    unrepliedMessages: List<CapturedNotificationEntity>,
    watchRules: List<ContactWatchRuleEntity>,
    expenses: List<ExpenseSplitEntity>,
    smsRecords: List<SmsRecordEntity>,
    gmailMessages: List<GmailMessageEntity>,
    callLogs: List<CallLogRecord>,
    deviceContacts: List<DeviceContact>,
    knownPeople: List<KnownPersonEntity>,
    settings: RembrandtSettings,
    permissionHealth: PermissionHealth,
    listenerConnected: Boolean,
    isScanningCallLogs: Boolean,
    isScanningSms: Boolean,
    isSyncingGmail: Boolean,
    gmailSyncStatus: String?,
    gmailSyncRange: GmailSyncClient.GmailSyncRange,
    onOpenSettings: () -> Unit,
    onOpenSearch: () -> Unit = {},
    onArchiveSmart: (List<String>) -> Unit,
    onMarkRepliedSmart: (List<String>) -> Unit,
    onSnoozeSmart: (List<String>, Long) -> Unit,
    onDraftSmartReply: (SmartInboxConversation) -> Unit,
    onRescanActiveNotifications: () -> Unit,
    onRefreshPermissions: () -> Unit,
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
    onScanCallLogs: () -> Unit,
    onSelectGmailSyncRange: (GmailSyncClient.GmailSyncRange) -> Unit,
    onScanPastSms: () -> Unit,
    onImportSmsAsExpense: (SmsRecordEntity) -> Unit,
    onMarkSmsCategory: (SmsRecordEntity, SmsCategory) -> Unit,
    onRestoreSms: (SmsRecordEntity) -> Unit,
    onStartGmailSync: () -> Unit,
    onSyncGmailWithToken: (String) -> Unit,
    onGmailSyncError: (String) -> Unit,
    onMarkEmailGenre: (GmailMessageEntity, EmailGenre) -> Unit,
    onWatchGmailSender: (GmailMessageEntity) -> Unit,
    onSaveGmailToTimeline: (GmailMessageEntity) -> Unit,
    onDraftEmailReply: (GmailMessageEntity) -> Unit,
    onDraftSmsReply: (SmsRecordEntity) -> Unit,
    initialSegment: InboxHubSegment = InboxHubSegment.ATTENTION,
    requestedSegment: InboxHubSegment? = null,
    onSegmentConsumed: () -> Unit = {},
    requestedNotificationId: String? = null,
    onNotificationRequestConsumed: () -> Unit = {},
    requestedEmailId: String? = null,
    onEmailRequestConsumed: () -> Unit = {},
    requestedSmsId: String? = null,
    onSmsRequestConsumed: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    var segment by rememberSaveable { mutableStateOf(initialSegment) }

    LaunchedEffect(requestedSegment) {
        if (requestedSegment != null) {
            segment = requestedSegment
            onSegmentConsumed()
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            StudioScreenHeader(
                eyebrow = "REMBRANDT · INBOX",
                title = "Inbox",
                description = "Needs a reply, active watch rules, and your searchable archive.",
                trailing = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = onOpenSearch,
                            modifier = Modifier.testTag("inbox_search_button")
                        ) {
                            Icon(
                                Icons.Rounded.Search,
                                contentDescription = stringResource(R.string.cd_search_archive)
                            )
                        }
                        IconButton(
                            onClick = onOpenSettings,
                            modifier = Modifier.testTag("inbox_settings_button")
                        ) {
                            Icon(
                                Icons.Rounded.Shield,
                                contentDescription = "Privacy and settings"
                            )
                        }
                    }
                }
            )
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                InboxHubSegment.entries.forEachIndexed { idx, tab ->
                    SegmentedButton(
                        selected = segment == tab,
                        onClick = { segment = tab },
                        shape = SegmentedButtonDefaults.itemShape(idx, InboxHubSegment.entries.size),
                        modifier = Modifier.testTag("inbox_hub_${tab.name.lowercase()}")
                    ) {
                        Text(tab.label, maxLines = 1)
                    }
                }
            }
        }

        when (segment) {
            InboxHubSegment.ATTENTION -> SmartInboxScreen(
                notifications = allRecentNotifications,
                emails = gmailMessages,
                smsRecords = smsRecords,
                onArchive = onArchiveSmart,
                onMarkReplied = onMarkRepliedSmart,
                onSnooze = onSnoozeSmart,
                onDraftReply = onDraftSmartReply,
                requestedNotificationId = requestedNotificationId,
                onNotificationRequestConsumed = onNotificationRequestConsumed,
                showHeader = false,
                modifier = Modifier.weight(1f)
            )
            InboxHubSegment.WATCHDOG -> WatchersScreen(
                settings = settings,
                unrepliedMessages = unrepliedMessages,
                watchRules = watchRules,
                expenses = expenses,
                smsRecords = smsRecords,
                deviceContacts = deviceContacts,
                knownPeople = knownPeople,
                hasContactsPermission = permissionHealth.readContactsGranted,
                notificationAccessGranted = permissionHealth.notificationAccess,
                listenerConnected = listenerConnected,
                onRescanActiveNotifications = onRescanActiveNotifications,
                onContactsPermissionChanged = onRefreshPermissions,
                onConfirmContact = onConfirmContact,
                onLinkNicknameToKnown = onLinkNicknameToKnown,
                onSaveUnknownPerson = onSaveUnknownPerson,
                onDeleteKnownPerson = onDeleteKnownPerson,
                onAddWatchRule = onAddWatchRule,
                onToggleWatchRule = onToggleWatchRule,
                onDeleteWatchRule = onDeleteWatchRule,
                onMarkReplied = onMarkReplied,
                onDraftReply = onDraftReply,
                onMarkNotificationSpamOrPromo = onMarkNotificationSpamOrPromo,
                onNudgeNow = onNudgeNow,
                onUpdateUpiMode = onUpdateUpiMode,
                onOpenNewExpense = onOpenNewExpense,
                onAttachBillToExpense = onAttachBillToExpense,
                onToggleExpenseSettled = onToggleExpenseSettled,
                onDeleteExpense = onDeleteExpense,
                mode = WatchersMode.REPLIES_ONLY,
                showHeader = false,
                modifier = Modifier.weight(1f)
            )
            InboxHubSegment.ARCHIVE -> InboxScreen(
                smsRecords = smsRecords,
                gmailMessages = gmailMessages,
                callLogs = callLogs,
                hasCallLogPermission = permissionHealth.readCallLogGranted,
                isScanningCallLogs = isScanningCallLogs,
                onScanCallLogs = onScanCallLogs,
                expenses = expenses,
                hasReadSmsPermission = permissionHealth.readSmsGranted,
                isScanningSms = isScanningSms,
                isSyncingGmail = isSyncingGmail,
                gmailSyncStatus = gmailSyncStatus,
                gmailSyncRange = gmailSyncRange,
                onSelectGmailSyncRange = onSelectGmailSyncRange,
                onRefreshPermissions = onRefreshPermissions,
                onScanPastSms = onScanPastSms,
                onImportSmsAsExpense = onImportSmsAsExpense,
                onMarkSmsCategory = onMarkSmsCategory,
                onRestoreSms = onRestoreSms,
                onStartGmailSync = onStartGmailSync,
                onSyncGmailWithToken = onSyncGmailWithToken,
                onGmailSyncError = onGmailSyncError,
                onMarkEmailGenre = onMarkEmailGenre,
                onWatchGmailSender = onWatchGmailSender,
                onSaveGmailToTimeline = onSaveGmailToTimeline,
                onDraftEmailReply = onDraftEmailReply,
                onDraftSmsReply = onDraftSmsReply,
                requestedEmailId = requestedEmailId,
                requestedSmsId = requestedSmsId,
                onEmailRequestConsumed = onEmailRequestConsumed,
                onSmsRequestConsumed = onSmsRequestConsumed,
                showHeader = false,
                modifier = Modifier.weight(1f)
            )
        }
    }
}
