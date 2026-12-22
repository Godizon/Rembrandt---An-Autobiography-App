package com.example.ui

import android.Manifest
import android.provider.CallLog
import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.CallSplit
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.LocalOffer
import androidx.compose.material.icons.rounded.MailOutline
import androidx.compose.material.icons.rounded.Phone
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.rounded.Report
import com.example.data.local.EmailGenre
import com.example.data.local.ExpenseSplitEntity
import com.example.data.local.GmailMessageEntity
import com.example.data.local.SmsCategory
import com.example.data.local.SmsRecordEntity
import com.example.data.local.TransactionDirection
import com.example.data.local.currentDayKey
import com.example.data.local.formatDayHeader
import com.example.data.local.formatTimeShort
import com.example.domain.LocalJournalSummarizer
import com.example.system.GmailSyncClient
import com.example.system.CallLogRecord
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.google.android.gms.auth.api.identity.Identity
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun InboxScreen(
    smsRecords: List<SmsRecordEntity>,
    gmailMessages: List<GmailMessageEntity>,
    callLogs: List<CallLogRecord>,
    hasCallLogPermission: Boolean,
    isScanningCallLogs: Boolean,
    onScanCallLogs: () -> Unit,
    expenses: List<ExpenseSplitEntity>,
    hasReadSmsPermission: Boolean,
    isScanningSms: Boolean,
    isSyncingGmail: Boolean,
    gmailSyncStatus: String?,
    gmailSyncRange: GmailSyncClient.GmailSyncRange,
    onSelectGmailSyncRange: (GmailSyncClient.GmailSyncRange) -> Unit,
    onRefreshPermissions: () -> Unit,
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
    requestedEmailId: String? = null,
    requestedSmsId: String? = null,
    onEmailRequestConsumed: () -> Unit = {},
    onSmsRequestConsumed: () -> Unit = {},
    showHeader: Boolean = true,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var activeTab by rememberSaveable { mutableStateOf(0) } // 0 = SMS, 1 = Gmail, 2 = Google Chat, 3 = Calls
    val (googleChatMessages, gmailOnlyMessages) = remember(gmailMessages) {
        gmailMessages.partition { it.subject.trimStart().startsWith("Chat", true) && it.subject.contains("•") }
    }
    val googleChatCount = googleChatMessages.size
    val gmailOnlyCount = gmailOnlyMessages.size
    var callSearch by rememberSaveable { mutableStateOf("") }
    var callFilter by rememberSaveable { mutableStateOf("All") }
    var smsFilter by rememberSaveable { mutableStateOf<SmsCategory?>(null) }
    var smsSearch by rememberSaveable { mutableStateOf("") }
    var gmailViewBySender by rememberSaveable { mutableStateOf(false) }
    var selectedGenre by rememberSaveable { mutableStateOf<EmailGenre?>(null) }
    var gmailSearch by rememberSaveable { mutableStateOf("") }
    var openedSmsId by rememberSaveable { mutableStateOf<String?>(null) }
    var openedEmailId by rememberSaveable { mutableStateOf<String?>(null) }
    var showGmailSetupHelp by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(requestedEmailId, gmailMessages) {
        if (requestedEmailId != null) {
            val match = gmailMessages.firstOrNull { it.id == requestedEmailId }
            if (match != null) {
                val isChat = match.subject.trimStart().startsWith("Chat", true) && match.subject.contains("•")
                activeTab = if (isChat) 2 else 1
                selectedGenre = null
                gmailSearch = ""
                openedEmailId = match.id
                onEmailRequestConsumed()
            }
        }
    }

    LaunchedEffect(requestedSmsId, smsRecords) {
        if (requestedSmsId != null) {
            val match = smsRecords.firstOrNull { it.id == requestedSmsId }
            if (match != null) {
                activeTab = 0
                smsFilter = null
                smsSearch = ""
                openedSmsId = match.id
                onSmsRequestConsumed()
            }
        }
    }

    val smsPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        onRefreshPermissions()
        if (granted) {
            onScanPastSms()
        }
    }

    val callLogPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        onRefreshPermissions()
        if (granted) onScanCallLogs()
    }

    val gmailAuthLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK && result.data != null) {
            try {
                val authResult = Identity.getAuthorizationClient(context)
                    .getAuthorizationResultFromIntent(result.data)
                val token = authResult.accessToken
                if (!token.isNullOrBlank()) {
                    showGmailSetupHelp = false
                    onSyncGmailWithToken(token)
                } else {
                    showGmailSetupHelp = true
                    onGmailSyncError("Gmail access token was not returned.")
                }
            } catch (e: Exception) {
                showGmailSetupHelp = true
                onGmailSyncError("Gmail sign-in failed: ${e.localizedMessage ?: "error"}")
            }
        } else {
            showGmailSetupHelp = true
            onGmailSyncError(
                GmailSyncClient.describeAuthorizationFailure(
                    context = context,
                    resultCode = result.resultCode,
                    data = result.data
                )
            )
        }
    }

    fun launchGmailAuthorize() {
        val activity = context.findActivity()
        if (activity == null) {
            onGmailSyncError("Open Rembrandt to authorize Gmail.")
            return
        }
        onStartGmailSync()
        Identity.getAuthorizationClient(activity)
            .authorize(GmailSyncClient.buildAuthorizationRequest())
            .addOnSuccessListener { authResult ->
                val pendingIntent = authResult.pendingIntent
                val token = authResult.accessToken
                if (authResult.hasResolution() && pendingIntent != null) {
                    val req = IntentSenderRequest.Builder(pendingIntent.intentSender).build()
                    gmailAuthLauncher.launch(req)
                } else if (!token.isNullOrBlank()) {
                    showGmailSetupHelp = false
                    onSyncGmailWithToken(token)
                } else {
                    showGmailSetupHelp = true
                    onGmailSyncError("Could not obtain Gmail token.")
                }
            }
            .addOnFailureListener { e ->
                showGmailSetupHelp = true
                onGmailSyncError(
                    "Google Play authorization unavailable: ${e.localizedMessage ?: "try again on a Play Services device"}"
                )
            }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (showHeader) {
                    StudioScreenHeader(
                        title = "Your Archive",
                        description = "Messages, money and correspondence, kept in one searchable archive.",
                        eyebrow = "MEMORY STUDIO · ARCHIVE"
                    )
                }
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item {
                        FilterChip(selected = activeTab == 0, onClick = { activeTab = 0 },
                            label = { Text("SMS · ${smsRecords.size}") }, modifier = Modifier.testTag("inbox_tab_sms"))
                    }
                    item {
                        FilterChip(selected = activeTab == 1, onClick = { activeTab = 1 },
                            label = { Text("Gmail · $gmailOnlyCount") },
                            modifier = Modifier.testTag("inbox_tab_gmail"))
                    }
                    item {
                        FilterChip(selected = activeTab == 2, onClick = { activeTab = 2 },
                            label = { Text("Google Chat · $googleChatCount") },
                            modifier = Modifier.testTag("inbox_tab_google_chat"))
                    }
                    item {
                        FilterChip(selected = activeTab == 3, onClick = { activeTab = 3 },
                            label = { Text("Calls · ${callLogs.size}") }, modifier = Modifier.testTag("inbox_tab_calls"))
                    }
                }
            }
        }

        if (activeTab == 0) {
            val monthPrefix = currentDayKey().take(7)
            val monthlyExpenseTotal = LocalJournalSummarizer.calculateMonthlyExpenseTotal(
                monthPrefix = monthPrefix,
                smsRecords = smsRecords,
                expenses = expenses
            )
            val debitsTotal = smsRecords
                .filter { it.category == SmsCategory.TRANSACTION.name && it.direction == TransactionDirection.DEBIT.name }
                .mapNotNull { it.amount }.sum()
            val creditsTotal = smsRecords
                .filter { it.category == SmsCategory.TRANSACTION.name && it.direction == TransactionDirection.CREDIT.name }
                .mapNotNull { it.amount }.sum()
            val promoSpamCount = smsRecords.count {
                it.category == SmsCategory.PROMOTION.name || it.category == SmsCategory.SPAM.name
            }

            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Historical SMS Scanner", style = MaterialTheme.typography.titleLarge)
                                Text(
                                    text = if (hasReadSmsPermission) {
                                        "Tap any SMS to read in full, split, or mark as Promo/Spam."
                                    } else {
                                        "Grant SMS permission to detect transactions, promos & deliveries."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Button(
                                onClick = {
                                    if (hasReadSmsPermission) onScanPastSms()
                                    else smsPermLauncher.launch(Manifest.permission.READ_SMS)
                                },
                                enabled = !isScanningSms,
                                modifier = Modifier.testTag("scan_sms_button")
                            ) {
                                if (isScanningSms) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.onPrimary
                                    )
                                } else {
                                    Icon(Icons.Rounded.Sms, contentDescription = null, modifier = Modifier.size(18.dp))
                                }
                                Spacer(Modifier.width(6.dp))
                                Text(if (hasReadSmsPermission) "Scan" else "Allow")
                            }
                        }

                        if (smsRecords.isNotEmpty() || expenses.isNotEmpty()) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "This Month's Expenses Summary",
                                            style = MaterialTheme.typography.titleSmall
                                        )
                                        Text(
                                            text = "Excludes SMS marked as Promo or Spam",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Text(
                                        text = "₹${LocalJournalSummarizer.formatMoney(monthlyExpenseTotal)}",
                                        style = MaterialTheme.typography.titleLarge,
                                        fontFamily = JetBrainsMonoFontFamily,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }

                        if (smsRecords.isNotEmpty()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                StatPill(
                                    label = "All Debits",
                                    value = "₹${LocalJournalSummarizer.formatMoney(debitsTotal)}",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.weight(1f)
                                )
                                StatPill(
                                    label = "Credits",
                                    value = "₹${LocalJournalSummarizer.formatMoney(creditsTotal)}",
                                    tint = MaterialTheme.colorScheme.tertiary,
                                    modifier = Modifier.weight(1f)
                                )
                                StatPill(
                                    label = "Promo/Spam",
                                    value = "$promoSpamCount",
                                    tint = MaterialTheme.colorScheme.secondary,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = smsSearch,
                        onValueChange = { smsSearch = it },
                        placeholder = { Text("Search merchant, bank, promo code…") },
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("sms_search_input")
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        item {
                            FilterChip(
                                selected = smsFilter == null,
                                onClick = { smsFilter = null },
                                label = { Text("All (${smsRecords.size})") }
                            )
                        }
                        items(SmsCategory.entries) { cat ->
                            val count = smsRecords.count { it.category == cat.name }
                            FilterChip(
                                selected = smsFilter == cat,
                                onClick = { smsFilter = if (smsFilter == cat) null else cat },
                                label = { Text("${cat.label} ($count)") }
                            )
                        }
                    }
                }
            }

            val filteredSms = smsRecords.filter { sms ->
                val matchesCat = smsFilter == null || sms.category == smsFilter?.name
                val q = smsSearch.trim().lowercase(Locale.ROOT)
                val matchesQuery = q.isBlank() ||
                    sms.address.lowercase(Locale.ROOT).contains(q) ||
                    sms.body.lowercase(Locale.ROOT).contains(q) ||
                    (sms.merchant?.lowercase(Locale.ROOT)?.contains(q) == true)
                matchesCat && matchesQuery
            }

            if (filteredSms.isEmpty()) {
                item {
                    EmptyVaultCard(
                        title = if (smsRecords.isEmpty()) "No past SMS scanned yet" else "No SMS match this filter",
                        body = if (smsRecords.isEmpty()) {
                            "Tap Scan above to locally index past bank debits, UPI alerts, offers, and delivery texts."
                        } else {
                            "Try clearing the search box or switching to All categories."
                        }
                    )
                }
            } else {
                items(filteredSms, key = { it.id }) { sms ->
                    SmsRecordCard(
                        sms = sms,
                        onOpen = { openedSmsId = sms.id },
                        onMarkSpam = { onMarkSmsCategory(sms, SmsCategory.SPAM) },
                        onAddExpense = { onImportSmsAsExpense(sms) },
                        onDraftReply = { onDraftSmsReply(sms) }
                    )
                }
            }
        } else if (activeTab == 1 || activeTab == 2) {
            val sourceMessages = if (activeTab == 2) googleChatMessages else gmailOnlyMessages
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(if (activeTab == 2) "Google Chat Archive" else "Gmail Reader & Categorizer", style = MaterialTheme.typography.titleLarge)
                                Text(
                                    text = gmailSyncStatus
                                        ?: if (activeTab == 2) "Chat conversations delivered through Gmail, kept separate from email." else "Tap any email to read inside Rembrandt, change genre, or mark Promo/Spam.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Button(
                                onClick = { launchGmailAuthorize() },
                                enabled = !isSyncingGmail,
                                modifier = Modifier.testTag("sync_gmail_button")
                            ) {
                                if (isSyncingGmail) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.onPrimary
                                    )
                                } else {
                                    Icon(Icons.Rounded.Sync, contentDescription = null, modifier = Modifier.size(18.dp))
                                }
                                Spacer(Modifier.width(6.dp))
                                Text("Sync")
                            }
                        }

                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = !gmailViewBySender,
                                onClick = { gmailViewBySender = false },
                                label = { Text("By Genre") }
                            )
                            FilterChip(
                                selected = gmailViewBySender,
                                onClick = { gmailViewBySender = true },
                                label = { Text("By Sender (${sourceMessages.map { it.senderEmail }.distinct().size})") }
                            )
                            TextButton(
                                onClick = { showGmailSetupHelp = !showGmailSetupHelp }
                            ) {
                                Text(if (showGmailSetupHelp) "Hide setup help" else "Connection help")
                            }
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "Sync window (40 = most recent overall, not limited to today):",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                GmailSyncClient.GmailSyncRange.entries.forEach { range ->
                                    FilterChip(
                                        selected = gmailSyncRange == range,
                                        onClick = { onSelectGmailSyncRange(range) },
                                        label = { Text(range.label) }
                                    )
                                }
                            }
                        }

                        if (showGmailSetupHelp) {
                            val appSha1 = remember(context) { GmailSyncClient.getAppSigningSha1(context) }
                            val pkgName = context.packageName
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = "Why Gmail cancels right after picking your account",
                                        style = MaterialTheme.typography.titleSmall
                                    )
                                    Text(
                                        text = "Google Play Services checks for an Android OAuth Client ID matching this app's package name and SHA-1. In Google Cloud project ${GmailSyncClient.CLOUD_PROJECT_ID}:",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = "1. Add an Android OAuth Client ID with:\n   • Package: $pkgName\n   • SHA-1: $appSha1\n2. Enable the Gmail API (gmail.googleapis.com).\n3. In OAuth consent screen → Audience → Test users, add your Gmail address (required for gmail.readonly).",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        OutlinedButton(
                                            onClick = {
                                                copyToClipboard(context, "Package Name", pkgName)
                                            },
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                        ) {
                                            Text("Copy Package", style = MaterialTheme.typography.labelMedium)
                                        }
                                        OutlinedButton(
                                            onClick = {
                                                copyToClipboard(context, "Signing SHA-1", appSha1)
                                            },
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                        ) {
                                            Text("Copy SHA-1", style = MaterialTheme.typography.labelMedium)
                                        }
                                        OutlinedButton(
                                            onClick = {
                                                openBrowserUrl(
                                                    context,
                                                    "https://console.cloud.google.com/auth/clients?project=${GmailSyncClient.CLOUD_PROJECT_ID}"
                                                )
                                            },
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                        ) {
                                            Text("OAuth Clients", style = MaterialTheme.typography.labelMedium)
                                        }
                                        OutlinedButton(
                                            onClick = {
                                                openBrowserUrl(
                                                    context,
                                                    "https://console.cloud.google.com/apis/library/gmail.googleapis.com?project=${GmailSyncClient.CLOUD_PROJECT_ID}"
                                                )
                                            },
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                        ) {
                                            Text("Gmail API", style = MaterialTheme.typography.labelMedium)
                                        }
                                    }
                                    Text(
                                        text = "Note: Even without Gmail API sync, Rembrandt still captures & categorizes incoming Gmail notifications locally when Notification Access is enabled.",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = gmailSearch,
                        onValueChange = { gmailSearch = it },
                        placeholder = { Text("Search sender, domain, or subject…") },
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("gmail_search_input")
                    )
                    if (!gmailViewBySender) {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            item {
                                FilterChip(
                                    selected = selectedGenre == null,
                                    onClick = { selectedGenre = null },
                                    label = { Text("All (${sourceMessages.size})") }
                                )
                            }
                            items(EmailGenre.entries) { genre ->
                                val count = sourceMessages.count { it.genre == genre.name }
                                FilterChip(
                                    selected = selectedGenre == genre,
                                    onClick = { selectedGenre = if (selectedGenre == genre) null else genre },
                                    label = { Text("${genre.label} ($count)") }
                                )
                            }
                        }
                    }
                }
            }

            val filteredEmails = sourceMessages
                .filter { mail ->
                    val matchesGenre = gmailViewBySender || selectedGenre == null || mail.genre == selectedGenre?.name
                    val q = gmailSearch.trim().lowercase(Locale.ROOT)
                    val matchesQuery = q.isBlank() ||
                        mail.senderName.lowercase(Locale.ROOT).contains(q) ||
                        mail.senderEmail.lowercase(Locale.ROOT).contains(q) ||
                        mail.senderDomain.lowercase(Locale.ROOT).contains(q) ||
                        mail.subject.lowercase(Locale.ROOT).contains(q)
                    matchesGenre && matchesQuery
                }
                .distinctBy { mail ->
                    listOf(mail.senderEmail, mail.subject, mail.snippet)
                        .joinToString("|") { it.trim().lowercase(Locale.ROOT).replace(Regex("\\s+"), " ") }
                }

            if (filteredEmails.isEmpty()) {
                item {
                    EmptyVaultCard(
                        title = if (sourceMessages.isEmpty()) "No Gmail threads categorized yet" else "No emails match",
                        body = if (sourceMessages.isEmpty()) {
                            "Tap Sync above to connect your Gmail inbox, or trigger a sample Gmail thread in Settings."
                        } else {
                            "Adjust your genre filter or search term."
                        }
                    )
                }
            } else if (gmailViewBySender) {
                val grouped = filteredEmails
                    .groupBy { it.senderEmail.ifBlank { it.senderName } }
                    .entries
                    .sortedByDescending { it.value.size }
                items(grouped, key = { it.key }) { (_, itemsForSender) ->
                    SenderGroupCard(
                        messages = itemsForSender,
                        onOpenEmail = { openedEmailId = it.id },
                        onWatchSender = onWatchGmailSender,
                        onSaveMemory = onSaveGmailToTimeline
                    )
                }
            } else {
                items(filteredEmails, key = { it.id }) { email ->
                    GmailMessageCard(
                        email = email,
                        onOpen = { openedEmailId = email.id },
                        onMarkSpam = { onMarkEmailGenre(email, EmailGenre.SPAM) },
                        onWatchSender = { onWatchGmailSender(email) },
                        onSaveMemory = { onSaveGmailToTimeline(email) },
                        onDraftReply = { onDraftEmailReply(email) }
                    )
                }
            }
        } else {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text("Call History", style = MaterialTheme.typography.titleLarge)
                                Text(
                                    if (hasCallLogPermission) "Read recent call metadata from this device; it is not uploaded."
                                    else "Grant call history permission to view recent calls.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Button(
                                onClick = {
                                    if (hasCallLogPermission) onScanCallLogs()
                                    else callLogPermLauncher.launch(Manifest.permission.READ_CALL_LOG)
                                },
                                enabled = !isScanningCallLogs,
                                modifier = Modifier.testTag("scan_call_logs_button")
                            ) {
                                if (isScanningCallLogs) {
                                    CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                                } else {
                                    Icon(Icons.Rounded.Sync, contentDescription = null, modifier = Modifier.size(18.dp))
                                }
                                Spacer(Modifier.width(6.dp))
                                Text(if (hasCallLogPermission) "Refresh" else "Allow")
                            }
                        }
                        if (callLogs.isNotEmpty()) {
                            Text("${callLogs.size} recent calls · ${callLogs.count { it.type == CallLog.Calls.MISSED_TYPE }} missed",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = callSearch,
                        onValueChange = { callSearch = it },
                        placeholder = { Text("Search name or phone number…") },
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("call_history_search")
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(listOf("All", "Incoming", "Outgoing", "Missed", "Rejected")) { filter ->
                            FilterChip(
                                selected = callFilter == filter,
                                onClick = { callFilter = filter },
                                label = { Text(filter) }
                            )
                        }
                    }
                }
            }
            val filteredCalls = callLogs.filter { call ->
                val typeMatches = when (callFilter) {
                    "Incoming" -> call.type == CallLog.Calls.INCOMING_TYPE
                    "Outgoing" -> call.type == CallLog.Calls.OUTGOING_TYPE
                    "Missed" -> call.type == CallLog.Calls.MISSED_TYPE
                    "Rejected" -> call.type == CallLog.Calls.REJECTED_TYPE
                    else -> true
                }
                val q = callSearch.trim()
                typeMatches && (q.isBlank() || call.cachedName.contains(q, true) || call.number.contains(q, true))
            }
            if (filteredCalls.isEmpty()) {
                item {
                    EmptyVaultCard(
                        title = if (!hasCallLogPermission) "Call history permission needed" else if (callLogs.isEmpty()) "No calls loaded yet" else "No matching calls",
                        body = if (!hasCallLogPermission) "Grant Call History permission in Settings, then return here and refresh."
                            else if (callLogs.isEmpty()) "Tap Refresh to load recent calls from this device."
                            else "Try another filter or search term."
                    )
                }
            } else {
                items(filteredCalls, key = { "${it.timestamp}-${it.number}-${it.type}" }) { call ->
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            Modifier.padding(14.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Rounded.Phone, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(call.cachedName.ifBlank { call.number }, style = MaterialTheme.typography.titleMedium)
                                Text(call.number, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(
                                    "${call.directionLabel} · ${java.text.SimpleDateFormat("MMM d, yyyy · h:mm a", Locale.getDefault()).format(java.util.Date(call.timestamp))} · ${call.durationSeconds}s",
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

    openedSmsId?.let { id ->
        smsRecords.firstOrNull { it.id == id }?.let { liveSms ->
            SmsReaderSheet(
                sms = liveSms,
                onMarkCategory = { cat -> onMarkSmsCategory(liveSms, cat) },
                onRestore = { onRestoreSms(liveSms) },
                onAddAsExpense = {
                    openedSmsId = null
                    onImportSmsAsExpense(liveSms)
                },
                onDismiss = { openedSmsId = null }
            )
        }
    }

    openedEmailId?.let { id ->
        gmailMessages.firstOrNull { it.id == id }?.let { liveEmail ->
            EmailReaderSheet(
                email = liveEmail,
                onChangeGenre = { genre -> onMarkEmailGenre(liveEmail, genre) },
                onWatchSender = { onWatchGmailSender(liveEmail) },
                onSaveToTimeline = { onSaveGmailToTimeline(liveEmail) },
                onDismiss = { openedEmailId = null }
            )
        }
    }
}

@Composable
private fun StatPill(label: String, value: String, tint: Color, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                fontFamily = JetBrainsMonoFontFamily,
                color = tint,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun SmsRecordCard(
    sms: SmsRecordEntity,
    onOpen: () -> Unit,
    onMarkSpam: () -> Unit,
    onAddExpense: () -> Unit,
    onDraftReply: () -> Unit
) {
    val category = SmsCategory.entries.firstOrNull { it.name == sms.category } ?: SmsCategory.OTHER
    val direction = TransactionDirection.entries.firstOrNull { it.name == sms.direction } ?: TransactionDirection.UNKNOWN
    val accent = when (category) {
        SmsCategory.TRANSACTION -> if (direction == TransactionDirection.CREDIT) {
            MaterialTheme.colorScheme.tertiary
        } else {
            MaterialTheme.colorScheme.primary
        }
        SmsCategory.PROMOTION -> MaterialTheme.colorScheme.secondary
        SmsCategory.DELIVERY -> MaterialTheme.colorScheme.tertiary
        SmsCategory.SPAM -> MaterialTheme.colorScheme.error
        SmsCategory.OTP -> MaterialTheme.colorScheme.outline
        SmsCategory.OTHER -> MaterialTheme.colorScheme.outlineVariant
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onOpen() }
            .testTag("sms_card_${sms.id}")
    ) {
        Row(modifier = Modifier.height(IntrinsicSize.Min)) {
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .fillMaxHeight()
                    .background(accent)
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(14.dp),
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
                        StudioAppMark("Messages", size = 30.dp)
                        Icon(
                            imageVector = when (category) {
                                SmsCategory.TRANSACTION -> Icons.Rounded.AccountBalanceWallet
                                SmsCategory.PROMOTION -> Icons.Rounded.LocalOffer
                                SmsCategory.SPAM -> Icons.Rounded.Report
                                else -> Icons.Rounded.Sms
                            },
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = sms.merchant?.takeIf { it.isNotBlank() } ?: sms.address,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (sms.amount != null && category == SmsCategory.TRANSACTION) {
                        val sign = if (direction == TransactionDirection.CREDIT) "+" else "-"
                        Text(
                            text = "$sign₹${LocalJournalSummarizer.formatMoney(sms.amount)}",
                            style = MaterialTheme.typography.titleMedium,
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.SemiBold,
                            color = accent
                        )
                    } else if (!sms.promoTag.isNullOrBlank()) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer
                        ) {
                            Text(
                                text = sms.promoTag,
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }

                Text(
                    text = sms.body,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val meta = listOfNotNull(
                        category.label,
                        sms.paymentMode,
                        sms.accountMask,
                        "${formatDayHeader(sms.dayKey)} · ${formatTimeShort(sms.timestamp)}"
                    ).joinToString(" • ")
                    Text(
                        text = meta,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (category == SmsCategory.TRANSACTION) {
                            TextButton(
                                onClick = onMarkSpam,
                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)
                            ) {
                                Text("Promo/Spam", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                        if (category == SmsCategory.TRANSACTION && sms.amount != null) {
                            if (sms.importedToExpense) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        Icons.Rounded.CheckCircle,
                                        contentDescription = "Added",
                                        tint = MaterialTheme.colorScheme.tertiary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text("Logged", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.tertiary)
                                }
                            } else {
                                OutlinedButton(
                                    onClick = onAddExpense,
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                    modifier = Modifier.testTag("sms_split_${sms.id}")
                                ) {
                                    Icon(Icons.Rounded.CallSplit, contentDescription = null, modifier = Modifier.size(14.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Split", style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GmailMessageCard(
    email: GmailMessageEntity,
    onOpen: () -> Unit,
    onMarkSpam: () -> Unit,
    onWatchSender: () -> Unit,
    onSaveMemory: () -> Unit,
    onDraftReply: () -> Unit
) {
    val genre = EmailGenre.entries.firstOrNull { it.name == email.genre } ?: EmailGenre.SOCIAL_UPDATES
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onOpen() }
            .testTag("gmail_card_${email.id}")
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
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    StudioAppMark("Gmail", size = 30.dp)
                    Column {
                        Text(email.senderName, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(email.senderDomain, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (genre == EmailGenre.SPAM) {
                        MaterialTheme.colorScheme.errorContainer
                    } else {
                        MaterialTheme.colorScheme.secondaryContainer
                    }
                ) {
                    Text(
                        text = genre.label,
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
            Text(email.subject, style = MaterialTheme.typography.titleSmall)
            if (email.snippet.isNotBlank()) {
                Text(
                    text = email.snippet,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${email.priorityLabel} · ${formatDayHeader(email.dayKey)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.End,
                    verticalArrangement = Arrangement.Center
                ) {
                    if (genre != EmailGenre.SPAM) {
                        TextButton(onClick = onMarkSpam, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)) {
                            Text("Spam")
                        }
                    }
                    TextButton(onClick = onWatchSender, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)) {
                        Icon(Icons.Rounded.NotificationsActive, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Watch")
                    }
                    TextButton(onClick = onDraftReply, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)) {
                        Text("Draft reply", maxLines = 1)
                    }
                    TextButton(onClick = onSaveMemory, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)) {
                        Icon(Icons.Rounded.BookmarkAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Save")
                    }
                }
            }
        }
    }
}

@Composable
private fun SenderGroupCard(
    messages: List<GmailMessageEntity>,
    onOpenEmail: (GmailMessageEntity) -> Unit,
    onWatchSender: (GmailMessageEntity) -> Unit,
    onSaveMemory: (GmailMessageEntity) -> Unit
) {
    val lead = messages.first()
    val dominantGenre = EmailGenre.entries.firstOrNull {
        it.name == messages.groupingBy { m -> m.genre }.eachCount().maxByOrNull { e -> e.value }?.key
    } ?: EmailGenre.SOCIAL_UPDATES
    var expanded by remember { mutableStateOf(false) }

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onOpenEmail(lead) }
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer)
                ) {
                    Text(
                        text = lead.senderName.take(1).uppercase(Locale.getDefault()),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(lead.senderName, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        text = "${lead.senderDomain} • ${dominantGenre.label} • ${messages.size} emails",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                TextButton(onClick = { onWatchSender(lead) }) { Text("Watch") }
                IconButton(onClick = { expanded = !expanded }) {
                    Icon(
                        imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = if (expanded) "Collapse sender" else "Expand sender"
                    )
                }
            }
            Text(
                text = "Latest: ${lead.subject}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (expanded) {
                messages.take(6).forEach { msg ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenEmail(msg) },
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "• ${msg.subject}",
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        TextButton(onClick = { onSaveMemory(msg) }) { Text("Save") }
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyVaultCard(title: String, body: String) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(body, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

private fun copyToClipboard(context: Context, label: String, value: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    cm.setPrimaryClip(ClipData.newPlainText(label, value))
    Toast.makeText(context, "$label copied", Toast.LENGTH_SHORT).show()
}

private fun openBrowserUrl(context: Context, url: String) {
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    } catch (_: Exception) {
        Toast.makeText(context, "No browser app found to open link", Toast.LENGTH_SHORT).show()
    }
}

