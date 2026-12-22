package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface MemoryDao {
    @Query("SELECT * FROM memory_entries WHERE dayKey = :dayKey ORDER BY createdAt DESC")
    fun observeMemoriesForDay(dayKey: String): Flow<List<MemoryEntryEntity>>

    @Query("SELECT * FROM memory_entries WHERE dayKey = :dayKey ORDER BY createdAt DESC")
    suspend fun getMemoriesForDay(dayKey: String): List<MemoryEntryEntity>

    @Query("SELECT * FROM memory_entries ORDER BY createdAt DESC")
    suspend fun getAllMemories(): List<MemoryEntryEntity>

    @Query("SELECT DISTINCT dayKey FROM memory_entries ORDER BY dayKey DESC LIMIT 30")
    fun observeActiveDays(): Flow<List<String>>

    @Query(
        "SELECT * FROM memory_entries WHERE title LIKE '%' || :query || '%' OR body LIKE '%' || :query || '%' OR placeName LIKE '%' || :query || '%' ORDER BY createdAt DESC LIMIT 50"
    )
    fun searchMemories(query: String): Flow<List<MemoryEntryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMemory(entry: MemoryEntryEntity)

    @Update
    suspend fun updateMemory(entry: MemoryEntryEntity)

    @Query("DELETE FROM memory_entries WHERE id = :id")
    suspend fun deleteMemoryById(id: String)
}

@Dao
interface DigestDao {
    @Query("SELECT * FROM daily_digests WHERE dayKey = :dayKey LIMIT 1")
    fun observeDigestForDay(dayKey: String): Flow<DailyDigestEntity?>

    @Query("SELECT * FROM daily_digests ORDER BY dayKey DESC")
    suspend fun getAllDigests(): List<DailyDigestEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDigest(digest: DailyDigestEntity)
}

@Dao
interface NotificationDao {
    @Query("SELECT * FROM captured_notifications WHERE timestamp >= :sinceMillis ORDER BY timestamp DESC")
    suspend fun getCapturedSignalsSince(sinceMillis: Long): List<CapturedNotificationEntity>

    @Query("SELECT * FROM captured_notifications WHERE dayKey = :dayKey ORDER BY timestamp DESC")
    fun observeNotificationsForDay(dayKey: String): Flow<List<CapturedNotificationEntity>>

    @Query("SELECT * FROM captured_notifications ORDER BY timestamp DESC LIMIT 300")
    fun observeAllRecentNotifications(): Flow<List<CapturedNotificationEntity>>

    @Query("SELECT * FROM captured_notifications WHERE timestamp >= :sinceMillis ORDER BY timestamp DESC")
    suspend fun getRecentNotifications(sinceMillis: Long): List<CapturedNotificationEntity>

    @Query("SELECT * FROM captured_notifications WHERE dayKey = :dayKey ORDER BY timestamp ASC")
    suspend fun getNotificationsForDay(dayKey: String): List<CapturedNotificationEntity>

    @Query("SELECT * FROM captured_notifications WHERE id = :id LIMIT 1")
    suspend fun getNotificationById(id: String): CapturedNotificationEntity?

    @Query("SELECT * FROM captured_notifications WHERE notificationKey = :notifKey AND isReplied = 0 ORDER BY timestamp DESC LIMIT 1")
    suspend fun getLatestActiveByKey(notifKey: String): CapturedNotificationEntity?

    @Query(
        "SELECT * FROM captured_notifications WHERE category IN ('MESSAGE', 'EMAIL') AND isReplied = 0 AND isSpamOrPromo = 0 ORDER BY timestamp DESC LIMIT 30"
    )
    fun observeUnrepliedMessages(): Flow<List<CapturedNotificationEntity>>

    @Query(
        "SELECT * FROM captured_notifications WHERE category IN ('MESSAGE', 'EMAIL') AND isReplied = 0 AND isSpamOrPromo = 0 ORDER BY timestamp DESC LIMIT 50"
    )
    suspend fun getAllUnrepliedMessages(): List<CapturedNotificationEntity>

    @Query(
        "SELECT * FROM captured_notifications WHERE category IN ('MESSAGE', 'EMAIL') AND isReplied = 0 AND isSpamOrPromo = 0 AND reminderTriggered = 0 ORDER BY timestamp DESC LIMIT 30"
    )
    suspend fun getPendingReminderNotifications(): List<CapturedNotificationEntity>

    @Query(
        "SELECT * FROM captured_notifications WHERE category = 'UPI' AND isSpamOrPromo = 0 AND timestamp >= :sinceMillis ORDER BY timestamp DESC LIMIT 1"
    )
    suspend fun getRecentUpiNotification(sinceMillis: Long): CapturedNotificationEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertNotification(entity: CapturedNotificationEntity)

    @Query(
        "UPDATE captured_notifications SET senderOrTitle = :senderOrTitle, contentText = :contentText, timestamp = :timestamp, dayKey = :dayKey, wasSwipedAway = 0, reminderTriggered = 0 WHERE id = :id"
    )
    suspend fun updateActiveNotificationContent(
        id: String,
        senderOrTitle: String,
        contentText: String,
        timestamp: Long,
        dayKey: String
    )

    @Query("UPDATE captured_notifications SET wasSwipedAway = 1 WHERE id = :id")
    suspend fun archiveFromSmartInbox(id: String)

    @Query("UPDATE captured_notifications SET isReplied = 1 WHERE id = :id")
    suspend fun markReplied(id: String)

    @Query("UPDATE captured_notifications SET isReplied = 1 WHERE packageName = :packageName AND senderOrTitle = :conversation AND timestamp <= :throughTimestamp AND category IN ('MESSAGE', 'EMAIL')")
    suspend fun markConversationReplied(packageName: String, conversation: String, throughTimestamp: Long)

    @Query("UPDATE captured_notifications SET isReplied = 1 WHERE notificationKey = :notifKey")
    suspend fun markRepliedByKey(notifKey: String)

    @Query("UPDATE captured_notifications SET wasSwipedAway = 1 WHERE notificationKey = :notifKey AND isReplied = 0")
    suspend fun markSwipedAwayByKey(notifKey: String)

    @Query("UPDATE captured_notifications SET isSpamOrPromo = :isSpam, isReplied = CASE WHEN :isSpam = 1 THEN 1 ELSE isReplied END WHERE id = :id")
    suspend fun markNotificationSpamOrPromo(id: String, isSpam: Boolean)

    @Query("UPDATE captured_notifications SET reminderTriggered = 1 WHERE id = :id")
    suspend fun markReminderTriggered(id: String)

    @Query("UPDATE captured_notifications SET snoozedUntil = :untilMillis WHERE id = :id")
    suspend fun snoozeNotification(id: String, untilMillis: Long)

    @Query("UPDATE captured_notifications SET isSummarized = 1 WHERE dayKey = :dayKey")
    suspend fun markDaySummarized(dayKey: String)

    @Query("DELETE FROM captured_notifications WHERE timestamp < :cutoffMillis AND isSummarized = 1")
    suspend fun pruneOlderThan(cutoffMillis: Long)

    @Query("DELETE FROM captured_notifications WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Dao
interface ContactWatchRuleDao {
    @Query("SELECT * FROM contact_watch_rules ORDER BY createdAt DESC")
    fun observeAllRules(): Flow<List<ContactWatchRuleEntity>>

    @Query("SELECT * FROM contact_watch_rules WHERE isEnabled = 1")
    suspend fun getEnabledRules(): List<ContactWatchRuleEntity>

    @Query("SELECT * FROM contact_watch_rules")
    suspend fun getAllRules(): List<ContactWatchRuleEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRule(rule: ContactWatchRuleEntity)

    @Query("UPDATE contact_watch_rules SET isEnabled = :enabled WHERE id = :id")
    suspend fun setRuleEnabled(id: String, enabled: Boolean)

    @Query("DELETE FROM contact_watch_rules WHERE id = :id")
    suspend fun deleteRule(id: String)
}

@Dao
interface ExpenseSplitDao {
    @Query("SELECT * FROM expense_splits ORDER BY createdAt DESC")
    fun observeAllExpenses(): Flow<List<ExpenseSplitEntity>>

    @Query("SELECT * FROM expense_splits WHERE dayKey = :dayKey ORDER BY createdAt DESC")
    suspend fun getExpensesForDay(dayKey: String): List<ExpenseSplitEntity>

    @Query("SELECT * FROM expense_splits ORDER BY createdAt DESC")
    suspend fun getAllExpenses(): List<ExpenseSplitEntity>

    @Query("SELECT * FROM expense_splits WHERE id = :id LIMIT 1")
    suspend fun getExpenseById(id: String): ExpenseSplitEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertExpense(expense: ExpenseSplitEntity)

    @Query("UPDATE expense_splits SET isSettled = :settled WHERE id = :id")
    suspend fun setSettled(id: String, settled: Boolean)

    @Query("DELETE FROM expense_splits WHERE id = :id")
    suspend fun deleteExpense(id: String)
}

@Dao
interface PlaceTaskDao {
    @Query("SELECT * FROM place_tasks ORDER BY isActive DESC, createdAt DESC")
    fun observeAllPlaceTasks(): Flow<List<PlaceTaskEntity>>

    @Query("SELECT * FROM place_tasks WHERE isActive = 1")
    suspend fun getActivePlaceTasks(): List<PlaceTaskEntity>

    @Query("SELECT * FROM place_tasks ORDER BY createdAt DESC")
    suspend fun getAllPlaceTasks(): List<PlaceTaskEntity>

    @Query("SELECT * FROM place_tasks WHERE id = :id LIMIT 1")
    suspend fun getPlaceTaskById(id: String): PlaceTaskEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPlaceTask(task: PlaceTaskEntity)

    @Query("UPDATE place_tasks SET isActive = :active WHERE id = :id")
    suspend fun setActive(id: String, active: Boolean)

    @Query("UPDATE place_tasks SET lastTriggeredAt = :triggeredAt WHERE id = :id")
    suspend fun updateLastTriggered(id: String, triggeredAt: Long)

    @Query("DELETE FROM place_tasks WHERE id = :id")
    suspend fun deletePlaceTask(id: String)
}

@Dao
interface SmsDao {
    @Query("SELECT * FROM sms_records ORDER BY timestamp DESC")
    fun observeAllSms(): Flow<List<SmsRecordEntity>>

    @Query("SELECT * FROM sms_records ORDER BY timestamp DESC")
    suspend fun getAllSms(): List<SmsRecordEntity>

    @Query("SELECT * FROM sms_records WHERE dayKey = :dayKey ORDER BY timestamp DESC")
    suspend fun getSmsForDay(dayKey: String): List<SmsRecordEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAllIgnoreExisting(records: List<SmsRecordEntity>)

    @Query("UPDATE sms_records SET importedToExpense = 1 WHERE id = :id")
    suspend fun markImported(id: String)

    @Query("UPDATE sms_records SET category = :category, userMarkedCategory = :userMarked WHERE id = :id")
    suspend fun updateCategory(id: String, category: String, userMarked: Boolean)

    @Query("DELETE FROM sms_records")
    suspend fun clearAll()
}

@Dao
interface GmailDao {
    @Query("SELECT * FROM gmail_messages ORDER BY timestamp DESC")
    fun observeAllMessages(): Flow<List<GmailMessageEntity>>

    @Query("SELECT * FROM gmail_messages ORDER BY timestamp DESC")
    suspend fun getAllMessages(): List<GmailMessageEntity>

    @Query("SELECT * FROM gmail_messages WHERE dayKey = :dayKey ORDER BY timestamp DESC")
    suspend fun getMessagesForDay(dayKey: String): List<GmailMessageEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(messages: List<GmailMessageEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMessage(message: GmailMessageEntity)

    @Query("UPDATE gmail_messages SET genre = :genre, priorityLabel = :priorityLabel, userMarkedCategory = :userMarked WHERE id = :id")
    suspend fun updateGenre(id: String, genre: String, priorityLabel: String, userMarked: Boolean)

    @Query("DELETE FROM gmail_messages")
    suspend fun clearAll()
}

@Dao
interface KnownPersonDao {
    @Query("SELECT * FROM known_people ORDER BY displayName ASC")
    fun observeAllPeople(): Flow<List<KnownPersonEntity>>

    @Query("SELECT * FROM known_people ORDER BY displayName ASC")
    suspend fun getAllPeople(): List<KnownPersonEntity>

    @Query("SELECT * FROM known_people WHERE contactLookupKey = :lookupKey LIMIT 1")
    suspend fun findByLookupKey(lookupKey: String): KnownPersonEntity?

    @Query("SELECT * FROM known_people WHERE LOWER(displayName) = LOWER(:name) LIMIT 1")
    suspend fun findByDisplayName(name: String): KnownPersonEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPerson(person: KnownPersonEntity)

    @Query("DELETE FROM known_people WHERE id = :id")
    suspend fun deletePerson(id: String)
}

@Dao
interface JarvisDao {
    @Query("SELECT * FROM jarvis_messages ORDER BY createdAt ASC")
    fun observeAllMessages(): Flow<List<JarvisMessageEntity>>

    @Query("SELECT * FROM jarvis_messages ORDER BY createdAt DESC LIMIT :limit")
    suspend fun getRecentMessages(limit: Int = 20): List<JarvisMessageEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMessage(message: JarvisMessageEntity)

    @Query("DELETE FROM jarvis_messages")
    suspend fun clearAll()
}


@Dao
interface MessageInsightDao {
    @Query("SELECT * FROM message_insights ORDER BY sourceTimestamp DESC")
    fun observeAll(): Flow<List<MessageInsightEntity>>

    @Query("SELECT * FROM message_insights WHERE category = :category ORDER BY sourceTimestamp DESC")
    fun observeByCategory(category: String): Flow<List<MessageInsightEntity>>

    @Query("SELECT * FROM message_insights WHERE conversationKey = :key ORDER BY sourceTimestamp DESC")
    suspend fun getConversation(key: String): List<MessageInsightEntity>

    @Query("SELECT * FROM message_insights WHERE status = 'OPEN' AND commitmentText IS NOT NULL ORDER BY COALESCE(dueAt, sourceTimestamp) ASC")
    suspend fun getOpenCommitments(): List<MessageInsightEntity>

    @Query("SELECT * FROM message_insights WHERE sourceNotificationId = :sourceId LIMIT 1")
    suspend fun findBySourceNotification(sourceId: String): MessageInsightEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(insight: MessageInsightEntity)

    @Query("UPDATE message_insights SET status = :status, updatedAt = :updatedAt WHERE id = :id")
    suspend fun updateStatus(id: String, status: String, updatedAt: Long = System.currentTimeMillis())
}

@Dao
interface KnowledgeGraphDao {
    @Query("SELECT * FROM knowledge_nodes ORDER BY updatedAt DESC")
    fun observeNodes(): Flow<List<KnowledgeNodeEntity>>

    @Query("SELECT * FROM knowledge_edges ORDER BY createdAt DESC")
    fun observeEdges(): Flow<List<KnowledgeEdgeEntity>>

    @Query("SELECT * FROM knowledge_nodes WHERE normalizedName = :normalizedName LIMIT 1")
    suspend fun findNode(normalizedName: String): KnowledgeNodeEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertNode(node: KnowledgeNodeEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertEdge(edge: KnowledgeEdgeEntity)

    @Query("DELETE FROM knowledge_edges WHERE fromNodeId = :nodeId OR toNodeId = :nodeId")
    suspend fun deleteEdgesForNode(nodeId: String)

    @Query("DELETE FROM knowledge_nodes WHERE id = :id")
    suspend fun deleteNode(id: String)
}

@Dao
interface PetrichorEventDao {
    @Query("SELECT * FROM petrichor_events ORDER BY COALESCE(startAt, createdAt) ASC")
    fun observeEvents(): Flow<List<PetrichorEventEntity>>

    @Query("SELECT * FROM petrichor_events ORDER BY COALESCE(startAt, createdAt) ASC")
    suspend fun getAllEvents(): List<PetrichorEventEntity>

    @Query("SELECT * FROM petrichor_events WHERE startAt >= :from AND startAt < :until ORDER BY startAt ASC")
    suspend fun getEventsBetween(from: Long, until: Long): List<PetrichorEventEntity>

    @Query("SELECT * FROM petrichor_events WHERE sourceId = :sourceId LIMIT 1")
    suspend fun findBySourceId(sourceId: String): PetrichorEventEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(event: PetrichorEventEntity)

    @Query("UPDATE petrichor_events SET status = :status, updatedAt = :updatedAt WHERE id = :id")
    suspend fun updateStatus(id: String, status: String, updatedAt: Long = System.currentTimeMillis())

    @Query("DELETE FROM petrichor_events WHERE id = :id")
    suspend fun delete(id: String)
}

@Dao
interface RecurringPaymentDao {
    @Query("SELECT * FROM recurring_payments ORDER BY confidence DESC, payee ASC")
    fun observeAll(): Flow<List<RecurringPaymentEntity>>

    @Query("SELECT * FROM recurring_payments ORDER BY confidence DESC, payee ASC")
    suspend fun getAll(): List<RecurringPaymentEntity>

    @Query("SELECT * FROM recurring_payments WHERE normalizedPayee = :key LIMIT 1")
    suspend fun findByPayee(key: String): RecurringPaymentEntity?

    @Query("SELECT * FROM recurring_payments WHERE normalizedPayee = :normalizedPayee LIMIT 1")
    suspend fun findByNormalizedPayee(normalizedPayee: String): RecurringPaymentEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(payment: RecurringPaymentEntity)

    @Query("UPDATE recurring_payments SET isConfirmed = :confirmed, updatedAt = :updatedAt WHERE id = :id")
    suspend fun setConfirmed(id: String, confirmed: Boolean, updatedAt: Long = System.currentTimeMillis())

    @Query("DELETE FROM recurring_payments WHERE id = :id")
    suspend fun delete(id: String)
}
