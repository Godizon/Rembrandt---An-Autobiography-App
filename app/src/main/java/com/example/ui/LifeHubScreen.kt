package com.example.ui

import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.AssistChip
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.unit.dp
import com.example.data.local.AppFilter
import com.example.data.local.CapturedNotificationEntity
import com.example.data.local.ContactWatchRuleEntity
import com.example.data.local.DeliveryMode
import com.example.data.local.ExpenseSplitEntity
import com.example.data.local.KnownPersonEntity
import com.example.data.local.PlaceTaskEntity
import com.example.data.local.RembrandtSettings
import com.example.data.local.SmsRecordEntity
import com.example.domain.DeviceContact
import com.example.system.CapturedPlace
import com.example.system.ScheduledPetrichorReminder

enum class LifeHubSegment(val label: String) {
    REMINDERS("Reminders"),
    PLACES("Places"),
    MONEY("Money")
}

@Composable
fun LifeHubScreen(
    placeTasks: List<PlaceTaskEntity>,
    currentPlace: CapturedPlace?,
    isFetchingLocation: Boolean,
    settings: RembrandtSettings,
    unrepliedMessages: List<CapturedNotificationEntity>,
    watchRules: List<ContactWatchRuleEntity>,
    expenses: List<ExpenseSplitEntity>,
    smsRecords: List<SmsRecordEntity>,
    deviceContacts: List<DeviceContact>,
    knownPeople: List<KnownPersonEntity>,
    permissionHealth: PermissionHealth,
    listenerConnected: Boolean,
    requestedSegment: LifeHubSegment? = null,
    onSegmentConsumed: () -> Unit = {},
    requestedPlaceId: String? = null,
    onPlaceRequestConsumed: () -> Unit = {},
    onOpenSettings: () -> Unit,
    onOpenVision: () -> Unit,
    onFetchLocation: () -> Unit,
    onAddPlaceTask: (
        placeName: String,
        title: String,
        checklist: List<String>,
        lat: Double,
        lng: Double,
        radius: Float,
        mode: DeliveryMode
    ) -> Unit,
    onToggleChecklistItem: (String, String) -> Unit,
    onTogglePlaceActive: (String, Boolean) -> Unit,
    onDeletePlaceTask: (String) -> Unit,
    onTestPlaceArrival: (PlaceTaskEntity) -> Unit,
    onReminderCancelled: (ScheduledPetrichorReminder, () -> Unit) -> Unit,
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
    modifier: Modifier = Modifier
) {
    var segment by rememberSaveable { mutableStateOf(LifeHubSegment.REMINDERS) }
    var showRoutes by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(requestedSegment) {
        if (requestedSegment != null) {
            segment = requestedSegment
            onSegmentConsumed()
        }
    }

    LaunchedEffect(requestedPlaceId) {
        if (requestedPlaceId != null) {
            segment = LifeHubSegment.PLACES
            showRoutes = false
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            StudioScreenHeader(
                eyebrow = "REMBRANDT · LIFE",
                title = "Life",
                description = "Reminders, places & routes, and shared spending.",
                trailing = {
                    IconButton(
                        onClick = onOpenSettings,
                        modifier = Modifier.testTag("life_settings_button")
                    ) {
                        Icon(
                            Icons.Rounded.Shield,
                            contentDescription = "Privacy and settings"
                        )
                    }
                }
            )
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                LifeHubSegment.entries.forEachIndexed { idx, tab ->
                    SegmentedButton(
                        selected = segment == tab,
                        onClick = { segment = tab },
                        shape = SegmentedButtonDefaults.itemShape(idx, LifeHubSegment.entries.size),
                        modifier = Modifier.testTag("life_hub_${tab.name.lowercase()}")
                    ) {
                        Text(tab.label, maxLines = 1)
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AssistChip(
                    onClick = onOpenVision,
                    label = { Text("Screen Vision") },
                    leadingIcon = {
                        Icon(
                            Icons.Rounded.Visibility,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    modifier = Modifier.testTag("life_open_vision_chip")
                )
                if (segment == LifeHubSegment.PLACES) {
                    FilterChip(
                        selected = !showRoutes,
                        onClick = { showRoutes = false },
                        label = { Text("Errands") },
                        leadingIcon = {
                            Icon(Icons.Rounded.Place, contentDescription = null, modifier = Modifier.size(16.dp))
                        }
                    )
                    FilterChip(
                        selected = showRoutes,
                        onClick = { showRoutes = true },
                        label = { Text("Routes") },
                        leadingIcon = {
                            Icon(Icons.Rounded.Map, contentDescription = null, modifier = Modifier.size(16.dp))
                        }
                    )
                }
            }
        }

        when (segment) {
            LifeHubSegment.REMINDERS -> RemindersScreen(
                showHeader = false,
                onReminderCancelled = onReminderCancelled,
                modifier = Modifier.weight(1f)
            )
            LifeHubSegment.PLACES -> if (showRoutes) {
                RouteIntelligenceScreen(
                    savedPlaces = placeTasks,
                    showHeader = false,
                    modifier = Modifier.weight(1f)
                )
            } else {
                PlacesScreen(
                    placeTasks = placeTasks,
                    currentPlace = currentPlace,
                    isFetchingLocation = isFetchingLocation,
                    onFetchLocation = onFetchLocation,
                    onAddPlaceTask = onAddPlaceTask,
                    onToggleChecklistItem = onToggleChecklistItem,
                    onToggleActive = onTogglePlaceActive,
                    onDeleteTask = onDeletePlaceTask,
                    onTestArrival = onTestPlaceArrival,
                    requestedPlaceId = requestedPlaceId,
                    onPlaceRequestConsumed = onPlaceRequestConsumed,
                    showHeader = false,
                    modifier = Modifier.weight(1f)
                )
            }
            LifeHubSegment.MONEY -> WatchersScreen(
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
                mode = WatchersMode.UPI_ONLY,
                showHeader = false,
                modifier = Modifier.weight(1f)
            )
        }
    }
}
