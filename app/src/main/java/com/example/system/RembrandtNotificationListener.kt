package com.example.system

import android.app.Notification
import android.app.Person
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.example.data.local.CapturedNotificationEntity
import com.example.data.local.NotificationCategory
import com.example.data.local.RembrandtPreferences
import com.example.data.local.RembrandtRepository
import com.example.data.local.currentDayKey
import com.example.domain.EmailCategorizer
import com.example.domain.NotificationParsers
import com.example.domain.ParsedNotification
import com.example.domain.ProactiveMessageDetector
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.lang.ref.WeakReference

class RembrandtNotificationListener : NotificationListenerService() {

    @OptIn(ExperimentalCoroutinesApi::class)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(1))
    private var lastUpiDedupSignature: String = ""
    private var lastUpiDedupTime: Long = 0L

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        _isListenerBound.value = true
        activeInstance = WeakReference(this)
        return START_STICKY
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        activeInstance = WeakReference(this)
        _isListenerBound.value = true
        syncAllActiveNotifications()
    }

    override fun onListenerDisconnected() {
        _isListenerBound.value = false
        if (activeInstance?.get() === this) {
            activeInstance = null
        }
        scope.launch {
            kotlinx.coroutines.delay(1000)
            if (isAccessGranted(applicationContext) && (activeInstance?.get() == null || !_isListenerBound.value)) {
                bounceAndRebind(applicationContext)
            }
        }
        super.onListenerDisconnected()
    }

    fun syncAllActiveNotifications() {
        val snapshot = runCatching { activeNotifications?.toList().orEmpty() }.getOrDefault(emptyList())
        if (snapshot.isEmpty()) return

        val nonSummary = snapshot.filter { (it.notification.flags and Notification.FLAG_GROUP_SUMMARY) == 0 }
        val summaries = snapshot.filter { (it.notification.flags and Notification.FLAG_GROUP_SUMMARY) != 0 }

        scope.launch {
            nonSummary.forEach { sbn ->
                processStatusBarNotification(sbn, currentActiveSnapshot = snapshot, fromActiveSync = true)
            }
            summaries.forEach { sbn ->
                processStatusBarNotification(sbn, currentActiveSnapshot = snapshot, fromActiveSync = true)
            }
        }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        val statusBar = sbn ?: return
        val pkg = statusBar.packageName ?: return
        if (NotificationParsers.isIgnoredPackage(pkg, packageName)) return

        scope.launch {
            val snapshot = runCatching { activeNotifications?.toList().orEmpty() }.getOrDefault(emptyList())
            processStatusBarNotification(statusBar, currentActiveSnapshot = snapshot, fromActiveSync = false)
        }
    }

    private suspend fun processStatusBarNotification(
        statusBar: StatusBarNotification,
        currentActiveSnapshot: List<StatusBarNotification>,
        fromActiveSync: Boolean
    ) {
        val pkg = statusBar.packageName ?: return
        if (NotificationParsers.isIgnoredPackage(pkg, packageName)) return
        val notification = statusBar.notification ?: return
        val extras = notification.extras ?: return
        val notifTime = statusBar.postTime.takeIf { it > 0L } ?: System.currentTimeMillis()
        val isSummary = (notification.flags and Notification.FLAG_GROUP_SUMMARY) != 0

        if (isSummary) {
            val summaryLines = extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)
                ?.mapNotNull { it?.toString()?.trim()?.takeIf { line -> line.isNotBlank() } }
                .orEmpty()
            val parsedLines = NotificationParsers.parseSummaryLines(summaryLines)
            if (parsedLines.isEmpty()) return

            val activeChildTitles = currentActiveSnapshot
                .filter { it.packageName == pkg && (it.notification.flags and Notification.FLAG_GROUP_SUMMARY) == 0 }
                .mapNotNull { it.notification.extras?.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim() }
                .toSet()

            val prefs = RembrandtPreferences(applicationContext).currentSettings()
            parsedLines.forEach { line ->
                val alreadyCovered = activeChildTitles.any { title ->
                    title.contains(line.sender, ignoreCase = true) || line.sender.contains(title, ignoreCase = true)
                }
                if (alreadyCovered) return@forEach

                if (!NotificationParsers.isOtpOrNoise(line.sender, line.message, prefs.filterOtps)) {
                    val parsed = NotificationParsers.parse(
                        packageName = pkg,
                        title = line.sender,
                        body = line.message,
                        monitorWhatsApp = prefs.monitorWhatsApp,
                        monitorGmail = prefs.monitorGmail,
                        monitorMessages = prefs.monitorMessages,
                        monitorUpi = prefs.monitorUpi
                    ) ?: return@forEach
                    if (fromActiveSync && parsed.category == NotificationCategory.GENERAL) return@forEach
                    persistAndEvaluate(
                        statusBar = statusBar,
                        notifKey = "${statusBar.key.orEmpty()}::summary::${line.sender}",
                        pkg = pkg,
                        extras = extras,
                        parsed = parsed,
                        notifTime = notifTime,
                        prefs = prefs,
                        fromActiveSync = fromActiveSync
                    )
                }
            }
            return
        }

        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val conversationTitle = extras.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE)?.toString().orEmpty()
        val isGroupConversation = extras.getBoolean(Notification.EXTRA_IS_GROUP_CONVERSATION, false)
        val styleEntries = extractMessagingStyleEntries(notification, extras)
        val styleSenders = styleEntries.mapNotNull { it.first.takeIf { s -> s.isNotBlank() } }

        val bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()?.trim()
        val baseText = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim().orEmpty()
        val textLines = extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)
            ?.mapNotNull { it?.toString()?.trim()?.takeIf { s -> s.isNotBlank() } }
            .orEmpty()

        val text = when {
            styleEntries.isNotEmpty() -> {
                val (sender, message) = styleEntries.last()
                if (sender.isNotBlank()) "$sender: $message" else message
            }
            !bigText.isNullOrBlank() -> bigText
            textLines.isNotEmpty() && (baseText.isBlank() || summaryCountRegex.matches(baseText)) -> {
                textLines.takeLast(4).joinToString("\n")
            }
            else -> baseText
        }

        if (title.isBlank() && text.isBlank() && conversationTitle.isBlank()) return

        val prefs = RembrandtPreferences(applicationContext).currentSettings()
        if (NotificationParsers.isOtpOrNoise(title, text, prefs.filterOtps)) return

        val parsed = NotificationParsers.parse(
            packageName = pkg,
            title = title,
            body = text,
            monitorWhatsApp = prefs.monitorWhatsApp,
            monitorGmail = prefs.monitorGmail,
            monitorMessages = prefs.monitorMessages,
            monitorUpi = prefs.monitorUpi,
            conversationTitle = conversationTitle,
            isGroupConversation = isGroupConversation,
            styleSenders = styleSenders
        ) ?: return

        if (fromActiveSync && parsed.category == NotificationCategory.GENERAL) return

        persistAndEvaluate(
            statusBar = statusBar,
            notifKey = if (styleEntries.isNotEmpty()) {
                "${statusBar.key.orEmpty()}::message::${text.hashCode()}"
            } else statusBar.key.orEmpty(),
            pkg = pkg,
            extras = extras,
            parsed = parsed,
            notifTime = notifTime,
            prefs = prefs,
            fromActiveSync = fromActiveSync
        )
    }

    private suspend fun persistAndEvaluate(
        statusBar: StatusBarNotification,
        notifKey: String,
        pkg: String,
        extras: Bundle,
        parsed: ParsedNotification,
        notifTime: Long,
        prefs: com.example.data.local.RembrandtSettings,
        fromActiveSync: Boolean
    ) {
        val repo = RembrandtRepository(applicationContext)
        val existing = if (notifKey.isNotBlank()) repo.getLatestActiveByKey(notifKey) else null
        var isNewOrUpdated = true

        val entity = if (existing != null) {
            val sameContent = existing.contentText == parsed.contentText &&
                existing.senderOrTitle == parsed.senderOrTitle
            if (sameContent) {
                if (parsed.category == NotificationCategory.UPI && notifTime - existing.timestamp > 60_000L) {
                    val newEntity = CapturedNotificationEntity(
                        notificationKey = notifKey,
                        packageName = pkg,
                        appLabel = parsed.appLabel,
                        category = parsed.category.name,
                        senderOrTitle = parsed.senderOrTitle,
                        contentText = parsed.contentText,
                        amount = parsed.amount,
                        merchantOrPayee = parsed.merchantOrPayee,
                        dayKey = currentDayKey(notifTime),
                        timestamp = notifTime
                    )
                    repo.insertCapturedNotification(newEntity)
                    newEntity
                } else {
                    isNewOrUpdated = false
                    existing
                }
            } else if (parsed.category == NotificationCategory.MESSAGE || parsed.category == NotificationCategory.EMAIL) {
                repo.updateActiveNotificationContent(
                    id = existing.id,
                    senderOrTitle = parsed.senderOrTitle,
                    contentText = parsed.contentText,
                    timestamp = notifTime,
                    dayKey = currentDayKey(notifTime)
                )
                existing.copy(
                    senderOrTitle = parsed.senderOrTitle,
                    contentText = parsed.contentText,
                    timestamp = notifTime,
                    dayKey = currentDayKey(notifTime),
                    wasSwipedAway = false,
                    reminderTriggered = false
                )
            } else {
                val newEntity = CapturedNotificationEntity(
                    notificationKey = notifKey,
                    packageName = pkg,
                    appLabel = parsed.appLabel,
                    category = parsed.category.name,
                    senderOrTitle = parsed.senderOrTitle,
                    contentText = parsed.contentText,
                    amount = parsed.amount,
                    merchantOrPayee = parsed.merchantOrPayee,
                    dayKey = currentDayKey(notifTime),
                    timestamp = notifTime
                )
                repo.insertCapturedNotification(newEntity)
                newEntity
            }
        } else {
            val newEntity = CapturedNotificationEntity(
                notificationKey = notifKey,
                packageName = pkg,
                appLabel = parsed.appLabel,
                category = parsed.category.name,
                senderOrTitle = parsed.senderOrTitle,
                contentText = parsed.contentText,
                amount = parsed.amount,
                merchantOrPayee = parsed.merchantOrPayee,
                dayKey = currentDayKey(notifTime),
                timestamp = notifTime
            )
            repo.insertCapturedNotification(newEntity)
            newEntity
        }

        if (isNewOrUpdated && parsed.category == NotificationCategory.EMAIL) {
            val subject = extras.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString()
                ?.takeIf { it.isNotBlank() }
                ?: parsed.contentText.lineSequence().firstOrNull().orEmpty()
            val categorizedEmail = EmailCategorizer.classify(
                id = "notif_${statusBar.id}_${notifTime}",
                rawFrom = parsed.senderOrTitle,
                subject = subject,
                snippet = parsed.contentText,
                timestamp = notifTime,
                sourceType = "NOTIFICATION"
            )
            repo.saveGmailMessage(categorizedEmail)
        }

        // Proactive meeting/deadline suggestions: analyze only fresh notification events,
        // never active-notification replay. The user explicitly chooses whether to save or remind.
        if (!fromActiveSync &&
            (parsed.category == NotificationCategory.MESSAGE || parsed.category == NotificationCategory.EMAIL)
        ) {
            val candidate = ProactiveMessageDetector.detect(parsed.contentText)
            if (candidate != null) {
                val dedupe = applicationContext.getSharedPreferences("proactive_message_prompts", Context.MODE_PRIVATE)
                val signature = "${pkg}:${parsed.senderOrTitle}:${parsed.contentText.hashCode()}"
                val previous = dedupe.getLong(signature, 0L)
                if (notifTime - previous > 30 * 60_000L) {
                    dedupe.edit().putLong(signature, notifTime).apply()
                    AlertDispatcher.triggerProactiveMessagePrompt(
                        context = applicationContext,
                        refId = entity.id,
                        appLabel = parsed.appLabel,
                        sender = parsed.senderOrTitle,
                        messageText = candidate.messageText,
                        reminderAtMillis = candidate.reminderAtMillis
                    )
                }
            }
        }

        // 1. Immediate UPI payment split & bill photo prompt
        if (isNewOrUpdated && !fromActiveSync && parsed.category == NotificationCategory.UPI && parsed.amount != null) {
            val signature = "${parsed.amount}:${parsed.merchantOrPayee}"
            if (signature != lastUpiDedupSignature || notifTime - lastUpiDedupTime > 15_000L) {
                lastUpiDedupSignature = signature
                lastUpiDedupTime = notifTime
                AlertDispatcher.triggerUpiAlert(
                    context = applicationContext,
                    notifId = entity.id,
                    amount = parsed.amount,
                    merchant = parsed.merchantOrPayee ?: parsed.senderOrTitle,
                    upiApp = parsed.appLabel,
                    mode = prefs.upiPromptMode
                )
            }
            return
        }

        // 2. Contact & Group Watchdog for WhatsApp, Gmail, Messages, Telegram
        if ((isNewOrUpdated || !entity.reminderTriggered) &&
            (parsed.category == NotificationCategory.MESSAGE || parsed.category == NotificationCategory.EMAIL)
        ) {
            val rules = repo.getEnabledWatchRules()
            val knownPeople = repo.getAllPeople()
            val matchedRule = rules.firstOrNull { rule ->
                NotificationParsers.matchesWatchRule(
                    rule = rule,
                    packageName = pkg,
                    senderOrTitle = parsed.senderOrTitle,
                    contentText = parsed.contentText,
                    knownPeople = knownPeople,
                    groupName = parsed.groupName,
                    extraSenders = parsed.memberSenders
                )
            }
            if (matchedRule != null) {
                val elapsedMins = ((System.currentTimeMillis() - notifTime) / 60_000L)
                    .toInt()
                    .coerceAtLeast(0)
                val remainingDelay = (matchedRule.delayMinutes - elapsedMins).coerceAtLeast(1)
                MissedReplyReceiver.schedule(
                    context = applicationContext,
                    notificationId = entity.id,
                    delayMinutes = remainingDelay,
                    ruleMode = matchedRule.deliveryMode
                )
            }
        }
    }

    private fun extractMessagingStyleEntries(notification: Notification, extras: Bundle): List<Pair<String, String>> {
        return runCatching {
            val messagingStyle = NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(notification)
            if (messagingStyle != null && messagingStyle.messages.isNotEmpty()) {
                val list = messagingStyle.messages.mapNotNull { msg ->
                    val text = msg.text?.toString()?.trim().orEmpty()
                    if (text.isBlank()) return@mapNotNull null
                    val senderName = msg.person?.name?.toString()?.trim()
                        ?: msg.person?.key?.trim().orEmpty()
                    senderName to text
                }
                if (list.isNotEmpty()) return@runCatching list
            }

            val list = mutableListOf<Pair<String, String>>()
            val rawBundles: List<Bundle> = runCatching {
                val arrayList = extras.getParcelableArrayList<Bundle>(Notification.EXTRA_MESSAGES)
                if (arrayList != null) return@runCatching arrayList
                @Suppress("DEPRECATION")
                val array = extras.getParcelableArray(Notification.EXTRA_MESSAGES)
                array?.mapNotNull { it as? Bundle }.orEmpty()
            }.getOrDefault(emptyList())

            rawBundles.forEach { msgBundle ->
                val text = msgBundle.getCharSequence("text")?.toString()?.trim().orEmpty()
                if (text.isNotBlank()) {
                    val senderName = runCatching {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                            @Suppress("DEPRECATION")
                            val person = msgBundle.getParcelable("sender_person", Person::class.java)
                            person?.name?.toString()?.trim()
                                ?: msgBundle.getCharSequence("sender")?.toString()?.trim().orEmpty()
                        } else {
                            msgBundle.getCharSequence("sender")?.toString()?.trim().orEmpty()
                        }
                    }.getOrDefault("")
                    list.add(senderName to text)
                }
            }
            list
        }.getOrDefault(emptyList())
    }

    override fun onNotificationRemoved(
        sbn: StatusBarNotification?,
        rankingMap: RankingMap?,
        reason: Int
    ) {
        val key = sbn?.key ?: return
        scope.launch {
            val repo = RembrandtRepository(applicationContext)
            // REASON_CANCEL (1) / REASON_CANCEL_ALL (2) = user swiped notification away; message may still be unread!
            // Keep isReplied = false and leave the missed-reply alarm active, only flagging wasSwipedAway = true.
            // REASON_APP_CANCEL (8) / REASON_APP_CANCEL_ALL (9) = source app cleared it because chat was opened/replied.
            if (reason == REASON_CANCEL || reason == REASON_CANCEL_ALL) {
                repo.markNotificationSwipedAwayByKey(key)
            } else if (reason == REASON_APP_CANCEL || reason == REASON_APP_CANCEL_ALL) {
                // Brief pause to guard against WhatsApp/OEM transient cancel-and-repost on incoming group updates
                kotlinx.coroutines.delay(600)
                val stillPresentInShade = runCatching {
                    activeNotifications?.any {
                        it.key == key && (it.notification.flags and Notification.FLAG_GROUP_SUMMARY) == 0
                    } == true
                }.getOrDefault(false)
                if (!stillPresentInShade) {
                    repo.markNotificationRepliedByKey(key)
                }
            }
        }
    }

    override fun onDestroy() {
        _isListenerBound.value = false
        if (activeInstance?.get() === this) {
            activeInstance = null
        }
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        private val summaryCountRegex = Regex("""^\d+\s+new\s+messages?$""", RegexOption.IGNORE_CASE)

        private val _isListenerBound = MutableStateFlow(false)
        val isListenerBound: StateFlow<Boolean> = _isListenerBound.asStateFlow()

        @Volatile
        private var activeInstance: WeakReference<RembrandtNotificationListener>? = null

        fun isAccessGranted(context: Context): Boolean {
            val compatGranted = NotificationManagerCompat.getEnabledListenerPackages(context)
                .contains(context.packageName)
            if (compatGranted) return true

            val enabledListeners = Settings.Secure.getString(
                context.contentResolver,
                "enabled_notification_listeners"
            ).orEmpty()
            val expectedComponent = ComponentName(context, RembrandtNotificationListener::class.java)
                .flattenToString()
            return enabledListeners.contains(expectedComponent) ||
                enabledListeners.contains(RembrandtNotificationListener::class.java.simpleName)
        }

        fun hasActiveInstance(): Boolean = activeInstance?.get() != null

        fun bounceAndRebind(context: Context): Boolean {
            if (!isAccessGranted(context)) return false
            val pm = context.packageManager
            val componentName = ComponentName(context, RembrandtNotificationListener::class.java)
            return runCatching {
                // Programmatic simulation of toggling Notification Access OFF and ON in Settings.
                // This resets the dead NMS binder token in system server and reconnects immediately.
                pm.setComponentEnabledSetting(
                    componentName,
                    PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                    PackageManager.DONT_KILL_APP
                )
                pm.setComponentEnabledSetting(
                    componentName,
                    PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                    PackageManager.DONT_KILL_APP
                )
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                    requestRebind(componentName)
                }
                true
            }.getOrDefault(false)
        }

        fun requestRebindService(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && isAccessGranted(context)) {
                runCatching {
                    requestRebind(ComponentName(context, RembrandtNotificationListener::class.java))
                }
            }
            if (isAccessGranted(context) && (activeInstance?.get() == null || !_isListenerBound.value)) {
                bounceAndRebind(context)
            }
        }

        fun syncActiveNotificationsNow(context: Context? = null): Boolean {
            val instance = activeInstance?.get()
            if (instance == null) {
                if (context != null) {
                    requestRebindService(context)
                }
                return false
            }
            instance.syncAllActiveNotifications()
            return true
        }
    }
}
