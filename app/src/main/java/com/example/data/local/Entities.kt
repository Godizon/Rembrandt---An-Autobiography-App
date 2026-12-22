package com.example.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

enum class MemoryType {
    NOTE,
    VOICE,
    PHOTO,
    EXPENSE,
    REPLY_ALERT,
    PLACE_EVENT,
    EMAIL_LOG
}

enum class DeliveryMode(
    val label: String,
    val overlay: Boolean,
    val sound: Boolean,
    val vibration: Boolean
) {
    OVERLAY("Overlay", true, false, false),
    HEADS_UP("Notification", false, false, false),
    ALARM("Alarm sound + vibration", false, true, true),
    VIBRATION("Vibration only", false, false, true),
    SOUND("Sound only", false, true, false),
    OVERLAY_VIBRATION("Overlay + vibration", true, false, true),
    OVERLAY_SOUND("Overlay + sound", true, true, false),
    OVERLAY_ALL("Overlay + sound + vibration", true, true, true),
    ALL("Notification + sound + vibration", false, true, true)
}

enum class NotificationCategory {
    MESSAGE,
    EMAIL,
    UPI,
    GENERAL
}

enum class AppFilter(val label: String, val packageNames: Set<String>) {
    ALL("All Messaging & Mail", setOf(
        "com.whatsapp", "com.whatsapp.w4b", "com.google.android.gm",
        "com.google.android.apps.messaging", "org.telegram.messenger", "com.Slack"
    )),
    WHATSAPP("WhatsApp", setOf("com.whatsapp", "com.whatsapp.w4b")),
    GMAIL("Gmail", setOf("com.google.android.gm")),
    MESSAGES("Messages / SMS", setOf("com.google.android.apps.messaging", "com.samsung.android.messaging")),
    TELEGRAM("Telegram", setOf("org.telegram.messenger"))
}

enum class SplitMode(val label: String) {
    NONE("Just Me"),
    EQUAL("Split Equally"),
    CUSTOM("Custom Split")
}

data class ChecklistItem(
    val id: String = UUID.randomUUID().toString(),
    val text: String,
    val done: Boolean = false
) {
    companion object {
        fun listFromJson(raw: String): List<ChecklistItem> {
            if (raw.isBlank()) return emptyList()
            return try {
                val arr = JSONArray(raw)
                (0 until arr.length()).mapNotNull { idx ->
                    val obj = arr.optJSONObject(idx) ?: return@mapNotNull null
                    ChecklistItem(
                        id = obj.optString("id", UUID.randomUUID().toString()),
                        text = obj.optString("text", ""),
                        done = obj.optBoolean("done", false)
                    )
                }.filter { it.text.isNotBlank() }
            } catch (_: Exception) {
                emptyList()
            }
        }

        fun listToJson(items: List<ChecklistItem>): String {
            val arr = JSONArray()
            items.forEach { item ->
                arr.put(JSONObject().apply {
                    put("id", item.id)
                    put("text", item.text)
                    put("done", item.done)
                })
            }
            return arr.toString()
        }
    }
}

@Entity(
    tableName = "memory_entries",
    indices = [Index("dayKey"), Index("createdAt")]
)
data class MemoryEntryEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val type: String = MemoryType.NOTE.name,
    val title: String = "",
    val body: String = "",
    val audioPath: String? = null,
    val audioDurationSec: Int = 0,
    val photoPath: String? = null,
    val placeName: String? = null,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val amount: Double? = null,
    val currency: String = "INR",
    val splitSummary: String? = null,
    val sourceApp: String? = null,
    val dayKey: String = currentDayKey(),
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "daily_digests")
data class DailyDigestEntity(
    @PrimaryKey val dayKey: String = currentDayKey(),
    val headline: String = "",
    val narrative: String = "",
    val conversationsSummary: String = "",
    val gmailSummary: String = "",
    val spendingSummary: String = "",
    val placesNotesSummary: String = "",
    val keyTakeaways: String = "",
    val notificationCount: Int = 0,
    val generatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "captured_notifications",
    indices = [Index("dayKey"), Index("timestamp"), Index("notificationKey")]
)
data class CapturedNotificationEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val notificationKey: String = "",
    val packageName: String = "",
    val appLabel: String = "",
    val category: String = NotificationCategory.GENERAL.name,
    val senderOrTitle: String = "",
    val contentText: String = "",
    val amount: Double? = null,
    val merchantOrPayee: String? = null,
    val dayKey: String = currentDayKey(),
    val timestamp: Long = System.currentTimeMillis(),
    val isReplied: Boolean = false,
    val isSummarized: Boolean = false,
    val reminderTriggered: Boolean = false,
    val snoozedUntil: Long? = null,
    val wasSwipedAway: Boolean = false,
    val isSpamOrPromo: Boolean = false
)

@Entity(tableName = "contact_watch_rules")
data class ContactWatchRuleEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val contactName: String,
    val appFilter: String = AppFilter.ALL.name,
    val delayMinutes: Int = 10,
    val deliveryMode: String = DeliveryMode.OVERLAY.name,
    val isEnabled: Boolean = true,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "expense_splits",
    indices = [Index("dayKey"), Index("createdAt")]
)
data class ExpenseSplitEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val memoryId: String,
    val merchant: String,
    val upiApp: String,
    val totalAmount: Double,
    val splitMode: String = SplitMode.NONE.name,
    val peopleCount: Int = 1,
    val participants: String = "",
    val perPersonAmount: Double = totalAmount,
    val billPhotoPath: String? = null,
    val isSettled: Boolean = false,
    val dayKey: String = currentDayKey(),
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "place_tasks")
data class PlaceTaskEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val placeName: String,
    val latitude: Double,
    val longitude: Double,
    val radiusMeters: Float = 200f,
    val title: String,
    val checklistJson: String = "[]",
    val deliveryMode: String = DeliveryMode.OVERLAY.name,
    val isActive: Boolean = true,
    val lastTriggeredAt: Long? = null,
    @ColumnInfo(defaultValue = "0") val triggerOnExit: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

enum class SmsCategory(val label: String) {
    TRANSACTION("Transactions"),
    PROMOTION("Promotions"),
    DELIVERY("Deliveries"),
    OTP("OTPs"),
    SPAM("Spam"),
    OTHER("Other")
}

enum class TransactionDirection(val label: String) {
    DEBIT("Debited"),
    CREDIT("Credited"),
    UNKNOWN("Payment")
}

@Entity(
    tableName = "sms_records",
    indices = [Index("category"), Index("timestamp"), Index("dayKey")]
)
data class SmsRecordEntity(
    @PrimaryKey val id: String,
    val address: String,
    val body: String,
    val category: String = SmsCategory.OTHER.name,
    val direction: String = TransactionDirection.UNKNOWN.name,
    val amount: Double? = null,
    val merchant: String? = null,
    val paymentMode: String? = null,
    val accountMask: String? = null,
    val promoTag: String? = null,
    val timestamp: Long = System.currentTimeMillis(),
    val dayKey: String = currentDayKey(),
    val importedToExpense: Boolean = false,
    val userMarkedCategory: Boolean = false
)

enum class EmailGenre(val label: String) {
    FINANCE_BILLS("Finance & Bills"),
    WORK_ACTION("Work & Action"),
    SHOPPING_ORDERS("Shopping & Orders"),
    TRAVEL_BOOKINGS("Travel & Bookings"),
    NEWSLETTERS("Newsletters"),
    PROMOTIONS("Promotions"),
    SOCIAL_UPDATES("Social & Updates"),
    SPAM("Spam / Junk")
}

@Entity(
    tableName = "gmail_messages",
    indices = [Index("genre"), Index("senderDomain"), Index("timestamp"), Index("dayKey"), Index("threadId")]
)
data class GmailMessageEntity(
    @PrimaryKey val id: String,
    val senderName: String,
    val senderEmail: String,
    val senderDomain: String,
    val subject: String,
    val snippet: String,
    val bodyText: String = "",
    val genre: String = EmailGenre.SOCIAL_UPDATES.name,
    val priorityLabel: String = "FYI",
    val isUnread: Boolean = false,
    val sourceType: String = "API",
    val timestamp: Long = System.currentTimeMillis(),
    val dayKey: String = currentDayKey(),
    val userMarkedCategory: Boolean = false,
    val threadId: String? = null
)

@Entity(
    tableName = "known_people",
    indices = [Index("displayName")]
)
data class KnownPersonEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val displayName: String,
    val nicknamesJson: String = "[]",
    val relationshipOrNote: String = "",
    val phoneOrHandle: String = "",
    val contactLookupKey: String? = null,
    val createdAt: Long = System.currentTimeMillis()
) {
    fun nicknameList(): List<String> = stringListFromJson(nicknamesJson)

    companion object {
        fun stringListFromJson(raw: String): List<String> {
            val trimmed = raw.trim()
            if (trimmed.length < 2 || !trimmed.startsWith("[") || !trimmed.endsWith("]")) {
                return emptyList()
            }
            val inner = trimmed.substring(1, trimmed.length - 1).trim()
            if (inner.isBlank()) return emptyList()
            val results = mutableListOf<String>()
            val current = StringBuilder()
            var inQuotes = false
            var escaped = false
            for (ch in inner) {
                when {
                    escaped -> {
                        current.append(ch)
                        escaped = false
                    }
                    ch == '\\' -> escaped = true
                    ch == '"' -> inQuotes = !inQuotes
                    ch == ',' && !inQuotes -> {
                        current.toString().trim().takeIf { it.isNotBlank() }?.let { results.add(it) }
                        current.clear()
                    }
                    inQuotes -> current.append(ch)
                }
            }
            current.toString().trim().takeIf { it.isNotBlank() }?.let { results.add(it) }
            return results.distinct()
        }

        fun stringListToJson(items: List<String>): String {
            val clean = items.map { it.trim() }
                .filter { it.isNotBlank() }
                .distinctBy { it.lowercase(Locale.ROOT) }
            if (clean.isEmpty()) return "[]"
            return clean.joinToString(prefix = "[", postfix = "]", separator = ",") { item ->
                val escaped = item.replace("\\", "\\\\").replace("\"", "\\\"")
                "\"$escaped\""
            }
        }
    }
}

enum class JarvisChatMode(val apiValue: String, val label: String) {
    CHAT("chat", "Chat + Memory"),
    QUERY("query", "Workspace Docs")
}

enum class JarvisRole {
    USER,
    ASSISTANT
}

@Entity(
    tableName = "jarvis_messages",
    indices = [Index("createdAt")]
)
data class JarvisMessageEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val role: String = JarvisRole.USER.name,
    val text: String,
    val sourcesJson: String = "[]",
    val workspaceSlug: String = "",
    val createdAt: Long = System.currentTimeMillis()
) {
    fun sourceLabels(): List<String> = KnownPersonEntity.stringListFromJson(sourcesJson)
}

fun currentDayKey(timeMillis: Long = System.currentTimeMillis()): String {
    val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    return sdf.format(Date(timeMillis))
}

fun formatTimeShort(timeMillis: Long): String {
    val sdf = SimpleDateFormat("h:mm a", Locale.getDefault())
    return sdf.format(Date(timeMillis))
}

fun formatDayHeader(dayKey: String): String {
    return try {
        val parser = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val date = parser.parse(dayKey) ?: return dayKey
        val today = currentDayKey()
        val yesterday = currentDayKey(System.currentTimeMillis() - 86_400_000L)
        when (dayKey) {
            today -> "Today, ${SimpleDateFormat("MMM d", Locale.getDefault()).format(date)}"
            yesterday -> "Yesterday, ${SimpleDateFormat("MMM d", Locale.getDefault()).format(date)}"
            else -> SimpleDateFormat("EEE, MMM d", Locale.getDefault()).format(date)
        }
    } catch (_: Exception) {
        dayKey
    }
}


@Entity(tableName = "knowledge_nodes", indices = [Index("kind"), Index("normalizedName")])
data class KnowledgeNodeEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val kind: String,
    val name: String,
    val normalizedName: String,
    val description: String = "",
    val sourceId: String? = null,
    val confidence: Float = 1f,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "knowledge_edges", indices = [Index("fromNodeId"), Index("toNodeId"), Index("relation")])
data class KnowledgeEdgeEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val fromNodeId: String,
    val toNodeId: String,
    val relation: String,
    val evidence: String = "",
    val confidence: Float = 1f,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "petrichor_events", indices = [Index("startAt"), Index("status"), Index("sourceId")])
data class PetrichorEventEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val title: String,
    val details: String = "",
    val startAt: Long? = null,
    val endAt: Long? = null,
    val placeName: String? = null,
    val sourceApp: String = "",
    val sourceId: String = "",
    val status: String = "SUGGESTED",
    val confidence: Float = 0.5f,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "recurring_payments", indices = [Index("normalizedPayee"), Index("nextExpectedAt")])
data class RecurringPaymentEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val payee: String,
    val normalizedPayee: String,
    val typicalAmount: Double,
    val currency: String = "INR",
    val cadence: String,
    val occurrenceCount: Int,
    val lastPaidAt: Long,
    val nextExpectedAt: Long? = null,
    val confidence: Float = 0.5f,
    val isConfirmed: Boolean = false,
    val updatedAt: Long = System.currentTimeMillis()
)

enum class SmartInboxCategory(val label: String) {
    NEEDS_REPLY("Needs my reply"),
    ACTION_REQUIRED("Action required"),
    INFORMATIONAL("Informational"),
    WAITING_FOR_SOMEONE("Waiting for someone"),
    IMPORTANT_LATER("Important but not urgent")
}

@Entity(
    tableName = "message_insights",
    indices = [Index("sourceNotificationId", unique = true), Index("conversationKey"), Index("category"), Index("status"), Index("dueAt")]
)
data class MessageInsightEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val sourceNotificationId: String,
    val conversationKey: String,
    val sender: String,
    val appLabel: String,
    val category: String = SmartInboxCategory.INFORMATIONAL.name,
    val summary: String = "",
    val commitmentText: String? = null,
    val dueAt: Long? = null,
    val status: String = "OPEN",
    val confidence: Float = 0.5f,
    val sourceTimestamp: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)
