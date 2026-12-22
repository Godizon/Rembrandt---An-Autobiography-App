package com.example.ui

import android.Manifest
import android.app.Application
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.AppFilter
import com.example.data.local.CapturedNotificationEntity
import com.example.data.local.ChecklistItem
import com.example.data.local.ContactWatchRuleEntity
import com.example.data.local.DailyDigestEntity
import com.example.data.local.DeliveryMode
import com.example.data.local.EmailGenre
import com.example.data.local.ExpenseSplitEntity
import com.example.data.local.GmailMessageEntity
import com.example.data.local.KnownPersonEntity
import com.example.data.local.MemoryEntryEntity
import com.example.data.local.MemoryType
import com.example.data.local.MessageInsightEntity
import com.example.data.local.SmartInboxCategory
import com.example.data.local.NotificationCategory
import com.example.data.local.PlaceTaskEntity
import com.example.data.local.RembrandtPreferences
import com.example.data.local.RembrandtRepository
import com.example.data.local.RembrandtSettings
import com.example.data.local.SmsCategory
import com.example.data.local.SmsRecordEntity
import com.example.data.local.SplitMode
import com.example.data.local.currentDayKey
import com.example.domain.DeviceContact
import com.example.domain.EmailCategorizer
import com.example.domain.PetrichorMemoryContext
import com.example.domain.PetrichorActionIntent
import com.example.domain.PetrichorActionRouter
import com.example.domain.PetrichorStructuredIntelligence
import com.example.domain.PetrichorStructuredProposal
import com.example.domain.PetrichorProposalKind
import com.example.domain.LocalModelPreset
import com.example.domain.NotificationParsers
import com.example.system.AlertDispatcher
import com.example.system.AudioPlayerHelper
import com.example.system.CapturedPlace
import com.example.system.ContactsHelper
import com.example.system.CallLogScanner
import com.example.system.CallLogRecord
import com.example.system.EveningDigestReceiver
import com.example.system.GeofenceManager
import com.example.system.GmailSyncClient
import com.example.system.LocalLlmManager
import com.example.system.InferenceTaskProfile
import com.example.system.LocalLlmStatus
import com.example.system.LocationHelper
import com.example.system.MediaStorageHelper
import com.example.system.PetrichorReminderScheduler
import com.example.system.ScheduledPetrichorReminder
import com.example.system.MissedReplyReceiver
import com.example.system.MorningBriefingReceiver
import com.example.system.RembrandtNotificationListener
import com.example.system.SmsScanner
import com.example.system.VoiceRecorderHelper
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

data class PermissionHealth(
    val notificationAccess: Boolean = false,
    val overlayGranted: Boolean = false,
    val foregroundLocation: Boolean = false,
    val backgroundLocation: Boolean = false,
    val microphoneGranted: Boolean = false,
    val postNotificationsGranted: Boolean = true,
    val readSmsGranted: Boolean = false,
    val readContactsGranted: Boolean = false,
    val readCallLogGranted: Boolean = false
)

data class PendingUpiDraft(
    val merchant: String,
    val upiApp: String,
    val amount: Double,
    val peopleCount: Int = 2,
    val participants: String = ""
)

data class PetrichorChatMessage(
    val id: String = UUID.randomUUID().toString(),
    val isUser: Boolean,
    val text: String,
    val timestamp: Long = System.currentTimeMillis(),
    val sourceTag: String = "",
    val isStreaming: Boolean = false
)

data class CommunicationDraftRequest(val kind: String, val subjectHint: String = "") {
    companion object {
        fun parse(text: String): CommunicationDraftRequest? {
            val value = text.trim()
            if (!Regex("""\b(?:draft|compose|write|craft|prepare)\b""", RegexOption.IGNORE_CASE).containsMatchIn(value)) return null
            val lower = value.lowercase(Locale.ROOT)
            val kind = when {
                "email" in lower || "mail" in lower -> "email"
                "whatsapp" in lower -> "WhatsApp message"
                "sms" in lower || "text message" in lower -> "SMS"
                "reply" in lower || "respond" in lower -> "chat reply"
                else -> return null
            }
            val subject = Regex("""subject\s*[:=]\s*(.+)""", RegexOption.IGNORE_CASE).find(value)?.groupValues?.getOrNull(1).orEmpty()
            return CommunicationDraftRequest(kind, subject)
        }
    }
}

typealias JarvisChatMessage = PetrichorChatMessage

@OptIn(ExperimentalCoroutinesApi::class)
class RembrandtViewModel @JvmOverloads constructor(
    application: Application,
    private val repository: RembrandtRepository = RembrandtRepository(application)
) : AndroidViewModel(application) {

    private val appContext = application.applicationContext
    private val voiceRecorder = VoiceRecorderHelper(appContext)
    private val audioPlayer = AudioPlayerHelper()
    private val localLlm = LocalLlmManager(appContext)
    private var amplitudeJob: Job? = null
    private var pendingReplySource: CapturedNotificationEntity? = null
    private var pendingReplyEmailAddress: String = ""
    private var pendingReplyKind: String = ""

    private val _selectedDayKey = MutableStateFlow(currentDayKey())
    val selectedDayKey: StateFlow<String> = _selectedDayKey.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    private val _permissionHealth = MutableStateFlow(PermissionHealth())
    val permissionHealth: StateFlow<PermissionHealth> = _permissionHealth.asStateFlow()

    private val _isRecording = MutableStateFlow(false)
    val isRecording: StateFlow<Boolean> = _isRecording.asStateFlow()

    private val _recordingAmplitude = MutableStateFlow(0.1f)
    val recordingAmplitude: StateFlow<Float> = _recordingAmplitude.asStateFlow()

    private val _recordingSeconds = MutableStateFlow(0)
    val recordingSeconds: StateFlow<Int> = _recordingSeconds.asStateFlow()

    private val _playingAudioPath = MutableStateFlow<String?>(null)
    val playingAudioPath: StateFlow<String?> = _playingAudioPath.asStateFlow()

    private val _currentPlace = MutableStateFlow<CapturedPlace?>(null)
    val currentPlace: StateFlow<CapturedPlace?> = _currentPlace.asStateFlow()

    private val _isFetchingLocation = MutableStateFlow(false)
    val isFetchingLocation: StateFlow<Boolean> = _isFetchingLocation.asStateFlow()

    private val _pendingUpiDraft = MutableStateFlow<PendingUpiDraft?>(null)
    val pendingUpiDraft: StateFlow<PendingUpiDraft?> = _pendingUpiDraft.asStateFlow()

    private val _sharedNoteDraft = MutableStateFlow<String?>(null)
    val sharedNoteDraft: StateFlow<String?> = _sharedNoteDraft.asStateFlow()

    private val _isScanningSms = MutableStateFlow(false)
    val isScanningSms: StateFlow<Boolean> = _isScanningSms.asStateFlow()

    private val _isSyncingGmail = MutableStateFlow(false)
    val isSyncingGmail: StateFlow<Boolean> = _isSyncingGmail.asStateFlow()

    private val _gmailSyncStatus = MutableStateFlow<String?>(null)
    val gmailSyncStatus: StateFlow<String?> = _gmailSyncStatus.asStateFlow()

    private val _gmailSyncRange = MutableStateFlow(GmailSyncClient.GmailSyncRange.RECENT_40)
    val gmailSyncRange: StateFlow<GmailSyncClient.GmailSyncRange> = _gmailSyncRange.asStateFlow()

    private val _deviceContacts = MutableStateFlow<List<DeviceContact>>(emptyList())
    val deviceContacts: StateFlow<List<DeviceContact>> = _deviceContacts.asStateFlow()

    val listenerConnected: StateFlow<Boolean> = RembrandtNotificationListener.isListenerBound

    val localLlmStatus: StateFlow<LocalLlmStatus> = localLlm.status

    private val _petrichorMessages = MutableStateFlow(
        listOf(
            PetrichorChatMessage(
                isUser = false,
                text = "Hey, I'm Petrichor — 100% private and running directly on your phone. Ask me about your expenses, splits, unreplied WhatsApp/Gmail chats, or saved notes right now in Instant Memory Mode, or tap the Brain chip above to download an open-weights .litertlm LLM (Qwen3 0.6B or Gemma 4 E2B) for full offline reasoning.",
                sourceTag = "Instant Local Memory"
            )
        )
    )
    val petrichorMessages: StateFlow<List<PetrichorChatMessage>> = _petrichorMessages.asStateFlow()
    val jarvisMessages: StateFlow<List<PetrichorChatMessage>> = petrichorMessages

    val settings: StateFlow<RembrandtSettings> = repository.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), RembrandtSettings())

    val activeDays: StateFlow<List<String>> = repository.observeActiveDays()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val memories: StateFlow<List<MemoryEntryEntity>> = _searchQuery
        .flatMapLatest { query ->
            if (query.isBlank()) {
                _selectedDayKey.flatMapLatest { day -> repository.observeMemoriesForDay(day) }
            } else {
                repository.searchMemories(query.trim())
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val digest: StateFlow<DailyDigestEntity?> = _selectedDayKey
        .flatMapLatest { day -> repository.observeDigestForDay(day) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val dayNotifications: StateFlow<List<CapturedNotificationEntity>> = _selectedDayKey
        .flatMapLatest { day -> repository.observeNotificationsForDay(day) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allRecentNotifications: StateFlow<List<CapturedNotificationEntity>> =
        repository.observeAllRecentNotifications()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val unrepliedMessages: StateFlow<List<CapturedNotificationEntity>> =
        repository.observeUnrepliedMessages()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val watchRules: StateFlow<List<ContactWatchRuleEntity>> =
        repository.observeAllRules()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val expenses: StateFlow<List<ExpenseSplitEntity>> =
        repository.observeAllExpenses()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val knowledgeNodes: StateFlow<List<com.example.data.local.KnowledgeNodeEntity>> =
        repository.observeKnowledgeNodes().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val knowledgeEdges: StateFlow<List<com.example.data.local.KnowledgeEdgeEntity>> =
        repository.observeKnowledgeEdges().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val petrichorEvents: StateFlow<List<com.example.data.local.PetrichorEventEntity>> =
        repository.observePetrichorEvents().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val recurringPayments: StateFlow<List<com.example.data.local.RecurringPaymentEntity>> =
        repository.observeRecurringPayments().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val smartInbox: StateFlow<List<MessageInsightEntity>> =
        repository.observeSmartInbox().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun updateCommitmentStatus(id: String, status: String) {
        viewModelScope.launch { repository.updateMessageInsightStatus(id, status) }
    }

    fun rebuildPetrichorKnowledgeGraph() {
        viewModelScope.launch { repository.rebuildKnowledgeGraph() }
    }
    fun refreshRecurringPayments() {
        viewModelScope.launch { repository.refreshRecurringPaymentCandidates() }
    }

    fun setPetrichorEventStatus(id: String, status: String) {
        viewModelScope.launch { repository.updatePetrichorEventStatus(id, status) }
    }

    fun confirmRecurringPayment(id: String, confirmed: Boolean) {
        viewModelScope.launch { repository.confirmRecurringPayment(id, confirmed) }
    }

    fun refreshWeeklyFinancialReport() {
        viewModelScope.launch {
            _weeklyFinancialReport.value = repository.buildWeeklyFinancialReport()
        }
    }

    private val _weeklyFinancialReport = MutableStateFlow<RembrandtRepository.WeeklyFinancialReport?>(null)
    val weeklyFinancialReport: StateFlow<RembrandtRepository.WeeklyFinancialReport?> = _weeklyFinancialReport.asStateFlow()

    val placeTasks: StateFlow<List<PlaceTaskEntity>> =
        repository.observeAllPlaceTasks()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val smsRecords: StateFlow<List<SmsRecordEntity>> =
        repository.observeAllSms()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _callLogs = MutableStateFlow<List<CallLogRecord>>(emptyList())
    val callLogs: StateFlow<List<CallLogRecord>> = _callLogs.asStateFlow()
    private val _isScanningCallLogs = MutableStateFlow(false)
    val isScanningCallLogs: StateFlow<Boolean> = _isScanningCallLogs.asStateFlow()

    val gmailMessages: StateFlow<List<GmailMessageEntity>> =
        repository.observeAllGmailMessages()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val knownPeople: StateFlow<List<KnownPersonEntity>> =
        repository.observeAllPeople()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    init {
        refreshPermissions()
        viewModelScope.launch {
            val s = RembrandtPreferences(appContext).currentSettings()
            EveningDigestReceiver.scheduleDaily(appContext, s.eveningDigestHour, s.eveningDigestMinute)
            MorningBriefingReceiver.scheduleNext(appContext)
            com.example.system.WeeklyFinancialReportReceiver.scheduleNext(appContext)
            GeofenceManager.syncGeofences(appContext)
            repository.refreshPetrichorInsights()
            repository.rebuildKnowledgeGraph()
            repository.refreshRecurringPayments()
        }
    }

    fun refreshPetrichorInsights() {
        viewModelScope.launch {
            repository.refreshPetrichorInsights()
            repository.rebuildKnowledgeGraph()
            repository.refreshRecurringPayments()
        }
    }

    fun confirmEvent(event: com.example.data.local.PetrichorEventEntity) {
        viewModelScope.launch {
            repository.savePetrichorEvent(event.copy(status = "CONFIRMED", updatedAt = System.currentTimeMillis()))
        }
    }

    fun dismissEvent(id: String) {
        viewModelScope.launch { repository.updatePetrichorEventStatus(id, "DISMISSED") }
    }



    fun refreshPermissions() {
        val notifGranted = RembrandtNotificationListener.isAccessGranted(appContext)
        if (notifGranted) {
            RembrandtNotificationListener.requestRebindService(appContext)
        }

        val micGranted = ContextCompat.checkSelfPermission(
            appContext, Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED

        val postNotifGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                appContext, Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }

        val contactsGranted = ContactsHelper.hasReadContactsPermission(appContext)
        _permissionHealth.value = PermissionHealth(
            notificationAccess = notifGranted,
            overlayGranted = Settings.canDrawOverlays(appContext),
            foregroundLocation = LocationHelper.hasForegroundLocation(appContext),
            backgroundLocation = LocationHelper.hasBackgroundLocation(appContext),
            microphoneGranted = micGranted,
            postNotificationsGranted = postNotifGranted,
            readSmsGranted = SmsScanner.hasReadSmsPermission(appContext),
            readContactsGranted = contactsGranted,
            readCallLogGranted = CallLogScanner.hasPermission(appContext)
        )
        if (notifGranted) {
            if (RembrandtNotificationListener.isListenerBound.value) {
                RembrandtNotificationListener.syncActiveNotificationsNow()
            } else {
                RembrandtNotificationListener.requestRebindService(appContext)
            }
        }
        if (contactsGranted) {
            refreshDeviceContacts()
        }
    }

    fun refreshDeviceContacts() {
        viewModelScope.launch {
            if (ContactsHelper.hasReadContactsPermission(appContext)) {
                _deviceContacts.value = ContactsHelper.loadDeviceContacts(appContext)
            }
        }
    }

    fun confirmContactAsKnown(aliasUsed: String, contact: DeviceContact) {
        viewModelScope.launch {
            repository.confirmContactAsKnownPerson(
                displayName = contact.displayName,
                lookupKey = contact.lookupKey,
                phoneOrHandle = contact.phoneOrHandle,
                aliasUsed = aliasUsed
            )
            _statusBanner.value = if (aliasUsed.equals(contact.displayName, ignoreCase = true)) {
                "Linked ${contact.displayName} from Contacts"
            } else {
                "Remembered '$aliasUsed' is ${contact.displayName}"
            }
        }
    }

    fun linkNicknameToKnown(nickname: String, target: KnownPersonEntity) {
        viewModelScope.launch {
            repository.linkNicknameToKnownPerson(nickname, target)
            _statusBanner.value = "Remembered '$nickname' as nickname for ${target.displayName}"
        }
    }

    fun saveUnknownPerson(name: String, relationshipOrNote: String, phoneOrHandle: String) {
        if (name.isBlank()) return
        viewModelScope.launch {
            repository.saveUnknownPerson(name, relationshipOrNote, phoneOrHandle)
            _statusBanner.value = "Saved ${name.trim()} to your People memory"
        }
    }

    fun deleteKnownPerson(id: String) {
        viewModelScope.launch {
            repository.deleteKnownPerson(id)
        }
    }

    fun selectDay(dayKey: String) {
        _selectedDayKey.value = dayKey
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun clearStatusBanner() {
        _statusBanner.value = null
    }

    fun refreshDigest() {
        viewModelScope.launch {
            repository.generateDailyDigest(_selectedDayKey.value)
            _statusBanner.value = "Daily journal refreshed locally"
        }
    }

    fun fetchLocationSnapshot() {
        viewModelScope.launch {
            _isFetchingLocation.value = true
            _currentPlace.value = LocationHelper.fetchCurrentPlace(appContext)
            _isFetchingLocation.value = false
        }
    }

    suspend fun importPickedPhoto(uri: Uri): String? =
        MediaStorageHelper.copyUriToInternalPhoto(appContext, uri)

    fun saveQuickNote(
        title: String,
        body: String,
        photoPath: String?,
        attachLocation: Boolean
    ) {
        viewModelScope.launch {
            val place = if (attachLocation) {
                _currentPlace.value ?: LocationHelper.fetchCurrentPlace(appContext)
            } else null

            val type = if (!photoPath.isNullOrBlank()) MemoryType.PHOTO else MemoryType.NOTE
            val cleanTitle = title.trim().ifBlank {
                if (type == MemoryType.PHOTO) "Photo Memory" else "Quick Note"
            }
            val now = System.currentTimeMillis()
            val day = currentDayKey(now)
            repository.saveMemory(
                MemoryEntryEntity(
                    type = type.name,
                    title = cleanTitle,
                    body = body.trim(),
                    photoPath = photoPath,
                    placeName = place?.placeName,
                    latitude = place?.latitude,
                    longitude = place?.longitude,
                    dayKey = day,
                    createdAt = now
                )
            )
            _selectedDayKey.value = day
            _statusBanner.value = "Memory saved offline"
        }
    }

    fun startVoiceRecording() {
        if (_isRecording.value) return
        try {
            voiceRecorder.startRecording()
            _isRecording.value = true
            _recordingSeconds.value = 0
            amplitudeJob?.cancel()
            amplitudeJob = viewModelScope.launch {
                var ticks = 0
                while (_isRecording.value) {
                    _recordingAmplitude.value = voiceRecorder.maxAmplitudeNormalized()
                    delay(125L)
                    ticks++
                    if (ticks % 8 == 0) {
                        _recordingSeconds.value += 1
                    }
                }
            }
        } catch (e: Exception) {
            _isRecording.value = false
            _statusBanner.value = "Could not start microphone: ${e.localizedMessage ?: "error"}"
        }
    }

    fun stopVoiceRecordingAndSave(title: String, noteText: String, attachLocation: Boolean) {
        if (!_isRecording.value) return
        _isRecording.value = false
        amplitudeJob?.cancel()
        val result = voiceRecorder.stopRecording() ?: run {
            _statusBanner.value = "Voice recording was too short"
            return
        }
        val (path, durationSec) = result
        viewModelScope.launch {
            val place = if (attachLocation) {
                _currentPlace.value ?: LocationHelper.fetchCurrentPlace(appContext)
            } else null
            val now = System.currentTimeMillis()
            val day = currentDayKey(now)
            repository.saveMemory(
                MemoryEntryEntity(
                    type = MemoryType.VOICE.name,
                    title = title.trim().ifBlank { "Voice Memo (${durationSec}s)" },
                    body = noteText.trim().ifBlank { "Recorded audio reflection (${durationSec}s)" },
                    audioPath = path,
                    audioDurationSec = durationSec,
                    placeName = place?.placeName,
                    latitude = place?.latitude,
                    longitude = place?.longitude,
                    dayKey = day,
                    createdAt = now
                )
            )
            _selectedDayKey.value = day
            _statusBanner.value = "Voice memo saved"
        }
    }

    fun cancelVoiceRecording() {
        _isRecording.value = false
        amplitudeJob?.cancel()
        voiceRecorder.cancelRecording()
    }

    fun togglePlayAudio(path: String) {
        val started = audioPlayer.playOrPause(path) {
            _playingAudioPath.value = null
        }
        _playingAudioPath.value = if (started) path else null
    }

    fun deleteMemory(id: String) {
        viewModelScope.launch {
            repository.deleteMemory(id)
        }
    }

    fun restoreMemory(entry: MemoryEntryEntity) {
        viewModelScope.launch {
            repository.saveMemory(entry)
        }
    }

    // --- Watch Rules & Missed Replies ---

    fun addWatchRule(
        contactName: String,
        appFilter: AppFilter,
        delayMinutes: Int,
        deliveryMode: DeliveryMode
    ) {
        if (contactName.isBlank()) return
        viewModelScope.launch {
            val rule = ContactWatchRuleEntity(
                contactName = contactName.trim(),
                appFilter = appFilter.name,
                delayMinutes = delayMinutes.coerceIn(1, 180),
                deliveryMode = deliveryMode.name
            )
            repository.saveWatchRule(rule)

            val people = repository.getAllPeople()
            val pending = repository.getAllUnrepliedMessages()
            val now = System.currentTimeMillis()
            pending.filter { !it.reminderTriggered }.forEach { notif ->
                if (NotificationParsers.matchesWatchRule(
                        rule = rule,
                        packageName = notif.packageName,
                        senderOrTitle = notif.senderOrTitle,
                        contentText = notif.contentText,
                        knownPeople = people
                    )
                ) {
                    val elapsedMins = ((now - notif.timestamp) / 60_000L).toInt().coerceAtLeast(0)
                    val remaining = (rule.delayMinutes - elapsedMins).coerceAtLeast(1)
                    MissedReplyReceiver.schedule(
                        context = appContext,
                        notificationId = notif.id,
                        delayMinutes = remaining,
                        ruleMode = rule.deliveryMode
                    )
                }
            }
            RembrandtNotificationListener.syncActiveNotificationsNow()
            _statusBanner.value = "Watching ${contactName.trim()} (${appFilter.label})"
        }
    }

    fun autoHealNotificationListener() {
        refreshPermissions()
        viewModelScope.launch {
            if (RembrandtNotificationListener.isAccessGranted(appContext)) {
                val isBound = RembrandtNotificationListener.isListenerBound.value &&
                    RembrandtNotificationListener.hasActiveInstance()
                if (!isBound) {
                    RembrandtNotificationListener.bounceAndRebind(appContext)
                    kotlinx.coroutines.delay(350)
                    RembrandtNotificationListener.syncActiveNotificationsNow(appContext)
                }
            }
        }
    }

    fun rescanActiveNotifications() {
        refreshPermissions()
        viewModelScope.launch {
            if (!RembrandtNotificationListener.isAccessGranted(appContext)) {
                _statusBanner.value = "Turn on Notification Access so Rembrandt can read incoming WhatsApp & Gmail messages"
                return@launch
            }
            val isBound = RembrandtNotificationListener.isListenerBound.value &&
                RembrandtNotificationListener.hasActiveInstance()
            if (!isBound) {
                RembrandtNotificationListener.bounceAndRebind(appContext)
                kotlinx.coroutines.delay(350)
            }
            var synced = RembrandtNotificationListener.syncActiveNotificationsNow(appContext)
            if (!synced) {
                RembrandtNotificationListener.bounceAndRebind(appContext)
                kotlinx.coroutines.delay(450)
                synced = RembrandtNotificationListener.syncActiveNotificationsNow(appContext)
            }
            if (synced || RembrandtNotificationListener.isListenerBound.value) {
                val rules = repository.getEnabledWatchRules()
                val people = repository.getAllPeople()
                val pending = repository.getPendingReminderNotifications()
                val now = System.currentTimeMillis()
                pending.forEach { notif ->
                    val matchedRule = rules.firstOrNull { rule ->
                        NotificationParsers.matchesWatchRule(
                            rule = rule,
                            packageName = notif.packageName,
                            senderOrTitle = notif.senderOrTitle,
                            contentText = notif.contentText,
                            knownPeople = people
                        )
                    } ?: return@forEach
                    val elapsedMins = ((now - notif.timestamp) / 60_000L).toInt().coerceAtLeast(0)
                    val remaining = (matchedRule.delayMinutes - elapsedMins).coerceAtLeast(1)
                    MissedReplyReceiver.schedule(
                        context = appContext,
                        notificationId = notif.id,
                        delayMinutes = remaining,
                        ruleMode = matchedRule.deliveryMode
                    )
                }
                // Silent background sync success
            } else {
                _statusBanner.value = "Reconnecting Notification Reader..."
            }
        }
    }

    fun toggleWatchRule(id: String, enabled: Boolean) {
        viewModelScope.launch { repository.setWatchRuleEnabled(id, enabled) }
    }

    fun deleteWatchRule(id: String) {
        viewModelScope.launch { repository.deleteWatchRule(id) }
    }

    fun markSmartInboxConversationReplied(notificationIds: List<String>) {
        if (notificationIds.isEmpty()) return
        viewModelScope.launch {
            notificationIds.forEach { repository.markNotificationReplied(it) }
        }
    }

    fun archiveSmartInboxConversation(notificationIds: List<String>) {
        if (notificationIds.isEmpty()) return
        viewModelScope.launch {
            notificationIds.forEach { repository.archiveSmartInboxNotification(it) }
        }
    }

    fun snoozeSmartInboxConversation(notificationIds: List<String>, durationMillis: Long) {
        if (notificationIds.isEmpty()) return
        val until = System.currentTimeMillis() + durationMillis
        viewModelScope.launch {
            notificationIds.forEach { repository.snoozeNotification(it, until) }
        }
    }

    fun markMessageReplied(id: String) {
        viewModelScope.launch { repository.markNotificationReplied(id) }
    }

    fun nudgeMessageNow(notif: CapturedNotificationEntity) {
        val mode = settings.value.defaultReplyMode
        val elapsedMins = ((System.currentTimeMillis() - notif.timestamp) / 60_000L)
            .toInt()
            .coerceAtLeast(1)
        AlertDispatcher.triggerMissedReplyAlert(
            context = appContext,
            notificationId = notif.id,
            sender = notif.senderOrTitle,
            appLabel = notif.appLabel,
            packageName = notif.packageName,
            preview = notif.contentText,
            delayMinutes = elapsedMins,
            mode = mode
        )
    }

    // --- UPI & Expense Splits ---

    fun openUpiDraft(draft: PendingUpiDraft) {
        _pendingUpiDraft.value = draft
    }

    fun clearUpiDraft() {
        _pendingUpiDraft.value = null
    }

    fun openSharedTextDraft(text: String) {
        _sharedNoteDraft.value = text
    }

    fun clearSharedNoteDraft() {
        _sharedNoteDraft.value = null
    }

    fun saveExpenseSplit(
        merchant: String,
        upiApp: String,
        amount: Double,
        splitMode: SplitMode,
        peopleCount: Int,
        participants: String,
        billPhotoPath: String?,
        attachLocation: Boolean
    ) {
        if (amount <= 0.0) return
        viewModelScope.launch {
            val place = if (attachLocation) {
                _currentPlace.value ?: LocationHelper.fetchCurrentPlace(appContext)
            } else null
            repository.saveExpenseWithMemory(
                merchant = merchant.trim().ifBlank { "UPI Payment" },
                upiApp = upiApp.trim().ifBlank { "UPI" },
                totalAmount = amount,
                splitMode = splitMode,
                peopleCount = peopleCount,
                participants = participants.trim(),
                billPhotoPath = billPhotoPath,
                placeName = place?.placeName,
                latitude = place?.latitude,
                longitude = place?.longitude
            )
            _pendingUpiDraft.value = null
            _statusBanner.value = "Expense saved to timeline"
        }
    }

    fun toggleExpenseSettled(id: String, settled: Boolean) {
        viewModelScope.launch { repository.setExpenseSettled(id, settled) }
    }

    fun deleteExpense(id: String) {
        viewModelScope.launch { repository.deleteExpense(id) }
    }

    fun attachBillToExpense(expenseId: String, uri: Uri) {
        viewModelScope.launch {
            val path = MediaStorageHelper.copyUriToInternalPhoto(appContext, uri) ?: return@launch
            repository.attachBillPhotoToExpense(expenseId, path)
            _statusBanner.value = "Bill photo attached"
        }
    }

    // --- Place Tasks & Geofences ---

    fun addPlaceTask(
        placeName: String,
        title: String,
        checklistTexts: List<String>,
        latitude: Double,
        longitude: Double,
        radiusMeters: Float,
        deliveryMode: DeliveryMode,
        triggerOnExit: Boolean = false
    ) {
        if (placeName.isBlank() || title.isBlank()) return
        viewModelScope.launch {
            val items = checklistTexts
                .map { it.trim() }
                .filter { it.isNotBlank() }
                .map { ChecklistItem(text = it) }
            repository.savePlaceTask(
                PlaceTaskEntity(
                    placeName = placeName.trim(),
                    latitude = latitude,
                    longitude = longitude,
                    radiusMeters = radiusMeters.coerceIn(100f, 1000f),
                    title = title.trim(),
                    checklistJson = ChecklistItem.listToJson(items),
                    deliveryMode = deliveryMode.name,
                    triggerOnExit = triggerOnExit
                )
            )
            GeofenceManager.syncGeofences(appContext)
            _statusBanner.value = "Place alert saved for ${placeName.trim()}"
        }
    }

    fun togglePlaceChecklistItem(taskId: String, itemId: String) {
        viewModelScope.launch { repository.togglePlaceChecklistItem(taskId, itemId) }
    }

    fun togglePlaceTaskActive(id: String, active: Boolean) {
        viewModelScope.launch {
            repository.setPlaceTaskActive(id, active)
            GeofenceManager.syncGeofences(appContext)
        }
    }

    fun deletePlaceTask(id: String) {
        viewModelScope.launch {
            repository.deletePlaceTask(id)
            GeofenceManager.syncGeofences(appContext)
        }
    }

    fun triggerPlaceArrivalNow(task: PlaceTaskEntity) {
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            repository.markPlaceTaskTriggered(task.id, now)
            repository.saveMemory(
                MemoryEntryEntity(
                    type = MemoryType.PLACE_EVENT.name,
                    title = "Arrived at ${task.placeName}",
                    body = task.title,
                    placeName = task.placeName,
                    latitude = task.latitude,
                    longitude = task.longitude,
                    dayKey = currentDayKey(now),
                    createdAt = now
                )
            )
            val mode = DeliveryMode.entries.firstOrNull { it.name == task.deliveryMode }
                ?: DeliveryMode.OVERLAY
            AlertDispatcher.triggerPlaceAlert(
                context = appContext,
                taskId = task.id,
                placeName = task.placeName,
                title = task.title,
                checklistJson = task.checklistJson,
                mode = mode
            )
        }
    }

    // --- Past SMS & Gmail Inbox Categorization ---

    fun scanCallHistory() {
        if (_isScanningCallLogs.value) return
        viewModelScope.launch {
            if (!CallLogScanner.hasPermission(appContext)) {
                _statusBanner.value = "Grant Call History permission to scan recent calls"
                return@launch
            }
            _isScanningCallLogs.value = true
            try {
                _callLogs.value = CallLogScanner.readRecent(appContext, limit = 1000)
                _statusBanner.value = "Loaded ${_callLogs.value.size} recent calls locally"
            } catch (e: Exception) {
                _statusBanner.value = "Call history scan failed: ${e.localizedMessage ?: "error"}"
            } finally {
                _isScanningCallLogs.value = false
            }
        }
    }

    fun scanPastSms() {
        if (_isScanningSms.value) return
        viewModelScope.launch {
            if (!SmsScanner.hasReadSmsPermission(appContext)) {
                _statusBanner.value = "Grant SMS permission to scan past messages"
                return@launch
            }
            _isScanningSms.value = true
            try {
                val scanned = SmsScanner.scanInbox(appContext)
                repository.saveScannedSms(scanned)
                val txnCount = scanned.count { it.category == SmsCategory.TRANSACTION.name }
                val promoCount = scanned.count { it.category == SmsCategory.PROMOTION.name }
                _statusBanner.value = if (scanned.isEmpty()) {
                    "No SMS messages found in inbox"
                } else {
                    "Scanned ${scanned.size} SMS: $txnCount transactions, $promoCount promotions"
                }
            } catch (e: Exception) {
                _statusBanner.value = "SMS scan failed: ${e.localizedMessage ?: "error"}"
            } finally {
                _isScanningSms.value = false
            }
        }
    }

    fun importSmsAsExpense(sms: SmsRecordEntity) {
        viewModelScope.launch {
            repository.markSmsImported(sms.id)
            _pendingUpiDraft.value = PendingUpiDraft(
                merchant = sms.merchant?.takeIf { it.isNotBlank() } ?: sms.address,
                upiApp = sms.paymentMode ?: "SMS Bank",
                amount = sms.amount ?: 0.0,
                peopleCount = 2
            )
        }
    }

    fun markSmsCategory(sms: SmsRecordEntity, category: SmsCategory) {
        viewModelScope.launch {
            repository.updateSmsCategory(sms.id, category, userMarked = true)
            _statusBanner.value = when (category) {
                SmsCategory.PROMOTION -> "Marked SMS as Promotion — removed from expenses"
                SmsCategory.SPAM -> "Marked SMS as Spam — removed from expenses"
                else -> "Updated SMS category to ${category.label}"
            }
        }
    }

    fun restoreSmsClassification(sms: SmsRecordEntity) {
        viewModelScope.launch {
            val reclassified = com.example.domain.SmsCategorizer.classify(
                address = sms.address,
                body = sms.body,
                timestamp = sms.timestamp
            )
            val restored = SmsCategory.entries.firstOrNull { it.name == reclassified.category }
                ?: SmsCategory.OTHER
            repository.updateSmsCategory(sms.id, restored, userMarked = false)
            _statusBanner.value = "Restored SMS as ${restored.label}"
        }
    }

    fun markGmailGenre(email: GmailMessageEntity, genre: EmailGenre) {
        viewModelScope.launch {
            repository.updateGmailGenre(email.id, genre, userMarked = true)
            _statusBanner.value = "Marked email as ${genre.label}"
        }
    }

    fun markNotificationSpamOrPromo(notif: CapturedNotificationEntity) {
        viewModelScope.launch {
            repository.markNotificationSpamOrPromo(notif.id, true)
            _statusBanner.value = "Marked notification from ${notif.senderOrTitle} as Promo/Spam"
        }
    }

    fun setGmailSyncRange(range: GmailSyncClient.GmailSyncRange) {
        _gmailSyncRange.value = range
    }

    fun startGmailSync() {
        _isSyncingGmail.value = true
        _gmailSyncStatus.value = "Authorizing Gmail read-only access…"
    }

    fun syncGmailWithToken(accessToken: String) {
        viewModelScope.launch {
            val range = _gmailSyncRange.value
            _isSyncingGmail.value = true
            _gmailSyncStatus.value = "Syncing Gmail (${range.label})…"
            val existingIds = repository.getExistingApiGmailIds()
            val result = GmailSyncClient.fetchRecentMessages(
                accessToken = accessToken,
                range = range,
                alreadySyncedIds = existingIds
            )
            result.onSuccess { newMessages ->
                repository.saveGmailMessages(newMessages)
                val totalNow = gmailMessages.value.size.coerceAtLeast(existingIds.size + newMessages.size)
                val genres = newMessages.map { it.genre }.distinct().size
                _gmailSyncStatus.value = when {
                    newMessages.isEmpty() && existingIds.isEmpty() ->
                        "No Gmail messages found in ${range.label}"
                    newMessages.isEmpty() ->
                        "${range.label} is already up to date ($totalNow synced locally)"
                    else ->
                        "Synced ${newMessages.size} new emails across $genres genres (${range.label})"
                }
                _statusBanner.value = _gmailSyncStatus.value
            }.onFailure { err ->
                val msg = err.localizedMessage ?: "Unable to sync Gmail"
                if (msg.contains("401")) {
                    GmailSyncClient.clearCachedToken(appContext, accessToken)
                }
                _gmailSyncStatus.value = msg
                _statusBanner.value = msg
            }
            _isSyncingGmail.value = false
        }
    }

    fun setGmailSyncError(message: String) {
        _isSyncingGmail.value = false
        _gmailSyncStatus.value = message
        _statusBanner.value = message
    }

    fun watchGmailSender(email: GmailMessageEntity) {
        viewModelScope.launch {
            repository.saveWatchRule(
                ContactWatchRuleEntity(
                    contactName = email.senderName,
                    appFilter = AppFilter.GMAIL.name,
                    delayMinutes = 10,
                    deliveryMode = settings.value.defaultReplyMode.name
                )
            )
            _statusBanner.value = "Watching Gmail replies from ${email.senderName}"
        }
    }

    fun saveGmailToTimeline(email: GmailMessageEntity) {
        viewModelScope.launch {
            val genreLabel = EmailGenre.entries.firstOrNull { it.name == email.genre }?.label ?: email.genre
            val now = System.currentTimeMillis()
            val day = currentDayKey(now)
            repository.saveMemory(
                MemoryEntryEntity(
                    type = MemoryType.EMAIL_LOG.name,
                    title = "${email.senderName}: ${email.subject}",
                    body = email.snippet.ifBlank { email.senderEmail },
                    sourceApp = "Gmail • $genreLabel",
                    dayKey = day,
                    createdAt = now
                )
            )
            _selectedDayKey.value = day
            _statusBanner.value = "Saved Gmail thread to timeline"
        }
    }

    // --- Settings & Diagnostics Sandbox ---

    fun updateDigestTime(hour: Int, minute: Int) {
        viewModelScope.launch {
            repository.updateDigestTime(hour, minute)
            EveningDigestReceiver.scheduleDaily(appContext, hour, minute)
            _statusBanner.value = "Evening digest scheduled for %02d:%02d".format(hour, minute)
        }
    }

    fun updateUpiMode(mode: DeliveryMode) {
        viewModelScope.launch { repository.updateUpiPromptMode(mode) }
    }

    fun updateReplyMode(mode: DeliveryMode) {
        viewModelScope.launch { repository.updateDefaultReplyMode(mode) }
    }

    fun setMonitorWhatsApp(enabled: Boolean) {
        viewModelScope.launch { repository.setMonitorWhatsApp(enabled) }
    }

    fun setMonitorGmail(enabled: Boolean) {
        viewModelScope.launch { repository.setMonitorGmail(enabled) }
    }

    fun setMonitorMessages(enabled: Boolean) {
        viewModelScope.launch { repository.setMonitorMessages(enabled) }
    }

    fun setMonitorUpi(enabled: Boolean) {
        viewModelScope.launch { repository.setMonitorUpi(enabled) }
    }

    fun setFilterOtps(enabled: Boolean) {
        viewModelScope.launch { repository.setFilterOtps(enabled) }
    }

    fun simulateMissedWhatsApp() {
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            val notif = CapturedNotificationEntity(
                packageName = "com.whatsapp",
                appLabel = "WhatsApp",
                category = NotificationCategory.MESSAGE.name,
                senderOrTitle = "Rohan Sharma",
                contentText = "Hey, are we still meeting near Indiranagar at 6 PM?",
                dayKey = currentDayKey(now),
                timestamp = now - 10 * 60_000L
            )
            repository.insertCapturedNotification(notif)
            AlertDispatcher.triggerMissedReplyAlert(
                context = appContext,
                notificationId = notif.id,
                sender = notif.senderOrTitle,
                appLabel = "WhatsApp",
                packageName = notif.packageName,
                preview = notif.contentText,
                delayMinutes = 10,
                mode = settings.value.defaultReplyMode
            )
            _statusBanner.value = "Triggered sample WhatsApp missed-reply alert"
        }
    }

    fun simulateGmailPriority() {
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            val notif = CapturedNotificationEntity(
                packageName = "com.google.android.gm",
                appLabel = "Gmail",
                category = NotificationCategory.EMAIL.name,
                senderOrTitle = "Dr. Meera Nair (Clinic)",
                contentText = "Appointment confirmation & lab invoice attached for tomorrow 10:30 AM",
                dayKey = currentDayKey(now),
                timestamp = now - 15 * 60_000L
            )
            repository.insertCapturedNotification(notif)
            repository.saveGmailMessage(
                EmailCategorizer.classify(
                    id = "sample_gmail_${now}",
                    rawFrom = "Dr. Meera Nair <appointments@sunriseclinic.in>",
                    subject = "Appointment confirmation & lab invoice",
                    snippet = notif.contentText,
                    timestamp = notif.timestamp,
                    sourceType = "SAMPLE"
                )
            )
            AlertDispatcher.triggerMissedReplyAlert(
                context = appContext,
                notificationId = notif.id,
                sender = notif.senderOrTitle,
                appLabel = "Gmail",
                packageName = notif.packageName,
                preview = notif.contentText,
                delayMinutes = 15,
                mode = settings.value.defaultReplyMode
            )
            _statusBanner.value = "Captured sample Gmail thread & triggered alert"
        }
    }

    fun simulateUpiPayment() {
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            val notif = CapturedNotificationEntity(
                packageName = "com.google.android.apps.nbu.paisa.user",
                appLabel = "Google Pay",
                category = NotificationCategory.UPI.name,
                senderOrTitle = "Third Wave Coffee",
                contentText = "Paid ₹480.00 to Third Wave Coffee via UPI",
                amount = 480.0,
                merchantOrPayee = "Third Wave Coffee",
                dayKey = currentDayKey(now),
                timestamp = now
            )
            repository.insertCapturedNotification(notif)
            AlertDispatcher.triggerUpiAlert(
                context = appContext,
                notifId = notif.id,
                amount = 480.0,
                merchant = "Third Wave Coffee",
                upiApp = "Google Pay",
                mode = settings.value.upiPromptMode
            )
            _statusBanner.value = "Triggered sample UPI split & bill prompt"
        }
    }

    suspend fun exportArchiveJson(): String = repository.exportArchiveJson()

    suspend fun exportTodayMarkdown(): String = repository.exportJournalMarkdown(_selectedDayKey.value)

    fun importArchiveJson(jsonText: String) {
        viewModelScope.launch {
            try {
                val count = repository.importArchiveJson(jsonText)
                GeofenceManager.syncGeofences(appContext)
                _statusBanner.value = "Imported $count records into local journal"
            } catch (e: Exception) {
                _statusBanner.value = "Import failed: ${e.localizedMessage ?: "Invalid archive"}"
            }
        }
    }

    // --- Petrichor Purely On-Phone Local LLM & Memory Assistant ---

    fun ensureSavedLocalModelLoaded() {
        viewModelScope.launch {
            val saved = repository.settingsFlow
            val currentSettings = settings.value
            localLlm.setPreferGpu(currentSettings.preferGpuLlm)
            localLlm.refreshInstalledModels()
            val savedPath = currentSettings.selectedLocalModelPath
            val st = localLlm.status.value
            if (savedPath.isNotBlank() && File(savedPath).exists() && !st.isLoaded && !st.isLoading) {
                localLlm.loadModel(savedPath, currentSettings.preferGpuLlm)
            }
        }
    }

    fun reviewCapturedTextWithPetrichor(sourceText: String, sourceLabel: String) {
        val text = sourceText.trim()
        if (text.isBlank()) return
        if (!localLlm.status.value.isLoaded) {
            _petrichorMessages.update { it + PetrichorChatMessage(
                isUser = false,
                text = "Load your on-device model to run a structured review. Your captured text stays on this device.",
                sourceTag = "Petrichor · Model needed"
            ) }
            return
        }
        if (localLlm.status.value.isGenerating) return
        _petrichorMessages.update { it + PetrichorChatMessage(
            isUser = true,
            text = "Review this $sourceLabel for a possible follow-up."
        ) }
        val assistantId = UUID.randomUUID().toString()
        _petrichorMessages.update { it + PetrichorChatMessage(
            id = assistantId,
            isUser = false,
            text = "Reviewing the source and checking its evidence…",
            sourceTag = "Petrichor · Structured review",
            isStreaming = true
        ) }
        localLlm.generateReply(
            prompt = PetrichorStructuredIntelligence.buildExtractionPrompt(text, sourceLabel),
            onTokenChunk = {},
            taskProfile = InferenceTaskProfile.STRUCTURED_EXTRACTION,
            onCompleted = { result ->
                val proposal = result.getOrNull()?.let { raw -> PetrichorStructuredIntelligence.parseAndValidate(raw, text) }
                val response = when {
                    result.isFailure -> "The local review could not complete. No action was taken."
                    proposal == null -> "I couldn't validate a structured result from this source. You can ask me about it directly, and I'll keep the source as evidence rather than guessing."
                    proposal.kind == PetrichorProposalKind.NONE -> "I couldn't find a clear follow-up in this source."
                    !PetrichorStructuredIntelligence.isActionable(proposal) ->
                        "I found a possible ${proposal.kind.name.lowercase().replace('_', ' ')}, but its evidence is too uncertain to turn into an action.\n\nPossible meaning: ${proposal.summary}\nEvidence: “${proposal.evidence}”\nConfidence: ${(proposal.confidence * 100).toInt()}%"
                    else -> buildString {
                        appendLine(proposal.summary)
                        proposal.person?.let { appendLine("Person: $it") }
                        proposal.dueAtMillis?.let { appendLine("Possible date: ${java.text.SimpleDateFormat("EEE, d MMM · h:mm a", java.util.Locale.getDefault()).format(java.util.Date(it))}") }
                        appendLine()
                        appendLine("Evidence: “${proposal.evidence}”")
                        append("Confidence: ${(proposal.confidence * 100).toInt()}% · Proposal only — nothing has been saved, scheduled or sent.")
                    }
                }
                _petrichorMessages.update { messages ->
                    messages.map { if (it.id == assistantId) it.copy(text = response, isStreaming = false) else it }
                }
            }
        )
    }

    fun sendPetrichorMessage(rawQuery: String) {
        val query = rawQuery.trim()
        if (query.isBlank() || localLlm.status.value.isGenerating) return

        _petrichorMessages.update { it + PetrichorChatMessage(isUser = true, text = query) }

        val replySource = pendingReplySource
        if (replySource != null) {
            val replyKind = pendingReplyKind
            val replyEmail = pendingReplyEmailAddress
            pendingReplySource = null
            pendingReplyEmailAddress = ""
            pendingReplyKind = ""
            draftCommunication(query, replySource, replyEmail, replyKind)
            return
        }

        // Keep the deterministic path for explicit memory commands, including Instant Memory mode.
        val explicitIntent = PetrichorActionRouter.parse(query)
        if (explicitIntent is PetrichorActionIntent.CaptureMemory) {
            savePetrichorMemory(explicitIntent)
            return
        }

        // Resolve clear relative-time reminders locally and deterministically. Do not send
        // these to the chat answer path, where they can be mistaken for memory questions.
        PetrichorActionRouter.parseRelativeReminder(query)?.let { reminder ->
            schedulePetrichorReminder(reminder)
            return
        }

        if (CommunicationDraftRequest.parse(query) != null) {
            draftCommunication(query)
            return
        }

        // Never let ordinary questions enter the action classifier. This keeps queries
        // such as "when did Lakshmi last message me?" on the normal retrieval/chat path.
        if (!PetrichorActionRouter.mayBeActionRequest(query)) {
            continuePetrichorChat(query)
            return
        }

        // Only explicit action-shaped requests are classified into app operations.
        if (localLlm.status.value.isLoaded) {
            localLlm.generateReply(
                prompt = PetrichorActionRouter.buildClassificationPrompt(query),
                onTokenChunk = {},
                onCompleted = { result ->
                    val intent = result.getOrNull()?.let(PetrichorActionRouter::parseModelDecision)
                    when (intent) {
                        is PetrichorActionIntent.CaptureMemory -> savePetrichorMemory(intent)
                        is PetrichorActionIntent.CreateReminder -> schedulePetrichorReminder(intent)
                        is PetrichorActionIntent.NeedsClarification -> {
                            _petrichorMessages.update {
                                it + PetrichorChatMessage(
                                    isUser = false,
                                    text = intent.question,
                                    sourceTag = "Petrichor · Clarification"
                                )
                            }
                        }
                        null -> viewModelScope.launch {
                            // The classifier and answer share the single local inference engine.
                            while (localLlm.status.value.isGenerating) delay(40)
                            continuePetrichorChat(query)
                        }
                    }
                }
            )
            return
        }

        continuePetrichorChat(query)
    }

    private fun savePetrichorMemory(intent: PetrichorActionIntent.CaptureMemory) {
        viewModelScope.launch {
            runCatching {
                val now = System.currentTimeMillis()
                val day = currentDayKey(now)
                repository.saveMemory(
                    MemoryEntryEntity(
                        type = MemoryType.NOTE.name,
                        title = intent.title,
                        body = intent.body,
                        sourceApp = "Petrichor",
                        dayKey = day,
                        createdAt = now
                    )
                )
                _selectedDayKey.value = day
                _statusBanner.value = "Memory saved from Petrichor"
                _petrichorMessages.update {
                    it + PetrichorChatMessage(
                        isUser = false,
                        text = "I've saved this to your timeline as a memory: ${intent.title}.",
                        sourceTag = "Petrichor · App Action"
                    )
                }
            }.onFailure { error ->
                _petrichorMessages.update {
                    it + PetrichorChatMessage(
                        isUser = false,
                        text = "I couldn't save that memory: ${error.localizedMessage ?: "storage error"}.",
                        sourceTag = "Petrichor · App Action"
                    )
                }
            }
        }
    }

    private fun schedulePetrichorReminder(intent: PetrichorActionIntent.CreateReminder) {
        viewModelScope.launch {
            runCatching {
                val reminder = ScheduledPetrichorReminder(
                    id = UUID.randomUUID().toString(),
                    title = intent.title,
                    triggerAtMillis = intent.triggerAtMillis
                )
                PetrichorReminderScheduler.schedule(appContext, reminder)
                val whenText = SimpleDateFormat("EEE, MMM d 'at' h:mm a", Locale.getDefault())
                    .format(Date(intent.triggerAtMillis))
                _statusBanner.value = "Petrichor reminder scheduled"
                _petrichorMessages.update {
                    it + PetrichorChatMessage(
                        isUser = false,
                        text = "Reminder set: ${intent.title} — ${whenText}.",
                        sourceTag = "Petrichor · Reminder"
                    )
                }
            }.onFailure { error ->
                _petrichorMessages.update {
                    it + PetrichorChatMessage(
                        isUser = false,
                        text = "I couldn't schedule that reminder: ${error.localizedMessage ?: "unknown error"}.",
                        sourceTag = "Petrichor · Reminder"
                    )
                }
            }
        }
    }

    private fun beginReplyDraft(source: CapturedNotificationEntity, kind: String, emailAddress: String = "") {
        pendingReplySource = source
        pendingReplyEmailAddress = emailAddress
        pendingReplyKind = kind
        _petrichorMessages.update {
            it + PetrichorChatMessage(
                isUser = false,
                text = "Replying to ${source.senderOrTitle}:\n“${source.contentText.take(500)}”\n\nWhat would you like to say? Type your own wording or describe the reply you want me to write. I won't open WhatsApp, SMS or email until you approve the draft.",
                sourceTag = "Petrichor · Reply setup"
            )
        }
    }

    fun draftReplyToNotification(notification: CapturedNotificationEntity) {
        val kind = when {
            notification.packageName == "com.whatsapp" || notification.packageName == "com.whatsapp.w4b" -> "WhatsApp reply"
            notification.category == NotificationCategory.EMAIL.name -> "email reply"
            else -> "SMS reply"
        }
        beginReplyDraft(notification, kind)
    }

    fun draftReplyToEmail(email: GmailMessageEntity) {
        val source = CapturedNotificationEntity(
            packageName = "com.google.android.gm", appLabel = "Gmail",
            category = NotificationCategory.EMAIL.name, senderOrTitle = email.senderName,
            contentText = "Subject: ${email.subject}\n${email.bodyText.ifBlank { email.snippet }}"
        )
        beginReplyDraft(source, "email reply", email.senderEmail)
    }

    fun draftReplyToSms(sms: SmsRecordEntity) {
        val source = CapturedNotificationEntity(
            packageName = "com.google.android.apps.messaging", appLabel = "SMS",
            category = NotificationCategory.MESSAGE.name, senderOrTitle = sms.address, contentText = sms.body
        )
        beginReplyDraft(source, "SMS reply")
    }

    private fun draftCommunication(query: String, sourceNotification: CapturedNotificationEntity? = null, emailAddress: String = "", kindOverride: String = "") {
        val request = CommunicationDraftRequest(kindOverride).takeIf { kindOverride.isNotBlank() } ?: CommunicationDraftRequest.parse(query) ?: return
        if (localLlm.status.value.isGenerating) {
            _petrichorMessages.update { it + PetrichorChatMessage(isUser = false, text = "Petrichor is finishing another task. Please try Draft Reply again in a moment.", sourceTag = "Petrichor · Busy") }
            return
        }
        _petrichorMessages.update {
            it + PetrichorChatMessage(isUser = false, text = "Preparing a private ${request.kind} draft… I'll start as soon as the on-device model is ready.", sourceTag = "Petrichor · Waiting for model", isStreaming = true)
        }
        ensureSavedLocalModelLoaded()
        viewModelScope.launch {
            var waitedMs = 0L
            while (!localLlm.status.value.isLoaded && localLlm.status.value.errorMessage == null && waitedMs < 120_000L) {
                delay(250)
                waitedMs += 250L
            }
            if (!localLlm.status.value.isLoaded) {
                _petrichorMessages.update { messages ->
                    messages.map { msg ->
                        if (msg.sourceTag == "Petrichor · Waiting for model" && msg.isStreaming) {
                            msg.copy(text = localLlm.status.value.errorMessage ?: "The on-device model did not become ready. Open the model control above and load Gemma/Qwen, then try Draft Reply again.", sourceTag = "Petrichor · Model unavailable", isStreaming = false)
                        } else msg
                    }
                }
                return@launch
            }
            val signals = repository.getCapturedSignalsSince(System.currentTimeMillis() - 3L * 86_400_000L)
            val brief = PetrichorMemoryContext.buildContextBrief(
                query = query, memories = repository.getAllMemories(), expenses = expenses.value,
                unreplied = unrepliedMessages.value, smsRecords = smsRecords.value,
                gmailMessages = gmailMessages.value, placeTasks = placeTasks.value,
                knownPeople = knownPeople.value, callLogs = emptyList(),
                capturedSignals = signals, dayKey = currentDayKey()
            )
            val prompt = """
                You are Petrichor, a private writing assistant. Draft the requested ${request.kind}.
                Use supplied context only when relevant. Do not invent facts, promises, dates, or attachments.
                Output ONLY the finished message body, without commentary, markdown fences, recipient headers,
                or claims that it was sent. Match the requested tone and preserve the user's meaning.
                User instruction: $query
                Relevant personal context (may be empty): $brief
                Exact source message to reply to (if provided): ${sourceNotification?.senderOrTitle.orEmpty()}: ${sourceNotification?.contentText.orEmpty()}
            """.trimIndent()
            localLlm.generateReply(prompt = prompt, onTokenChunk = {}, onCompleted = { result ->
                result.onSuccess { raw ->
                    val body = raw.trim().trim('“', '”', '"').takeIf { it.isNotBlank() }
                    val sourceText = sourceNotification?.contentText.orEmpty().trim()
                    if (body != null && sourceText.isNotBlank() &&
                        body.replace(Regex("\\s+"), " ").equals(sourceText.replace(Regex("\\s+"), " "), ignoreCase = true)
                    ) {
                        _petrichorMessages.update { messages ->
                            messages.map { msg ->
                                if (msg.sourceTag == "Petrichor · Waiting for model" && msg.isStreaming) {
                                    msg.copy(text = "I repeated the original message instead of composing a reply. Please tell me the point you want to communicate, such as: “say I can attend at 8”.", sourceTag = "Petrichor · Needs instruction", isStreaming = false)
                                } else msg
                            }
                        }
                        return@generateReply
                    }
                    if (body == null) {
                        _petrichorMessages.update { it + PetrichorChatMessage(isUser = false, text = "I couldn't produce a usable draft. Please rephrase the instruction.", sourceTag = "Petrichor · Drafting") }
                    } else {
                        val intent = when (request.kind) {
                            "email", "email reply" -> Intent(Intent.ACTION_SEND).apply {
                                type = "message/rfc822"
                                putExtra(Intent.EXTRA_SUBJECT, if (sourceNotification != null) "Re: __SENDER__" else request.subjectHint)
                                if (emailAddress.isNotBlank()) putExtra(Intent.EXTRA_EMAIL, arrayOf(emailAddress))
                                putExtra(Intent.EXTRA_TEXT, body)
                            }
                            "WhatsApp message", "WhatsApp reply" -> Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"; putExtra(Intent.EXTRA_TEXT, body)
                                setPackage(if (sourceNotification?.packageName == "com.whatsapp.w4b") "com.whatsapp.w4b" else "com.whatsapp")
                            }
                            else -> if (sourceNotification?.packageName == "com.google.android.apps.messaging") Intent(Intent.ACTION_SENDTO).apply {
                                data = Uri.parse("smsto:${Uri.encode(sourceNotification.senderOrTitle)}")
                                putExtra("sms_body", body)
                            } else Intent(Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(Intent.EXTRA_TEXT, body) }
                        }.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        val opened = runCatching {
                            appContext.startActivity(Intent.createChooser(intent, "Review your ${request.kind}").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                        }.isSuccess
                        _petrichorMessages.update { messages ->
                            messages.map { msg ->
                                if (msg.sourceTag == "Petrichor · Waiting for model" && msg.isStreaming) {
                                    msg.copy(text = "Draft prepared:\n\n$body\n\n" + if (opened) "A compose/share screen was opened. Review and edit before sending; nothing has been sent." else "I couldn't open a compatible app. You can copy this draft; nothing has been sent.", sourceTag = "Petrichor · Draft ready", isStreaming = false)
                                } else msg
                            }
                        }
                    }
                }.onFailure { error ->
                    _petrichorMessages.update { messages ->
                        messages.map { msg ->
                            if (msg.sourceTag == "Petrichor · Waiting for model" && msg.isStreaming) msg.copy(text = "Drafting failed: ${error.localizedMessage ?: "local model error"}.", sourceTag = "Petrichor · Drafting failed", isStreaming = false) else msg
                        }
                    }
                }
            })
        }
    }

    private fun continuePetrichorChat(query: String) {
        viewModelScope.launch {
            val allMemories = repository.getAllMemories()
            val callLogs = if (CallLogScanner.hasPermission(appContext)) CallLogScanner.readRecent(appContext) else emptyList()
            val todayKey = currentDayKey()
            val capturedSignals = repository.getCapturedSignalsSince(System.currentTimeMillis() - 3L * 86_400_000L)
            val brief = PetrichorMemoryContext.buildContextBrief(
                query = query,
                memories = allMemories,
                expenses = expenses.value,
                unreplied = unrepliedMessages.value,
                smsRecords = smsRecords.value,
                gmailMessages = gmailMessages.value,
                placeTasks = placeTasks.value,
                knownPeople = knownPeople.value,
                callLogs = callLogs,
                capturedSignals = capturedSignals,
                dayKey = todayKey
            ) + buildString {
                val terms = query.lowercase().split(Regex("\\W+")).filter { it.length > 2 }.toSet()
                val relevantNodes = knowledgeNodes.value
                    .sortedByDescending { node ->
                        val haystack = (node.name + " " + node.description + " " + node.kind).lowercase()
                        terms.count { haystack.contains(it) } + if (node.kind == "PERSON") 1 else 0
                    }.take(18)
                if (relevantNodes.isNotEmpty()) {
                    appendLine()
                    appendLine("PERSISTENT KNOWLEDGE GRAPH (evidence links; not guaranteed facts):")
                    relevantNodes.forEach { node ->
                        appendLine("- ${node.kind}: ${node.name} — ${node.description.take(180)}")
                        knowledgeEdges.value.filter { it.fromNodeId == node.id || it.toNodeId == node.id }
                            .take(5).forEach { edge ->
                                appendLine("  relation ${edge.relation}; evidence: ${edge.evidence}; confidence: ${edge.confidence}")
                            }
                    }
                }
                val eventMatches = petrichorEvents.value.filter { event ->
                    val haystack = (event.title + " " + event.details).lowercase()
                    terms.any(haystack::contains)
                }.take(8)
                if (eventMatches.isNotEmpty()) {
                    appendLine("EVENT HISTORY (suggestions require user confirmation):")
                    eventMatches.forEach { appendLine("- ${it.status}: ${it.title}; ${it.details.take(160)}") }
                }
                val paymentMatches = recurringPayments.value.take(8)
                if (paymentMatches.isNotEmpty()) {
                    appendLine("RECURRING PAYMENT CANDIDATES (unconfirmed unless marked):")
                    paymentMatches.forEach { appendLine("- ${it.payee}: ₹${it.typicalAmount}, ${it.cadence}, confirmed=${it.isConfirmed}") }
                }
            }

            val llmState = localLlm.status.value
            if (llmState.isLoaded) {
                val assistantId = UUID.randomUUID().toString()
                val sourceTag = "${llmState.activeModelName ?: "Local LLM"} · ${llmState.activeBackendLabel} (On-Device)"
                _petrichorMessages.update {
                    it + PetrichorChatMessage(
                        id = assistantId,
                        isUser = false,
                        text = "",
                        sourceTag = sourceTag,
                        isStreaming = true
                    )
                }
                val prompt = PetrichorMemoryContext.buildPrompt(query, brief)
                localLlm.generateReply(
                    prompt = prompt,
                    onTokenChunk = { partialText ->
                        _petrichorMessages.update { msgs ->
                            msgs.map { m ->
                                if (m.id == assistantId) m.copy(text = partialText, isStreaming = true) else m
                            }
                        }
                    },
                    onCompleted = { result ->
                        result.onSuccess { finalText ->
                            val clean = finalText.ifBlank {
                                PetrichorMemoryContext.answerLocallyWithoutLlm(
                                    query = query,
                                    memories = allMemories,
                                    expenses = expenses.value,
                                    unreplied = unrepliedMessages.value,
                                    smsRecords = smsRecords.value,
                                    gmailMessages = gmailMessages.value,
                                    placeTasks = placeTasks.value,
                                    knownPeople = knownPeople.value,
                                    callLogs = callLogs,
                                    dayKey = todayKey
                                )
                            }
                            _petrichorMessages.update { msgs ->
                                msgs.map { m ->
                                    if (m.id == assistantId) m.copy(text = clean, isStreaming = false) else m
                                }
                            }
                        }.onFailure {
                            val fallback = PetrichorMemoryContext.answerLocallyWithoutLlm(
                                query = query,
                                memories = allMemories,
                                expenses = expenses.value,
                                unreplied = unrepliedMessages.value,
                                smsRecords = smsRecords.value,
                                gmailMessages = gmailMessages.value,
                                placeTasks = placeTasks.value,
                                knownPeople = knownPeople.value,
                                callLogs = callLogs,
                                dayKey = todayKey
                            )
                            _petrichorMessages.update { msgs ->
                                msgs.map { m ->
                                    if (m.id == assistantId) {
                                        m.copy(
                                            text = fallback,
                                            sourceTag = "Instant Local Memory (Fallback)",
                                            isStreaming = false
                                        )
                                    } else m
                                }
                            }
                        }
                    }
                )
            } else {
                val reply = PetrichorMemoryContext.answerLocallyWithoutLlm(
                    query = query,
                    memories = allMemories,
                    expenses = expenses.value,
                    unreplied = unrepliedMessages.value,
                    smsRecords = smsRecords.value,
                    gmailMessages = gmailMessages.value,
                    placeTasks = placeTasks.value,
                    knownPeople = knownPeople.value,
                    callLogs = callLogs,
                    dayKey = todayKey
                )
                _petrichorMessages.update {
                    it + PetrichorChatMessage(
                        isUser = false,
                        text = reply,
                        sourceTag = "Instant Local Memory"
                    )
                }
            }
        }
    }

    fun sendJarvisMessage(rawQuery: String) = sendPetrichorMessage(rawQuery)

    fun stopPetrichorGeneration() {
        localLlm.stopGeneration()
    }

    fun stopJarvisGeneration() = stopPetrichorGeneration()

    fun resetPetrichorChat() {
        localLlm.resetConversation()
        _petrichorMessages.value = listOf(
            PetrichorChatMessage(
                isUser = false,
                text = "Started a fresh local session. Your data stays 100% on this phone — what would you like to check?",
                sourceTag = if (localLlm.status.value.isLoaded) {
                    "${localLlm.status.value.activeModelName} · ${localLlm.status.value.activeBackendLabel}"
                } else {
                    "Instant Local Memory"
                }
            )
        )
    }

    fun resetJarvisChat() = resetPetrichorChat()

    fun downloadLocalModelPreset(preset: LocalModelPreset) {
        localLlm.downloadPreset(preset) { downloadedPath ->
            viewModelScope.launch {
                val gpu = localLlm.status.value.preferGpu
                repository.saveLocalModelConfig(downloadedPath, gpu)
                localLlm.loadModel(downloadedPath, gpu)
                _statusBanner.value = "Downloaded ${preset.name} — loading on device"
            }
        }
    }

    fun cancelLocalModelDownload() {
        localLlm.cancelDownload()
    }

    fun importLocalModelUri(uri: Uri) {
        localLlm.importLocalModelUri(uri) { res ->
            res.onSuccess { path ->
                viewModelScope.launch {
                    val gpu = localLlm.status.value.preferGpu
                    repository.saveLocalModelConfig(path, gpu)
                    localLlm.loadModel(path, gpu)
                    _statusBanner.value = "Imported local model — loading on device"
                }
            }.onFailure { err ->
                _statusBanner.value = err.localizedMessage ?: "Unable to import .litertlm model"
            }
        }
    }

    fun loadLocalModel(modelPath: String) {
        viewModelScope.launch {
            val gpu = localLlm.status.value.preferGpu
            repository.saveLocalModelConfig(modelPath, gpu)
            localLlm.loadModel(modelPath, gpu)
        }
    }

    fun unloadLocalModel() {
        localLlm.unloadModel()
    }

    fun setLocalLlmPreferGpu(preferGpu: Boolean) {
        viewModelScope.launch {
            localLlm.setPreferGpu(preferGpu)
            val activePath = localLlm.status.value.activeModelPath ?: settings.value.selectedLocalModelPath
            repository.saveLocalModelConfig(activePath, preferGpu)
            if (activePath.isNotBlank() && File(activePath).exists() && localLlm.status.value.isLoaded) {
                localLlm.unloadModel()
                delay(150)
                localLlm.loadModel(activePath, preferGpu)
            }
        }
    }

    fun deleteLocalModel(modelPath: String) {
        viewModelScope.launch {
            localLlm.deleteModel(modelPath)
            if (settings.value.selectedLocalModelPath == modelPath) {
                repository.saveLocalModelConfig("", localLlm.status.value.preferGpu)
            }
            _statusBanner.value = "Removed model file from phone storage"
        }
    }

    override fun onCleared() {
        audioPlayer.stop()
        voiceRecorder.cancelRecording()
        localLlm.shutdown()
        super.onCleared()
    }
}
