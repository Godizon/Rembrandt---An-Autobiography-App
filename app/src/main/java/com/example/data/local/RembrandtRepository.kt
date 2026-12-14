package com.example.data.local

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import com.example.domain.LocalJournalSummarizer
import com.example.domain.PetrichorIntelligence
import com.example.domain.RecurringPaymentDetector
import java.util.UUID

class RembrandtRepository(
    private val db: RembrandtDatabase,
    private val prefs: RembrandtPreferences
) {
    constructor(context: Context) : this(
        RembrandtDatabase.getInstance(context.applicationContext),
        RembrandtPreferences(context.applicationContext)
    )

    fun observeKnowledgeNodes(): Flow<List<KnowledgeNodeEntity>> = db.knowledgeGraphDao().observeNodes()
    fun observeKnowledgeEdges(): Flow<List<KnowledgeEdgeEntity>> = db.knowledgeGraphDao().observeEdges()
    fun observePetrichorEvents(): Flow<List<PetrichorEventEntity>> = db.petrichorEventDao().observeEvents()
    fun observeRecurringPayments(): Flow<List<RecurringPaymentEntity>> = db.recurringPaymentDao().observeAll()
    fun observeSmartInbox(): Flow<List<MessageInsightEntity>> = db.messageInsightDao().observeAll()
    fun observeSmartInboxCategory(category: SmartInboxCategory): Flow<List<MessageInsightEntity>> = db.messageInsightDao().observeByCategory(category.name)

    suspend fun savePetrichorEvent(event: PetrichorEventEntity) = withContext(Dispatchers.IO) {
        db.petrichorEventDao().upsert(event)
    }

    suspend fun updatePetrichorEventStatus(id: String, status: String) = withContext(Dispatchers.IO) {
        db.petrichorEventDao().updateStatus(id, status)
    }

    suspend fun confirmRecurringPayment(id: String, confirmed: Boolean) = withContext(Dispatchers.IO) {
        db.recurringPaymentDao().setConfirmed(id, confirmed)
    }

    suspend fun refreshRecurringPayments() = withContext(Dispatchers.IO) {
        RecurringPaymentDetector.detect(db.smsDao().getAllSms()).forEach { detected ->
            val existing = db.recurringPaymentDao().findByPayee(detected.normalizedPayee)
            db.recurringPaymentDao().upsert(
                detected.copy(
                    id = existing?.id ?: detected.id,
                    isConfirmed = existing?.isConfirmed ?: false
                )
            )
        }
    }

    suspend fun refreshPetrichorInsights() = withContext(Dispatchers.IO) {
        val since = System.currentTimeMillis() - 180L * 86_400_000L
        val notifications = db.notificationDao().getRecentNotifications(since)
        notifications.forEach { signal ->
            if (signal.category == NotificationCategory.MESSAGE.name || signal.category == NotificationCategory.EMAIL.name) {
                db.messageInsightDao().upsert(com.example.domain.SmartInboxAnalyzer.analyze(signal))
            }
            val candidate = com.example.domain.ProactiveMessageDetector.detect(signal.contentText, signal.timestamp)
                ?: return@forEach
            val existing = db.petrichorEventDao().findBySourceId(signal.id)
            if (existing == null) {
                db.petrichorEventDao().upsert(
                    PetrichorEventEntity(
                        title = candidate.eventTitle,
                        details = candidate.messageText,
                        startAt = candidate.reminderAtMillis,
                        sourceApp = signal.appLabel,
                        sourceId = signal.id,
                        status = "SUGGESTED",
                        confidence = 0.55f
                    )
                )
            }
        }

    }

    suspend fun rebuildKnowledgeGraph() = withContext(Dispatchers.IO) {
        val graph = db.knowledgeGraphDao()
        val people = db.knownPersonDao().getAllPeople()
        val memories = db.memoryDao().getAllMemories()
        val places = db.placeTaskDao().getAllPlaceTasks()
        val signals = db.notificationDao().getCapturedSignalsSince(System.currentTimeMillis() - 90L * 86_400_000L)
        people.forEach { person ->
            val nodeId = "person:" + person.displayName.trim().lowercase()
            graph.upsertNode(KnowledgeNodeEntity(id = nodeId, kind = "PERSON", name = person.displayName, normalizedName = person.displayName.trim().lowercase(), description = person.relationshipOrNote, sourceId = person.id))
        }
        places.forEach { place ->
            val nodeId = "place:" + place.placeName.trim().lowercase()
            graph.upsertNode(KnowledgeNodeEntity(id = nodeId, kind = "PLACE", name = place.placeName, normalizedName = place.placeName.trim().lowercase(), description = place.title, sourceId = place.id))
        }
        memories.forEach { memory ->
            val nodeId = "memory:" + memory.id
            graph.upsertNode(KnowledgeNodeEntity(id = nodeId, kind = "MEMORY", name = memory.title.ifBlank { "Memory" }, normalizedName = "memory:" + memory.id, description = memory.body.take(500), sourceId = memory.id))
            people.filter { person ->
                val text = (memory.title + " " + memory.body).lowercase()
                (listOf(person.displayName) + person.nicknameList()).any { it.isNotBlank() && text.contains(it.lowercase()) }
            }.forEach { person ->
                graph.upsertEdge(KnowledgeEdgeEntity(id = "person:${person.displayName.lowercase()}|memory:${memory.id}", fromNodeId = "person:" + person.displayName.trim().lowercase(), toNodeId = nodeId, relation = "MENTIONED_IN", evidence = "Name match in saved memory", confidence = 0.75f))
            }
            places.filter { it.placeName.isNotBlank() && (memory.placeName.equals(it.placeName, true) || memory.body.contains(it.placeName, true)) }.forEach { place ->
                graph.upsertEdge(KnowledgeEdgeEntity(id = "place:${place.placeName.lowercase()}|memory:${memory.id}", fromNodeId = "place:" + place.placeName.trim().lowercase(), toNodeId = nodeId, relation = "ASSOCIATED_WITH", evidence = "Place match in saved memory", confidence = 0.8f))
            }
        }
        db.gmailDao().getAllMessages()
            .filter { it.genre == EmailGenre.WORK_ACTION.name && it.subject.isNotBlank() }
            .forEach { email ->
                val projectName = email.subject.trim()
                val projectId = "project:" + projectName.lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-')
                graph.upsertNode(
                    KnowledgeNodeEntity(
                        id = projectId,
                        kind = "PROJECT",
                        name = projectName,
                        normalizedName = projectId,
                        description = email.snippet.take(500),
                        sourceId = email.id,
                        confidence = 0.7f
                    )
                )
                people.filter { person ->
                    person.displayName.isNotBlank() &&
                        (email.senderName.contains(person.displayName, true) ||
                            email.bodyText.contains(person.displayName, true) ||
                            person.nicknameList().any { it.isNotBlank() && email.bodyText.contains(it, true) })
                }.forEach { person ->
                    graph.upsertEdge(
                        KnowledgeEdgeEntity(
                            id = "person-project:${person.id}:$projectId",
                            fromNodeId = "person:" + person.displayName.trim().lowercase(),
                            toNodeId = projectId,
                            relation = "CONTRIBUTES_TO",
                            evidence = "Matched work email sender or body",
                            confidence = 0.7f
                        )
                    )
                }
            }
        signals.forEach { signal ->
            val signalId = "signal:" + signal.id
            graph.upsertNode(KnowledgeNodeEntity(id = signalId, kind = "CONVERSATION", name = signal.senderOrTitle.ifBlank { signal.appLabel }, normalizedName = signalId, description = signal.contentText.take(500), sourceId = signal.id))
            val searchable = (signal.senderOrTitle + " " + signal.contentText).lowercase()
            people.filter { person ->
                person.displayName.isNotBlank() && (signal.senderOrTitle.contains(person.displayName, true) || searchable.contains(person.displayName.lowercase()) || person.nicknameList().any { it.isNotBlank() && searchable.contains(it.lowercase()) })
            }.forEach { person ->
                graph.upsertEdge(KnowledgeEdgeEntity(id = "person:" + person.id + "|signal:" + signal.id, fromNodeId = "person:" + person.displayName.trim().lowercase(), toNodeId = signalId, relation = "PARTICIPATED_IN", evidence = "Sender or message text matched known person", confidence = 0.75f))
            }
        }
        db.petrichorEventDao().getAllEvents().forEach { event ->
            val eventNode = "event:" + event.id
            graph.upsertNode(KnowledgeNodeEntity(id = eventNode, kind = "EVENT", name = event.title, normalizedName = eventNode, description = event.details.take(500), sourceId = event.sourceId, confidence = event.confidence))
            people.filter { person -> person.displayName.isNotBlank() && (event.title + " " + event.details).contains(person.displayName, ignoreCase = true) }.forEach { person ->
                graph.upsertEdge(KnowledgeEdgeEntity(id = "person-event:" + person.id + ":" + event.id, fromNodeId = "person:" + person.displayName.trim().lowercase(), toNodeId = eventNode, relation = "MENTIONED_IN_EVENT", evidence = "Name match in event source text", confidence = 0.7f))
            }
        }
        db.recurringPaymentDao().getAll().forEach { payment ->
            val paymentNode = "payment:" + payment.id
            graph.upsertNode(KnowledgeNodeEntity(id = paymentNode, kind = "RECURRING_PAYMENT", name = payment.payee, normalizedName = paymentNode, description = payment.cadence + " · ₹" + payment.typicalAmount + " · " + payment.occurrenceCount + " transaction matches", sourceId = payment.id, confidence = payment.confidence))
        }
        db.messageInsightDao().getOpenCommitments().forEach { insight ->
            val commitmentId = "commitment:" + insight.id
            graph.upsertNode(
                KnowledgeNodeEntity(
                    id = commitmentId,
                    kind = "COMMITMENT",
                    name = insight.commitmentText ?: "Follow-up with ${insight.sender}",
                    normalizedName = commitmentId,
                    description = "${insight.appLabel} · ${insight.sender} · ${insight.status}",
                    sourceId = insight.sourceNotificationId,
                    confidence = insight.confidence
                )
            )
            val person = people.firstOrNull { p ->
                p.displayName.equals(insight.sender, true) ||
                    p.nicknameList().any { it.equals(insight.sender, true) }
            }
            if (person != null) {
                graph.upsertEdge(
                    KnowledgeEdgeEntity(
                        id = "person-commitment:${person.id}:${insight.id}",
                        fromNodeId = "person:" + person.displayName.trim().lowercase(),
                        toNodeId = commitmentId,
                        relation = "OWES_FOLLOW_UP",
                        evidence = insight.commitmentText.orEmpty(),
                        confidence = insight.confidence
                    )
                )
            }
        }
    }
    val settingsFlow: Flow<RembrandtSettings> = prefs.settingsFlow

    fun observeMemoriesForDay(dayKey: String): Flow<List<MemoryEntryEntity>> =
        db.memoryDao().observeMemoriesForDay(dayKey)

    fun observeActiveDays(): Flow<List<String>> =
        db.memoryDao().observeActiveDays()

    fun searchMemories(query: String): Flow<List<MemoryEntryEntity>> =
        db.memoryDao().searchMemories(query)

    fun observeDigestForDay(dayKey: String): Flow<DailyDigestEntity?> =
        db.digestDao().observeDigestForDay(dayKey)

    fun observeNotificationsForDay(dayKey: String): Flow<List<CapturedNotificationEntity>> =
        db.notificationDao().observeNotificationsForDay(dayKey)

    fun observeUnrepliedMessages(): Flow<List<CapturedNotificationEntity>> =
        db.notificationDao().observeUnrepliedMessages()

    fun observeAllRules(): Flow<List<ContactWatchRuleEntity>> =
        db.contactWatchRuleDao().observeAllRules()

    fun observeAllExpenses(): Flow<List<ExpenseSplitEntity>> =
        db.expenseSplitDao().observeAllExpenses()

    fun observeAllPlaceTasks(): Flow<List<PlaceTaskEntity>> =
        db.placeTaskDao().observeAllPlaceTasks()

    fun observeAllSms(): Flow<List<SmsRecordEntity>> =
        db.smsDao().observeAllSms()

    fun observeAllGmailMessages(): Flow<List<GmailMessageEntity>> =
        db.gmailDao().observeAllMessages()

    suspend fun saveScannedSms(records: List<SmsRecordEntity>) = withContext(Dispatchers.IO) {
        if (records.isNotEmpty()) {
            // Preserve user-marked promo/spam categories & imported flags across rescans
            db.smsDao().insertAllIgnoreExisting(records)
            refreshRecurringPaymentCandidates()
        }
    }

    suspend fun refreshRecurringPaymentCandidates() = withContext(Dispatchers.IO) {
        val candidates = PetrichorIntelligence.recurringCandidates(db.smsDao().getAllSms())
        candidates.forEach { candidate ->
            db.recurringPaymentDao().upsert(
                RecurringPaymentEntity(
                    id = "recurring:${candidate.normalizedPayee}",
                    payee = candidate.payee,
                    normalizedPayee = candidate.normalizedPayee,
                    typicalAmount = candidate.amount,
                    cadence = candidate.cadence,
                    occurrenceCount = candidate.count,
                    lastPaidAt = candidate.lastPaidAt,
                    nextExpectedAt = candidate.nextExpectedAt,
                    confidence = candidate.confidence,
                    isConfirmed = false
                )
            )
        }
    }

    data class WeeklyFinancialReport(
        val from: Long,
        val until: Long,
        val totalDebits: Double,
        val totalCredits: Double,
        val byPayee: List<Pair<String, Double>>,
        val transactionCount: Int
    )

    suspend fun buildWeeklyFinancialReport(now: Long = System.currentTimeMillis()): WeeklyFinancialReport =
        withContext(Dispatchers.IO) {
            val from = now - 7L * 86_400_000L
            val rows = db.smsDao().getAllSms().filter { it.timestamp in from..now && it.category == SmsCategory.TRANSACTION.name }
            val debits = rows.filter { it.direction == TransactionDirection.DEBIT.name }
            val credits = rows.filter { it.direction == TransactionDirection.CREDIT.name }
            WeeklyFinancialReport(
                from = from,
                until = now,
                totalDebits = debits.sumOf { it.amount ?: 0.0 },
                totalCredits = credits.sumOf { it.amount ?: 0.0 },
                byPayee = debits.groupBy { it.merchant?.ifBlank { null } ?: "Uncategorised" }
                    .mapValues { (_, items) -> items.sumOf { it.amount ?: 0.0 } }
                    .toList().sortedByDescending { it.second }.take(10),
                transactionCount = rows.size
            )
        }

    suspend fun markSmsImported(id: String) = withContext(Dispatchers.IO) {
        db.smsDao().markImported(id)
    }

    suspend fun updateSmsCategory(
        id: String,
        category: SmsCategory,
        userMarked: Boolean = true
    ) = withContext(Dispatchers.IO) {
        db.smsDao().updateCategory(id, category.name, userMarked)
    }

    suspend fun saveGmailMessages(messages: List<GmailMessageEntity>) = withContext(Dispatchers.IO) {
        if (messages.isEmpty()) return@withContext
        val existingById = db.gmailDao().getAllMessages().associateBy { it.id }
        val merged = messages.map { incoming ->
            val old = existingById[incoming.id]
            if (old != null && old.userMarkedCategory) {
                incoming.copy(
                    genre = old.genre,
                    priorityLabel = old.priorityLabel,
                    userMarkedCategory = true
                )
            } else {
                incoming
            }
        }
        db.gmailDao().upsertAll(merged)
    }

    suspend fun saveGmailMessage(message: GmailMessageEntity) = withContext(Dispatchers.IO) {
        db.gmailDao().upsertMessage(message)
    }

    suspend fun getExistingApiGmailIds(): Set<String> = withContext(Dispatchers.IO) {
        db.gmailDao().getAllMessages()
            .filter { it.sourceType == "API" && it.bodyText.isNotBlank() }
            .map { it.id }
            .toSet()
    }

    suspend fun updateGmailGenre(
        id: String,
        genre: EmailGenre,
        userMarked: Boolean = true
    ) = withContext(Dispatchers.IO) {
        val priority = when (genre) {
            EmailGenre.SPAM -> "Spam"
            EmailGenre.PROMOTIONS -> "Promo"
            EmailGenre.FINANCE_BILLS -> "Receipt / Statement"
            EmailGenre.WORK_ACTION -> "Actionable"
            EmailGenre.TRAVEL_BOOKINGS -> "Itinerary"
            EmailGenre.SHOPPING_ORDERS -> "Order Update"
            EmailGenre.NEWSLETTERS -> "Digest"
            EmailGenre.SOCIAL_UPDATES -> "FYI"
        }
        db.gmailDao().updateGenre(id, genre.name, priority, userMarked)
    }

    fun observeAllPeople(): Flow<List<KnownPersonEntity>> =
        db.knownPersonDao().observeAllPeople()

    suspend fun getAllPeople(): List<KnownPersonEntity> = withContext(Dispatchers.IO) {
        db.knownPersonDao().getAllPeople()
    }

    suspend fun confirmContactAsKnownPerson(
        displayName: String,
        lookupKey: String,
        phoneOrHandle: String,
        aliasUsed: String? = null
    ): KnownPersonEntity = withContext(Dispatchers.IO) {
        val dao = db.knownPersonDao()
        val existing = dao.findByLookupKey(lookupKey) ?: dao.findByDisplayName(displayName)
        val mergedNicknames = buildList {
            if (existing != null) addAll(existing.nicknameList())
            if (!aliasUsed.isNullOrBlank() && !aliasUsed.equals(displayName, ignoreCase = true)) {
                add(aliasUsed.trim())
            }
        }
        val person = (existing ?: KnownPersonEntity(
            displayName = displayName,
            phoneOrHandle = phoneOrHandle,
            contactLookupKey = lookupKey
        )).copy(
            displayName = displayName,
            phoneOrHandle = phoneOrHandle.ifBlank { existing?.phoneOrHandle.orEmpty() },
            contactLookupKey = lookupKey,
            nicknamesJson = KnownPersonEntity.stringListToJson(mergedNicknames)
        )
        dao.upsertPerson(person)
        person
    }

    suspend fun linkNicknameToKnownPerson(
        nickname: String,
        targetPerson: KnownPersonEntity
    ): KnownPersonEntity = withContext(Dispatchers.IO) {
        val updatedNicknames = targetPerson.nicknameList() + nickname.trim()
        val updated = targetPerson.copy(
            nicknamesJson = KnownPersonEntity.stringListToJson(updatedNicknames)
        )
        db.knownPersonDao().upsertPerson(updated)
        updated
    }

    suspend fun saveUnknownPerson(
        name: String,
        relationshipOrNote: String,
        phoneOrHandle: String = ""
    ): KnownPersonEntity = withContext(Dispatchers.IO) {
        val cleanName = name.trim()
        val existing = db.knownPersonDao().findByDisplayName(cleanName)
        val person = (existing ?: KnownPersonEntity(
            displayName = cleanName
        )).copy(
            relationshipOrNote = relationshipOrNote.trim(),
            phoneOrHandle = phoneOrHandle.trim()
        )
        db.knownPersonDao().upsertPerson(person)
        person
    }

    suspend fun deleteKnownPerson(id: String) = withContext(Dispatchers.IO) {
        db.knownPersonDao().deletePerson(id)
    }

    suspend fun saveMemory(entry: MemoryEntryEntity) = withContext(Dispatchers.IO) {
        db.memoryDao().insertMemory(entry)
    }

    suspend fun getAllMemories(): List<MemoryEntryEntity> = withContext(Dispatchers.IO) {
        db.memoryDao().getAllMemories()
    }

    suspend fun deleteMemory(id: String) = withContext(Dispatchers.IO) {
        db.memoryDao().deleteMemoryById(id)
    }

    suspend fun updateMessageInsightStatus(id: String, status: String) = withContext(Dispatchers.IO) {
        db.messageInsightDao().updateStatus(id, status)
    }

    suspend fun getOpenCommitments(): List<MessageInsightEntity> = withContext(Dispatchers.IO) {
        db.messageInsightDao().getOpenCommitments()
    }

    suspend fun getUpcomingPetrichorEvents(from: Long, until: Long): List<PetrichorEventEntity> =
        withContext(Dispatchers.IO) { db.petrichorEventDao().getEventsBetween(from, until) }

    suspend fun getRecurringPaymentCandidates(): List<RecurringPaymentEntity> =
        withContext(Dispatchers.IO) { db.recurringPaymentDao().getAll() }

    suspend fun insertCapturedNotification(notification: CapturedNotificationEntity) =
        withContext(Dispatchers.IO) {
            db.notificationDao().insertNotification(notification)
            if (notification.category == NotificationCategory.MESSAGE.name || notification.category == NotificationCategory.EMAIL.name) {
                db.messageInsightDao().upsert(com.example.domain.SmartInboxAnalyzer.analyze(notification))
            }
            val candidate = PetrichorIntelligence.eventCandidate(notification)
            if (candidate != null) {
                val eventId = "signal-event:${notification.id}"
                db.petrichorEventDao().upsert(
                    PetrichorEventEntity(
                        id = eventId,
                        title = candidate.title,
                        details = candidate.details,
                        startAt = candidate.startAt,
                        sourceApp = notification.appLabel,
                        sourceId = notification.id,
                        status = "SUGGESTED",
                        confidence = candidate.confidence
                    )
                )
                db.knowledgeGraphDao().upsertNode(
                    KnowledgeNodeEntity(
                        id = "event:$eventId", kind = "EVENT", name = candidate.title,
                        normalizedName = "event:$eventId", description = candidate.details.take(500),
                        sourceId = eventId, confidence = candidate.confidence
                    )
                )
            }
        }

    suspend fun getLatestActiveByKey(notifKey: String): CapturedNotificationEntity? =
        withContext(Dispatchers.IO) {
            db.notificationDao().getLatestActiveByKey(notifKey)
        }

    suspend fun updateActiveNotificationContent(
        id: String,
        senderOrTitle: String,
        contentText: String,
        timestamp: Long,
        dayKey: String
    ) = withContext(Dispatchers.IO) {
        db.notificationDao().updateActiveNotificationContent(
            id = id,
            senderOrTitle = senderOrTitle,
            contentText = contentText,
            timestamp = timestamp,
            dayKey = dayKey
        )
        db.notificationDao().getNotificationById(id)?.let { updated ->
            if (updated.category == NotificationCategory.MESSAGE.name || updated.category == NotificationCategory.EMAIL.name) {
                db.messageInsightDao().upsert(com.example.domain.SmartInboxAnalyzer.analyze(updated))
            }
        }
    }

    suspend fun getCapturedSignalsSince(sinceMillis: Long): List<CapturedNotificationEntity> =
        withContext(Dispatchers.IO) {
            db.notificationDao().getCapturedSignalsSince(sinceMillis)
        }

    suspend fun getAllUnrepliedMessages(): List<CapturedNotificationEntity> =
        withContext(Dispatchers.IO) {
            db.notificationDao().getAllUnrepliedMessages()
        }

    suspend fun getNotificationById(id: String): CapturedNotificationEntity? =
        withContext(Dispatchers.IO) {
            db.notificationDao().getNotificationById(id)
        }

    suspend fun getRecentUpiNotification(sinceMillis: Long): CapturedNotificationEntity? =
        withContext(Dispatchers.IO) {
            db.notificationDao().getRecentUpiNotification(sinceMillis)
        }

    suspend fun markNotificationReplied(id: String) = withContext(Dispatchers.IO) {
        db.notificationDao().markReplied(id)
    }

    suspend fun markNotificationRepliedByKey(notifKey: String) = withContext(Dispatchers.IO) {
        db.notificationDao().markRepliedByKey(notifKey)
    }

    suspend fun markNotificationSwipedAwayByKey(notifKey: String) = withContext(Dispatchers.IO) {
        db.notificationDao().markSwipedAwayByKey(notifKey)
    }

    suspend fun markNotificationSpamOrPromo(id: String, isSpam: Boolean) = withContext(Dispatchers.IO) {
        db.notificationDao().markNotificationSpamOrPromo(id, isSpam)
    }

    suspend fun markReminderTriggered(id: String) = withContext(Dispatchers.IO) {
        db.notificationDao().markReminderTriggered(id)
    }

    suspend fun snoozeNotification(id: String, untilMillis: Long) = withContext(Dispatchers.IO) {
        db.notificationDao().snoozeNotification(id, untilMillis)
    }

    suspend fun getPendingReminderNotifications(): List<CapturedNotificationEntity> =
        withContext(Dispatchers.IO) {
            db.notificationDao().getPendingReminderNotifications()
        }

    suspend fun getEnabledWatchRules(): List<ContactWatchRuleEntity> =
        withContext(Dispatchers.IO) {
            db.contactWatchRuleDao().getEnabledRules()
        }

    suspend fun saveWatchRule(rule: ContactWatchRuleEntity) = withContext(Dispatchers.IO) {
        db.contactWatchRuleDao().upsertRule(rule)
    }

    suspend fun setWatchRuleEnabled(id: String, enabled: Boolean) = withContext(Dispatchers.IO) {
        db.contactWatchRuleDao().setRuleEnabled(id, enabled)
    }

    suspend fun deleteWatchRule(id: String) = withContext(Dispatchers.IO) {
        db.contactWatchRuleDao().deleteRule(id)
    }

    suspend fun saveExpenseWithMemory(
        merchant: String,
        upiApp: String,
        totalAmount: Double,
        splitMode: SplitMode,
        peopleCount: Int,
        participants: String,
        billPhotoPath: String?,
        placeName: String? = null,
        latitude: Double? = null,
        longitude: Double? = null
    ) = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val dayKey = currentDayKey(now)
        val count = peopleCount.coerceAtLeast(1)
        val perPerson = if (splitMode == SplitMode.NONE || count <= 1) totalAmount else totalAmount / count
        val splitSummary = when {
            splitMode == SplitMode.NONE || count <= 1 -> "Personal expense • ₹${LocalJournalSummarizer.formatMoney(totalAmount)}"
            participants.isNotBlank() -> "Split $count ways (₹${LocalJournalSummarizer.formatMoney(perPerson)} each) with $participants"
            else -> "Split $count ways • ₹${LocalJournalSummarizer.formatMoney(perPerson)} each"
        }

        val memoryId = UUID.randomUUID().toString()
        val memory = MemoryEntryEntity(
            id = memoryId,
            type = MemoryType.EXPENSE.name,
            title = "Paid ₹${LocalJournalSummarizer.formatMoney(totalAmount)} to $merchant",
            body = splitSummary,
            photoPath = billPhotoPath,
            placeName = placeName,
            latitude = latitude,
            longitude = longitude,
            amount = totalAmount,
            splitSummary = splitSummary,
            sourceApp = upiApp,
            dayKey = dayKey,
            createdAt = now
        )
        val expense = ExpenseSplitEntity(
            memoryId = memoryId,
            merchant = merchant,
            upiApp = upiApp,
            totalAmount = totalAmount,
            splitMode = splitMode.name,
            peopleCount = count,
            participants = participants,
            perPersonAmount = perPerson,
            billPhotoPath = billPhotoPath,
            isSettled = splitMode == SplitMode.NONE,
            dayKey = dayKey,
            createdAt = now
        )
        db.memoryDao().insertMemory(memory)
        db.expenseSplitDao().upsertExpense(expense)
    }

    suspend fun setExpenseSettled(id: String, settled: Boolean) = withContext(Dispatchers.IO) {
        db.expenseSplitDao().setSettled(id, settled)
    }

    suspend fun deleteExpense(id: String) = withContext(Dispatchers.IO) {
        db.expenseSplitDao().deleteExpense(id)
    }

    suspend fun attachBillPhotoToExpense(expenseId: String, photoPath: String) =
        withContext(Dispatchers.IO) {
            val existing = db.expenseSplitDao().getExpenseById(expenseId) ?: return@withContext
            db.expenseSplitDao().upsertExpense(existing.copy(billPhotoPath = photoPath))
        }

    suspend fun savePlaceTask(task: PlaceTaskEntity) = withContext(Dispatchers.IO) {
        db.placeTaskDao().upsertPlaceTask(task)
    }

    suspend fun getActivePlaceTasks(): List<PlaceTaskEntity> = withContext(Dispatchers.IO) {
        db.placeTaskDao().getActivePlaceTasks()
    }

    suspend fun getPlaceTaskById(id: String): PlaceTaskEntity? = withContext(Dispatchers.IO) {
        db.placeTaskDao().getPlaceTaskById(id)
    }

    suspend fun setPlaceTaskActive(id: String, active: Boolean) = withContext(Dispatchers.IO) {
        db.placeTaskDao().setActive(id, active)
    }

    suspend fun markPlaceTaskTriggered(id: String, timestamp: Long = System.currentTimeMillis()) =
        withContext(Dispatchers.IO) {
            db.placeTaskDao().updateLastTriggered(id, timestamp)
        }

    suspend fun deletePlaceTask(id: String) = withContext(Dispatchers.IO) {
        db.placeTaskDao().deletePlaceTask(id)
    }

    suspend fun togglePlaceChecklistItem(taskId: String, itemId: String) =
        withContext(Dispatchers.IO) {
            val task = db.placeTaskDao().getPlaceTaskById(taskId) ?: return@withContext
            val updated = ChecklistItem.listFromJson(task.checklistJson).map { item ->
                if (item.id == itemId) item.copy(done = !item.done) else item
            }
            db.placeTaskDao().upsertPlaceTask(task.copy(checklistJson = ChecklistItem.listToJson(updated)))
        }

    /**
     * Generates/refreshes the local TextRank + Entity-Clustered Daily Journal digest for [dayKey].
     * Executes in milliseconds with zero network dependency.
     */
    suspend fun generateDailyDigest(dayKey: String = currentDayKey()): DailyDigestEntity =
        withContext(Dispatchers.IO) {
            val notifications = db.notificationDao().getNotificationsForDay(dayKey)
            val memories = db.memoryDao().getMemoriesForDay(dayKey)
            val expenses = db.expenseSplitDao().getExpensesForDay(dayKey)
            val sms = db.smsDao().getSmsForDay(dayKey)
            val emails = db.gmailDao().getMessagesForDay(dayKey)

            val digest = LocalJournalSummarizer.summarizeDay(
                dayKey = dayKey,
                notifications = notifications,
                memories = memories,
                expenses = expenses,
                smsRecords = sms,
                gmailMessages = emails
            )
            db.digestDao().upsertDigest(digest)
            db.notificationDao().markDaySummarized(dayKey)

            // Prune summarized raw notifications older than configured retention days
            val retentionDays = prefs.currentSettings().autoPruneDays.coerceAtLeast(3)
            val cutoff = System.currentTimeMillis() - (retentionDays * 86_400_000L)
            db.notificationDao().pruneOlderThan(cutoff)

            digest
        }

    suspend fun updateDigestTime(hour: Int, minute: Int) = prefs.updateDigestTime(hour, minute)
    suspend fun updateUpiPromptMode(mode: DeliveryMode) = prefs.updateUpiPromptMode(mode)
    suspend fun updateDefaultReplyMode(mode: DeliveryMode) = prefs.updateDefaultReplyMode(mode)
    suspend fun setMonitorWhatsApp(enabled: Boolean) = prefs.setMonitorWhatsApp(enabled)
    suspend fun setMonitorGmail(enabled: Boolean) = prefs.setMonitorGmail(enabled)
    suspend fun setMonitorMessages(enabled: Boolean) = prefs.setMonitorMessages(enabled)
    suspend fun setMonitorUpi(enabled: Boolean) = prefs.setMonitorUpi(enabled)
    suspend fun setFilterOtps(enabled: Boolean) = prefs.setFilterOtps(enabled)
    suspend fun saveLocalModelConfig(modelPath: String, preferGpu: Boolean) =
        prefs.saveLocalModelConfig(modelPath, preferGpu)

    /**
     * Exports all Rembrandt memories, digests, rules, expenses, and place tasks to portable JSON
     * for local-first cross-device transfer or backup.
     */
    suspend fun exportArchiveJson(): String = withContext(Dispatchers.IO) {
        val root = JSONObject()
        root.put("format", "rembrandt_archive_v1")
        root.put("exportedAt", System.currentTimeMillis())

        val memoriesArr = JSONArray()
        db.memoryDao().getAllMemories().forEach { m ->
            memoriesArr.put(JSONObject().apply {
                put("id", m.id)
                put("type", m.type)
                put("title", m.title)
                put("body", m.body)
                put("audioPath", m.audioPath)
                put("audioDurationSec", m.audioDurationSec)
                put("photoPath", m.photoPath)
                put("placeName", m.placeName)
                put("latitude", m.latitude)
                put("longitude", m.longitude)
                put("amount", m.amount)
                put("currency", m.currency)
                put("splitSummary", m.splitSummary)
                put("sourceApp", m.sourceApp)
                put("dayKey", m.dayKey)
                put("createdAt", m.createdAt)
            })
        }
        root.put("memories", memoriesArr)

        val digestsArr = JSONArray()
        db.digestDao().getAllDigests().forEach { d ->
            digestsArr.put(JSONObject().apply {
                put("dayKey", d.dayKey)
                put("headline", d.headline)
                put("narrative", d.narrative)
                put("conversationsSummary", d.conversationsSummary)
                put("gmailSummary", d.gmailSummary)
                put("spendingSummary", d.spendingSummary)
                put("placesNotesSummary", d.placesNotesSummary)
                put("keyTakeaways", d.keyTakeaways)
                put("notificationCount", d.notificationCount)
                put("generatedAt", d.generatedAt)
            })
        }
        root.put("digests", digestsArr)

        val rulesArr = JSONArray()
        db.contactWatchRuleDao().getAllRules().forEach { r ->
            rulesArr.put(JSONObject().apply {
                put("id", r.id)
                put("contactName", r.contactName)
                put("appFilter", r.appFilter)
                put("delayMinutes", r.delayMinutes)
                put("deliveryMode", r.deliveryMode)
                put("isEnabled", r.isEnabled)
                put("createdAt", r.createdAt)
            })
        }
        root.put("watchRules", rulesArr)

        val expensesArr = JSONArray()
        db.expenseSplitDao().getAllExpenses().forEach { e ->
            expensesArr.put(JSONObject().apply {
                put("id", e.id)
                put("memoryId", e.memoryId)
                put("merchant", e.merchant)
                put("upiApp", e.upiApp)
                put("totalAmount", e.totalAmount)
                put("splitMode", e.splitMode)
                put("peopleCount", e.peopleCount)
                put("participants", e.participants)
                put("perPersonAmount", e.perPersonAmount)
                put("billPhotoPath", e.billPhotoPath)
                put("isSettled", e.isSettled)
                put("dayKey", e.dayKey)
                put("createdAt", e.createdAt)
            })
        }
        root.put("expenses", expensesArr)

        val placesArr = JSONArray()
        db.placeTaskDao().getAllPlaceTasks().forEach { p ->
            placesArr.put(JSONObject().apply {
                put("id", p.id)
                put("placeName", p.placeName)
                put("latitude", p.latitude)
                put("longitude", p.longitude)
                put("radiusMeters", p.radiusMeters.toDouble())
                put("title", p.title)
                put("checklistJson", p.checklistJson)
                put("deliveryMode", p.deliveryMode)
                put("isActive", p.isActive)
                put("lastTriggeredAt", p.lastTriggeredAt)
                put("createdAt", p.createdAt)
            })
        }
        root.put("placeTasks", placesArr)

        val peopleArr = JSONArray()
        db.knownPersonDao().getAllPeople().forEach { p ->
            peopleArr.put(JSONObject().apply {
                put("id", p.id)
                put("displayName", p.displayName)
                put("nicknamesJson", p.nicknamesJson)
                put("relationshipOrNote", p.relationshipOrNote)
                put("phoneOrHandle", p.phoneOrHandle)
                put("contactLookupKey", p.contactLookupKey)
                put("createdAt", p.createdAt)
            })
        }
        root.put("knownPeople", peopleArr)

        prefs.markBackupTimestamp()
        root.toString(2)
    }

    suspend fun importArchiveJson(jsonText: String): Int = withContext(Dispatchers.IO) {
        val root = JSONObject(jsonText)
        var importedCount = 0

        root.optJSONArray("memories")?.let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                db.memoryDao().insertMemory(
                    MemoryEntryEntity(
                        id = o.optString("id", UUID.randomUUID().toString()),
                        type = o.optString("type", MemoryType.NOTE.name),
                        title = o.optString("title", ""),
                        body = o.optString("body", ""),
                        audioPath = o.optString("audioPath").takeIf { it.isNotBlank() && it != "null" },
                        audioDurationSec = o.optInt("audioDurationSec", 0),
                        photoPath = o.optString("photoPath").takeIf { it.isNotBlank() && it != "null" },
                        placeName = o.optString("placeName").takeIf { it.isNotBlank() && it != "null" },
                        latitude = if (o.has("latitude") && !o.isNull("latitude")) o.optDouble("latitude") else null,
                        longitude = if (o.has("longitude") && !o.isNull("longitude")) o.optDouble("longitude") else null,
                        amount = if (o.has("amount") && !o.isNull("amount")) o.optDouble("amount") else null,
                        currency = o.optString("currency", "INR"),
                        splitSummary = o.optString("splitSummary").takeIf { it.isNotBlank() && it != "null" },
                        sourceApp = o.optString("sourceApp").takeIf { it.isNotBlank() && it != "null" },
                        dayKey = o.optString("dayKey", currentDayKey()),
                        createdAt = o.optLong("createdAt", System.currentTimeMillis())
                    )
                )
                importedCount++
            }
        }

        root.optJSONArray("digests")?.let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                db.digestDao().upsertDigest(
                    DailyDigestEntity(
                        dayKey = o.optString("dayKey", currentDayKey()),
                        headline = o.optString("headline", ""),
                        narrative = o.optString("narrative", ""),
                        conversationsSummary = o.optString("conversationsSummary", ""),
                        gmailSummary = o.optString("gmailSummary", ""),
                        spendingSummary = o.optString("spendingSummary", ""),
                        placesNotesSummary = o.optString("placesNotesSummary", ""),
                        keyTakeaways = o.optString("keyTakeaways", ""),
                        notificationCount = o.optInt("notificationCount", 0),
                        generatedAt = o.optLong("generatedAt", System.currentTimeMillis())
                    )
                )
                importedCount++
            }
        }

        root.optJSONArray("watchRules")?.let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                db.contactWatchRuleDao().upsertRule(
                    ContactWatchRuleEntity(
                        id = o.optString("id", UUID.randomUUID().toString()),
                        contactName = o.optString("contactName", ""),
                        appFilter = o.optString("appFilter", AppFilter.ALL.name),
                        delayMinutes = o.optInt("delayMinutes", 10),
                        deliveryMode = o.optString("deliveryMode", DeliveryMode.OVERLAY.name),
                        isEnabled = o.optBoolean("isEnabled", true),
                        createdAt = o.optLong("createdAt", System.currentTimeMillis())
                    )
                )
                importedCount++
            }
        }

        root.optJSONArray("expenses")?.let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                db.expenseSplitDao().upsertExpense(
                    ExpenseSplitEntity(
                        id = o.optString("id", UUID.randomUUID().toString()),
                        memoryId = o.optString("memoryId", ""),
                        merchant = o.optString("merchant", ""),
                        upiApp = o.optString("upiApp", "UPI"),
                        totalAmount = o.optDouble("totalAmount", 0.0),
                        splitMode = o.optString("splitMode", SplitMode.NONE.name),
                        peopleCount = o.optInt("peopleCount", 1),
                        participants = o.optString("participants", ""),
                        perPersonAmount = o.optDouble("perPersonAmount", 0.0),
                        billPhotoPath = o.optString("billPhotoPath").takeIf { it.isNotBlank() && it != "null" },
                        isSettled = o.optBoolean("isSettled", false),
                        dayKey = o.optString("dayKey", currentDayKey()),
                        createdAt = o.optLong("createdAt", System.currentTimeMillis())
                    )
                )
                importedCount++
            }
        }

        root.optJSONArray("placeTasks")?.let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                db.placeTaskDao().upsertPlaceTask(
                    PlaceTaskEntity(
                        id = o.optString("id", UUID.randomUUID().toString()),
                        placeName = o.optString("placeName", ""),
                        latitude = o.optDouble("latitude", 0.0),
                        longitude = o.optDouble("longitude", 0.0),
                        radiusMeters = o.optDouble("radiusMeters", 200.0).toFloat(),
                        title = o.optString("title", ""),
                        checklistJson = o.optString("checklistJson", "[]"),
                        deliveryMode = o.optString("deliveryMode", DeliveryMode.OVERLAY.name),
                        isActive = o.optBoolean("isActive", true),
                        lastTriggeredAt = if (o.has("lastTriggeredAt") && !o.isNull("lastTriggeredAt")) o.optLong("lastTriggeredAt") else null,
                        createdAt = o.optLong("createdAt", System.currentTimeMillis())
                    )
                )
                importedCount++
            }
        }

        root.optJSONArray("knownPeople")?.let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                db.knownPersonDao().upsertPerson(
                    KnownPersonEntity(
                        id = o.optString("id", UUID.randomUUID().toString()),
                        displayName = o.optString("displayName", ""),
                        nicknamesJson = o.optString("nicknamesJson", "[]"),
                        relationshipOrNote = o.optString("relationshipOrNote", ""),
                        phoneOrHandle = o.optString("phoneOrHandle", ""),
                        contactLookupKey = o.optString("contactLookupKey").takeIf { it.isNotBlank() && it != "null" },
                        createdAt = o.optLong("createdAt", System.currentTimeMillis())
                    )
                )
                importedCount++
            }
        }

        importedCount
    }

    suspend fun exportJournalMarkdown(dayKey: String): String = withContext(Dispatchers.IO) {
        val digest = db.digestDao().observeDigestForDay(dayKey)
        val memories = db.memoryDao().getMemoriesForDay(dayKey)
        val expenses = db.expenseSplitDao().getExpensesForDay(dayKey)
        val computedDigest = LocalJournalSummarizer.summarizeDay(
            dayKey = dayKey,
            notifications = db.notificationDao().getNotificationsForDay(dayKey),
            memories = memories,
            expenses = expenses
        )
        buildString {
            appendLine("# Rembrandt Journal — ${formatDayHeader(dayKey)}")
            appendLine()
            appendLine("## Daily Summary")
            appendLine("**${computedDigest.headline}**")
            appendLine(computedDigest.narrative)
            appendLine()
            appendLine("### Highlights")
            appendLine(computedDigest.keyTakeaways)
            appendLine()
            appendLine("### Conversations & Gmail")
            appendLine("- **Chats:** ${computedDigest.conversationsSummary}")
            appendLine("- **Gmail:** ${computedDigest.gmailSummary}")
            appendLine()
            appendLine("### Spending & Splits")
            appendLine(computedDigest.spendingSummary)
            appendLine()
            if (memories.isNotEmpty()) {
                appendLine("### Chronological Timeline")
                memories.sortedBy { it.createdAt }.forEach { m ->
                    val place = m.placeName?.let { " @ $it" } ?: ""
                    appendLine("- **${formatTimeShort(m.createdAt)}** [${m.type}]$place — **${m.title}**: ${m.body}")
                }
            }
        }
    }
}
