package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.core.tween
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.Eco
import androidx.compose.material.icons.outlined.MailOutline
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.Inbox
import androidx.compose.material.icons.rounded.MailOutline
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.Eco
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.system.AlertDispatcher
import com.example.ui.InboxScreen
import com.example.ui.InferenceBenchmarkScreen
import com.example.ui.PetrichorScreen
import com.example.ui.PetrichorCommandCentreScreen
import com.example.ui.PendingUpiDraft
import com.example.ui.PlacesScreen
import com.example.ui.RouteIntelligenceScreen
import com.example.ui.RemindersScreen
import com.example.ui.QuickCaptureSheet
import com.example.ui.RembrandtViewModel
import com.example.ui.SettingsScreen
import com.example.ui.SmartInboxScreen
import com.example.ui.VisionScreen
import com.example.ui.TimelineScreen
import com.example.ui.UpiSplitSheet
import com.example.ui.WatchersScreen
import com.example.ui.theme.RembrandtTheme

private const val ROUTE_PETRICHOR = "petrichor"

private enum class RembrandtRoute(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    COMMAND("command", R.string.tab_command, Icons.Rounded.Eco, Icons.Outlined.Eco),
    TIMELINE("timeline", R.string.tab_timeline, Icons.Rounded.AutoStories, Icons.Outlined.AutoStories),
    INBOX("inbox", R.string.tab_inbox, Icons.Rounded.Inbox, Icons.Outlined.Inbox),
    WATCHERS("watchers", R.string.tab_watchers, Icons.Rounded.NotificationsActive, Icons.Outlined.NotificationsActive),
    REMINDERS("reminders", R.string.tab_reminders, Icons.Rounded.Alarm, Icons.Outlined.Alarm),
    PLACES("places", R.string.tab_places, Icons.Rounded.Place, Icons.Outlined.Place),
    ROUTES("routes", R.string.tab_routes, Icons.Rounded.Map, Icons.Outlined.Map),
    SMART_INBOX("smart_inbox", R.string.tab_smart_inbox, Icons.Rounded.Forum, Icons.Outlined.Forum),
    VISION("vision", R.string.tab_vision, Icons.Rounded.Visibility, Icons.Outlined.Visibility),
    SETTINGS("settings", R.string.tab_settings, Icons.Rounded.Tune, Icons.Outlined.Tune),
    BENCHMARK("benchmark", R.string.tab_benchmark, Icons.Rounded.Tune, Icons.Outlined.Tune)
}

class MainActivity : ComponentActivity() {

    private val viewModel: RembrandtViewModel by viewModels()
    private var openPetrichorFromAssistant by mutableStateOf(false)

    companion object {
        const val EXTRA_OPEN_PETRICHOR_ASSISTANT = "com.example.extra.OPEN_PETRICHOR_ASSISTANT"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        AlertDispatcher.ensureChannels(this)
        handleIncomingIntent(intent)

        setContent {
            RembrandtTheme {
                RembrandtApp(viewModel = viewModel, openPetrichorFromAssistant = openPetrichorFromAssistant, onAssistantVoiceStarted = { openPetrichorFromAssistant = false })
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        val safeIntent = intent ?: return
        if (safeIntent.getBooleanExtra(EXTRA_OPEN_PETRICHOR_ASSISTANT, false)) {
            openPetrichorFromAssistant = true
        }
        if (safeIntent.action == Intent.ACTION_SEND && safeIntent.type == "text/plain") {
            val shared = safeIntent.getStringExtra(Intent.EXTRA_TEXT).orEmpty()
            if (shared.isNotBlank()) {
                viewModel.openSharedTextDraft(shared)
            }
            return
        }
        val alertKind = safeIntent.getStringExtra(AlertDispatcher.EXTRA_ALERT_KIND)
        if (alertKind == AlertDispatcher.KIND_UPI_PAYMENT) {
            val amount = safeIntent.getDoubleExtra(AlertDispatcher.EXTRA_AMOUNT, 0.0)
            val merchant = safeIntent.getStringExtra(AlertDispatcher.EXTRA_MERCHANT).orEmpty()
            val upiApp = safeIntent.getStringExtra(AlertDispatcher.EXTRA_UPI_APP).orEmpty()
            val people = safeIntent.getIntExtra("extra_people_count", 2)
            val participants = safeIntent.getStringExtra("extra_participants").orEmpty()
            viewModel.openUpiDraft(
                PendingUpiDraft(
                    merchant = merchant,
                    upiApp = upiApp.ifBlank { "UPI" },
                    amount = amount,
                    peopleCount = people,
                    participants = participants
                )
            )
        }
    }
}

@Composable
fun RembrandtApp(viewModel: RembrandtViewModel, openPetrichorFromAssistant: Boolean = false, onAssistantVoiceStarted: () -> Unit = {}) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: RembrandtRoute.TIMELINE.route

    LaunchedEffect(currentRoute) {
        if (currentRoute == RembrandtRoute.COMMAND.route) {
            viewModel.rebuildPetrichorKnowledgeGraph()
            viewModel.refreshRecurringPayments()
            viewModel.refreshWeeklyFinancialReport()
        }
    }

    LaunchedEffect(openPetrichorFromAssistant) {
        if (openPetrichorFromAssistant && currentRoute != ROUTE_PETRICHOR) {
            navController.navigate(ROUTE_PETRICHOR) { launchSingleTop = true }
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshPermissions()
                viewModel.autoHealNotificationListener()
                viewModel.rescanActiveNotifications()
                viewModel.refreshPetrichorInsights()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val selectedDayKey by viewModel.selectedDayKey.collectAsStateWithLifecycle()
    val activeDays by viewModel.activeDays.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val digest by viewModel.digest.collectAsStateWithLifecycle()
    val memories by viewModel.memories.collectAsStateWithLifecycle()
    val dayNotifications by viewModel.dayNotifications.collectAsStateWithLifecycle()
    val allRecentNotifications by viewModel.allRecentNotifications.collectAsStateWithLifecycle()
    val unrepliedMessages by viewModel.unrepliedMessages.collectAsStateWithLifecycle()
    val watchRules by viewModel.watchRules.collectAsStateWithLifecycle()
    val expenses by viewModel.expenses.collectAsStateWithLifecycle()
    val placeTasks by viewModel.placeTasks.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val permissionHealth by viewModel.permissionHealth.collectAsStateWithLifecycle()
    val isRecording by viewModel.isRecording.collectAsStateWithLifecycle()
    val recordingAmplitude by viewModel.recordingAmplitude.collectAsStateWithLifecycle()
    val recordingSeconds by viewModel.recordingSeconds.collectAsStateWithLifecycle()
    val playingAudioPath by viewModel.playingAudioPath.collectAsStateWithLifecycle()
    val currentPlace by viewModel.currentPlace.collectAsStateWithLifecycle()
    val isFetchingLocation by viewModel.isFetchingLocation.collectAsStateWithLifecycle()
    val pendingUpiDraft by viewModel.pendingUpiDraft.collectAsStateWithLifecycle()
    val sharedNoteDraft by viewModel.sharedNoteDraft.collectAsStateWithLifecycle()
    val statusBanner by viewModel.statusBanner.collectAsStateWithLifecycle()
    val smsRecords by viewModel.smsRecords.collectAsStateWithLifecycle()
    val gmailMessages by viewModel.gmailMessages.collectAsStateWithLifecycle()
    val messageInsights by viewModel.smartInbox.collectAsStateWithLifecycle()
    val callLogs by viewModel.callLogs.collectAsStateWithLifecycle()
    val isScanningCallLogs by viewModel.isScanningCallLogs.collectAsStateWithLifecycle()
    val isScanningSms by viewModel.isScanningSms.collectAsStateWithLifecycle()
    val isSyncingGmail by viewModel.isSyncingGmail.collectAsStateWithLifecycle()
    val gmailSyncStatus by viewModel.gmailSyncStatus.collectAsStateWithLifecycle()
    val gmailSyncRange by viewModel.gmailSyncRange.collectAsStateWithLifecycle()
    val deviceContacts by viewModel.deviceContacts.collectAsStateWithLifecycle()
    val knownPeople by viewModel.knownPeople.collectAsStateWithLifecycle()
    val listenerConnected by viewModel.listenerConnected.collectAsStateWithLifecycle()
    val localLlmStatus by viewModel.localLlmStatus.collectAsStateWithLifecycle()
    val petrichorMessages by viewModel.petrichorMessages.collectAsStateWithLifecycle()
    val knowledgeNodes by viewModel.knowledgeNodes.collectAsStateWithLifecycle()
    val knowledgeEdges by viewModel.knowledgeEdges.collectAsStateWithLifecycle()
    val petrichorEvents by viewModel.petrichorEvents.collectAsStateWithLifecycle()
    val recurringPayments by viewModel.recurringPayments.collectAsStateWithLifecycle()
    val weeklyFinancialReport by viewModel.weeklyFinancialReport.collectAsStateWithLifecycle()

    var showCaptureSheet by remember { mutableStateOf(false) }
    var showUpiSheet by remember { mutableStateOf(false) }
    var showMoreNavigation by remember { mutableStateOf(false) }

    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(statusBanner) {
        val msg = statusBanner
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearStatusBanner()
        }
    }

    LaunchedEffect(pendingUpiDraft) {
        if (pendingUpiDraft != null) {
            showUpiSheet = true
        }
    }

    LaunchedEffect(sharedNoteDraft) {
        if (sharedNoteDraft != null) {
            showCaptureSheet = true
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            snackbarHost = { SnackbarHost(snackbarHostState) },
            floatingActionButton = {
                if (currentRoute == RembrandtRoute.TIMELINE.route || currentRoute == RembrandtRoute.COMMAND.route) {
                    Column(
                        horizontalAlignment = androidx.compose.ui.Alignment.End,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        SmallFloatingActionButton(
                            onClick = { navController.navigate(ROUTE_PETRICHOR) },
                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.testTag("open_petrichor_fab")
                        ) {
                            Icon(
                                Icons.Rounded.AutoAwesome,
                                contentDescription = "Ask Petrichor offline AI"
                            )
                        }
                        FloatingActionButton(
                            onClick = { showCaptureSheet = true },
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.testTag("quick_capture_fab")
                        ) {
                            Icon(
                                Icons.Rounded.Add,
                                contentDescription = stringResource(R.string.cd_quick_capture)
                            )
                        }
                    }
                }
            },
            bottomBar = {
                if (!useRail && currentRoute != ROUTE_PETRICHOR) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface,
                        windowInsets = WindowInsets(0, 0, 0, 0)
                    ) {
                        val primaryDestinations = listOf(
                            RembrandtRoute.COMMAND,
                            RembrandtRoute.TIMELINE,
                            RembrandtRoute.SMART_INBOX,
                            RembrandtRoute.INBOX
                        )
                        primaryDestinations.forEach { dest ->
                            val selected = currentRoute == dest.route
                            NavigationBarItem(
                                selected = selected,
                                onClick = {
                                    navController.navigate(dest.route) {
                                        popUpTo(RembrandtRoute.TIMELINE.route) { saveState = true }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                icon = {
                                    AnimatedContent(
                                        targetState = selected,
                                        transitionSpec = {
                                            (fadeIn(tween(180)) + scaleIn(initialScale = 0.86f)) togetherWith
                                                (fadeOut(tween(120)) + scaleOut(targetScale = 0.86f))
                                        },
                                        label = "navigation-icon"
                                    ) { isSelected ->
                                        Icon(
                                            imageVector = if (isSelected) dest.selectedIcon else dest.unselectedIcon,
                                            contentDescription = stringResource(dest.labelRes),
                                            modifier = Modifier.size(24.dp)
                                        )
                                    }
                                },
                                label = {
                                    Text(
                                        text = when (dest) {
                                            RembrandtRoute.COMMAND -> "Today"
                                            RembrandtRoute.TIMELINE -> "Journal"
                                            RembrandtRoute.SMART_INBOX -> "Smart"
                                            RembrandtRoute.INBOX -> "Vault"
                                            else -> stringResource(dest.labelRes)
                                        },
                                        maxLines = 1,
                                        textAlign = TextAlign.Center
                                    )
                                },
                                modifier = Modifier.testTag("nav_${dest.route}")
                            )
                        }
                        val moreSelected = currentRoute == RembrandtRoute.REMINDERS.route ||
                            currentRoute == RembrandtRoute.PLACES.route ||
                            currentRoute == RembrandtRoute.ROUTES.route ||
                            currentRoute == RembrandtRoute.WATCHERS.route ||
                            currentRoute == RembrandtRoute.VISION.route ||
                            currentRoute == RembrandtRoute.SETTINGS.route ||
                            currentRoute == RembrandtRoute.BENCHMARK.route
                            NavigationBarItem(
                                selected = moreSelected,
                                onClick = { showMoreNavigation = true },
                                icon = {
                                    Icon(
                                        imageVector = Icons.Rounded.MoreHoriz,
                                        contentDescription = "More destinations"
                                    )
                                },
                                label = { Text("More", maxLines = 1) },
                                modifier = Modifier.testTag("nav_more")
                            )
                            DropdownMenu(
                                expanded = showMoreNavigation,
                                onDismissRequest = { showMoreNavigation = false }
                            ) {
                                listOf(
                                    RembrandtRoute.WATCHERS to "Watchers",
                                    RembrandtRoute.REMINDERS to "Reminders",
                                    RembrandtRoute.PLACES to "Places",
                                    RembrandtRoute.ROUTES to "Route Intelligence",
                                    RembrandtRoute.VISION to "Rembrandt Vision",
                                    RembrandtRoute.SETTINGS to "Settings",
                                    RembrandtRoute.BENCHMARK to "Inference Lab"
                                ).forEach { (dest, label) ->
                                    DropdownMenuItem(
                                        text = { Text(label) },
                                        leadingIcon = {
                                            Icon(
                                                if (currentRoute == dest.route) dest.selectedIcon else dest.unselectedIcon,
                                                contentDescription = null
                                            )
                                        },
                                        onClick = {
                                            showMoreNavigation = false
                                            navController.navigate(dest.route) {
                                                popUpTo(RembrandtRoute.TIMELINE.route) { saveState = true }
                                                launchSingleTop = true
                                                restoreState = true
                                            }
                                        }
                                    )
                                }
                            }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail && currentRoute != ROUTE_PETRICHOR) {
                    NavigationRail(containerColor = MaterialTheme.colorScheme.surface) {
                        RembrandtRoute.entries.forEach { dest ->
                            val selected = currentRoute == dest.route
                            NavigationRailItem(
                                selected = selected,
                                onClick = {
                                    navController.navigate(dest.route) {
                                        popUpTo(RembrandtRoute.TIMELINE.route) { saveState = true }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = stringResource(dest.labelRes)
                                    )
                                },
                                label = { Text(stringResource(dest.labelRes)) }
                            )
                        }
                    }
                }

                NavHost(
                    navController = navController,
                    startDestination = RembrandtRoute.TIMELINE.route,
                    modifier = Modifier.weight(1f),
                    enterTransition = { fadeIn(tween(220)) + slideInHorizontally(tween(280)) { it / 18 } },
                    exitTransition = { fadeOut(tween(150)) + slideOutHorizontally(tween(210)) { -it / 28 } },
                    popEnterTransition = { fadeIn(tween(220)) + slideInHorizontally(tween(280)) { -it / 18 } },
                    popExitTransition = { fadeOut(tween(150)) + slideOutHorizontally(tween(210)) { it / 28 } }
                ) {
                    composable(RembrandtRoute.COMMAND.route) {
                        PetrichorCommandCentreScreen(
                            notifications = dayNotifications,
                            unreplied = unrepliedMessages,
                            memories = memories,
                            people = knownPeople,
                            places = placeTasks,
                            expenses = expenses,
                            sms = smsRecords,
                            emails = gmailMessages,
                            events = petrichorEvents,
                            recurringPayments = recurringPayments,
                            graphNodes = knowledgeNodes,
                            graphEdges = knowledgeEdges,
                            smartInbox = messageInsights,
                            onUpdateCommitment = viewModel::updateCommitmentStatus,
                            onConfirmEvent = viewModel::confirmEvent,
                            onDismissEvent = viewModel::dismissEvent,
                            onConfirmRecurring = viewModel::confirmRecurringPayment,
                            weeklyReport = weeklyFinancialReport,
                            onRefreshInsights = viewModel::refreshPetrichorInsights,
                            onRefreshWeekly = viewModel::refreshWeeklyFinancialReport,
                            onAskPetrichor = { prompt ->
                                navController.navigate(ROUTE_PETRICHOR) { launchSingleTop = true }
                                viewModel.sendPetrichorMessage(prompt)
                            },
                            onReviewCapturedText = { sourceText, sourceLabel ->
                                navController.navigate(ROUTE_PETRICHOR) { launchSingleTop = true }
                                viewModel.reviewCapturedTextWithPetrichor(sourceText, sourceLabel)
                            }
                        )
                    }
                    composable(RembrandtRoute.TIMELINE.route) {
                        TimelineScreen(
                            selectedDayKey = selectedDayKey,
                            activeDays = activeDays,
                            searchQuery = searchQuery,
                            digest = digest,
                            memories = memories,
                            dayNotifications = dayNotifications,
                            playingAudioPath = playingAudioPath,
                            permissionHealth = permissionHealth,
                            onSelectDay = viewModel::selectDay,
                            onSearchChange = viewModel::updateSearchQuery,
                            onRefreshDigest = viewModel::refreshDigest,
                            onTogglePlayAudio = viewModel::togglePlayAudio,
                            onDeleteMemory = viewModel::deleteMemory,
                            onOpenCapture = { showCaptureSheet = true },
                            onOpenPetrichor = { navController.navigate(ROUTE_PETRICHOR) }
                        )
                    }
                    composable(RembrandtRoute.INBOX.route) {
                        InboxScreen(
                            smsRecords = smsRecords,
                            gmailMessages = gmailMessages,
                            callLogs = callLogs,
                            hasCallLogPermission = permissionHealth.readCallLogGranted,
                            isScanningCallLogs = isScanningCallLogs,
                            onScanCallLogs = viewModel::scanCallHistory,
                            expenses = expenses,
                            hasReadSmsPermission = permissionHealth.readSmsGranted,
                            isScanningSms = isScanningSms,
                            isSyncingGmail = isSyncingGmail,
                            gmailSyncStatus = gmailSyncStatus,
                            gmailSyncRange = gmailSyncRange,
                            onSelectGmailSyncRange = viewModel::setGmailSyncRange,
                            onRefreshPermissions = viewModel::refreshPermissions,
                            onScanPastSms = viewModel::scanPastSms,
                            onImportSmsAsExpense = viewModel::importSmsAsExpense,
                            onMarkSmsCategory = viewModel::markSmsCategory,
                            onRestoreSms = viewModel::restoreSmsClassification,
                            onStartGmailSync = viewModel::startGmailSync,
                            onSyncGmailWithToken = viewModel::syncGmailWithToken,
                            onGmailSyncError = viewModel::setGmailSyncError,
                            onMarkEmailGenre = viewModel::markGmailGenre,
                            onWatchGmailSender = viewModel::watchGmailSender,
                            onSaveGmailToTimeline = viewModel::saveGmailToTimeline,
                            onDraftEmailReply = { email -> navController.navigate(ROUTE_PETRICHOR); viewModel.draftReplyToEmail(email) },
                            onDraftSmsReply = { sms -> navController.navigate(ROUTE_PETRICHOR); viewModel.draftReplyToSms(sms) }
                        )
                    }
                    composable(RembrandtRoute.WATCHERS.route) {
                        WatchersScreen(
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
                            onRescanActiveNotifications = viewModel::rescanActiveNotifications,
                            onContactsPermissionChanged = viewModel::refreshPermissions,
                            onConfirmContact = viewModel::confirmContactAsKnown,
                            onLinkNicknameToKnown = viewModel::linkNicknameToKnown,
                            onSaveUnknownPerson = viewModel::saveUnknownPerson,
                            onDeleteKnownPerson = viewModel::deleteKnownPerson,
                            onAddWatchRule = viewModel::addWatchRule,
                            onToggleWatchRule = viewModel::toggleWatchRule,
                            onDeleteWatchRule = viewModel::deleteWatchRule,
                            onMarkReplied = viewModel::markMessageReplied,
                            onDraftReply = { notification -> navController.navigate(ROUTE_PETRICHOR); viewModel.draftReplyToNotification(notification) },
                            onMarkNotificationSpamOrPromo = viewModel::markNotificationSpamOrPromo,
                            onNudgeNow = viewModel::nudgeMessageNow,
                            onUpdateUpiMode = viewModel::updateUpiMode,
                            onOpenNewExpense = {
                                viewModel.clearUpiDraft()
                                showUpiSheet = true
                            },
                            onAttachBillToExpense = viewModel::attachBillToExpense,
                            onToggleExpenseSettled = viewModel::toggleExpenseSettled,
                            onDeleteExpense = viewModel::deleteExpense
                        )
                    }
                    composable(RembrandtRoute.REMINDERS.route) { RemindersScreen() }
                    composable(RembrandtRoute.ROUTES.route) { RouteIntelligenceScreen(savedPlaces = placeTasks) }
                    composable(RembrandtRoute.SMART_INBOX.route) {
                        SmartInboxScreen(
                            notifications = allRecentNotifications,
                            emails = gmailMessages,
                            smsRecords = smsRecords,
                            onArchive = viewModel::archiveSmartInboxConversation,
                            onMarkReplied = viewModel::markSmartInboxConversationReplied,
                            onSnooze = viewModel::snoozeSmartInboxConversation,
                            insights = messageInsights,
                            onUpdateInsightStatus = viewModel::updateCommitmentStatus
                        )
                    }
                    composable(RembrandtRoute.VISION.route) {
                        VisionScreen(onAskPetrichor = { prompt ->
                            navController.navigate(ROUTE_PETRICHOR) { launchSingleTop = true }
                            viewModel.sendPetrichorMessage(prompt)
                        })
                    }
                    composable(RembrandtRoute.PLACES.route) {
                        PlacesScreen(
                            placeTasks = placeTasks,
                            currentPlace = currentPlace,
                            isFetchingLocation = isFetchingLocation,
                            onFetchLocation = viewModel::fetchLocationSnapshot,
                            onAddPlaceTask = viewModel::addPlaceTask,
                            onToggleChecklistItem = viewModel::togglePlaceChecklistItem,
                            onToggleActive = viewModel::togglePlaceTaskActive,
                            onDeleteTask = viewModel::deletePlaceTask,
                            onTestArrival = viewModel::triggerPlaceArrivalNow
                        )
                    }
                    composable(RembrandtRoute.BENCHMARK.route) { InferenceBenchmarkScreen() }
                    composable(RembrandtRoute.SETTINGS.route) {
                        val llmLabel = if (localLlmStatus.isLoaded) {
                            "Active: ${localLlmStatus.activeModelName} (${localLlmStatus.activeBackendLabel}) — 100% free & offline"
                        } else if (localLlmStatus.installedModels.isNotEmpty()) {
                            "${localLlmStatus.installedModels.size} local .litertlm model(s) on phone — tap to chat or load"
                        } else {
                            "Runs purely on-phone with LiteRT-LM (Qwen3 / Gemma). Zero API keys or cloud costs."
                        }
                        SettingsScreen(
                            settings = settings,
                            permissionHealth = permissionHealth,
                            onRefreshPermissions = viewModel::refreshPermissions,
                            onUpdateDigestTime = viewModel::updateDigestTime,
                            onUpdateReplyMode = viewModel::updateReplyMode,
                            onUpdateUpiMode = viewModel::updateUpiMode,
                            onSetMonitorWhatsApp = viewModel::setMonitorWhatsApp,
                            onSetMonitorGmail = viewModel::setMonitorGmail,
                            onSetMonitorMessages = viewModel::setMonitorMessages,
                            onSetMonitorUpi = viewModel::setMonitorUpi,
                            onSetFilterOtps = viewModel::setFilterOtps,
                            onTestWhatsApp = viewModel::simulateMissedWhatsApp,
                            onTestGmail = viewModel::simulateGmailPriority,
                            onTestUpi = viewModel::simulateUpiPayment,
                            onExportArchiveJson = viewModel::exportArchiveJson,
                            onExportMarkdown = viewModel::exportTodayMarkdown,
                            onImportArchiveJson = viewModel::importArchiveJson,
                            localLlmLabel = llmLabel,
                            onOpenPetrichor = { navController.navigate(ROUTE_PETRICHOR) }
                        )
                    }
                    composable(ROUTE_PETRICHOR) {
                        PetrichorScreen(
                            messages = petrichorMessages,
                            llmStatus = localLlmStatus,
                            onNavigateBack = { navController.popBackStack() },
                            onEnsureModelLoaded = viewModel::ensureSavedLocalModelLoaded,
                            onSendMessage = viewModel::sendPetrichorMessage,
                            onStopGeneration = viewModel::stopPetrichorGeneration,
                            onResetChat = viewModel::resetPetrichorChat,
                            onDownloadPreset = viewModel::downloadLocalModelPreset,
                            onCancelDownload = viewModel::cancelLocalModelDownload,
                            onImportModelUri = viewModel::importLocalModelUri,
                            onLoadModel = viewModel::loadLocalModel,
                            onUnloadModel = viewModel::unloadLocalModel,
                            onSetPreferGpu = viewModel::setLocalLlmPreferGpu,
                            onDeleteModel = viewModel::deleteLocalModel,
                            startVoiceOnOpen = openPetrichorFromAssistant,
                            onAssistantVoiceStarted = onAssistantVoiceStarted
                        )
                    }
                }
            }
        }
    }

    if (showCaptureSheet) {
        QuickCaptureSheet(
            initialNoteText = sharedNoteDraft,
            isRecording = isRecording,
            recordingAmplitude = recordingAmplitude,
            recordingSeconds = recordingSeconds,
            currentPlace = currentPlace,
            isFetchingLocation = isFetchingLocation,
            deviceContacts = deviceContacts,
            knownPeople = knownPeople,
            hasContactsPermission = permissionHealth.readContactsGranted,
            onContactsPermissionChanged = viewModel::refreshPermissions,
            onConfirmContact = viewModel::confirmContactAsKnown,
            onLinkNicknameToKnown = viewModel::linkNicknameToKnown,
            onSaveUnknownPerson = viewModel::saveUnknownPerson,
            onFetchLocation = viewModel::fetchLocationSnapshot,
            onImportPhotoUri = viewModel::importPickedPhoto,
            onStartRecording = viewModel::startVoiceRecording,
            onStopAndSaveVoice = viewModel::stopVoiceRecordingAndSave,
            onCancelRecording = viewModel::cancelVoiceRecording,
            onSaveNoteOrPhoto = viewModel::saveQuickNote,
            onDismiss = {
                showCaptureSheet = false
                viewModel.clearSharedNoteDraft()
            }
        )
    }

    if (showUpiSheet) {
        UpiSplitSheet(
            draft = pendingUpiDraft,
            deviceContacts = deviceContacts,
            knownPeople = knownPeople,
            hasContactsPermission = permissionHealth.readContactsGranted,
            onContactsPermissionChanged = viewModel::refreshPermissions,
            onConfirmContact = viewModel::confirmContactAsKnown,
            onLinkNicknameToKnown = viewModel::linkNicknameToKnown,
            onSaveUnknownPerson = viewModel::saveUnknownPerson,
            onImportPhotoUri = viewModel::importPickedPhoto,
            onSaveExpense = { merchant, upiApp, amount, mode, people, participants, photoPath, loc ->
                viewModel.saveExpenseSplit(
                    merchant = merchant,
                    upiApp = upiApp,
                    amount = amount,
                    splitMode = mode,
                    peopleCount = people,
                    participants = participants,
                    billPhotoPath = photoPath,
                    attachLocation = loc
                )
                showUpiSheet = false
            },
            onDismiss = {
                showUpiSheet = false
                viewModel.clearUpiDraft()
            }
        )
    }
}
