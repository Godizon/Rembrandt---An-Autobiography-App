package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        MemoryEntryEntity::class,
        DailyDigestEntity::class,
        CapturedNotificationEntity::class,
        ContactWatchRuleEntity::class,
        ExpenseSplitEntity::class,
        PlaceTaskEntity::class,
        SmsRecordEntity::class,
        GmailMessageEntity::class,
        KnownPersonEntity::class,
        KnowledgeNodeEntity::class,
        KnowledgeEdgeEntity::class,
        PetrichorEventEntity::class,
        RecurringPaymentEntity::class,
        MessageInsightEntity::class
    ],
    version = 7,
    exportSchema = false
)
abstract class RembrandtDatabase : RoomDatabase() {
    abstract fun memoryDao(): MemoryDao
    abstract fun digestDao(): DigestDao
    abstract fun notificationDao(): NotificationDao
    abstract fun contactWatchRuleDao(): ContactWatchRuleDao
    abstract fun expenseSplitDao(): ExpenseSplitDao
    abstract fun placeTaskDao(): PlaceTaskDao
    abstract fun smsDao(): SmsDao
    abstract fun gmailDao(): GmailDao
    abstract fun knownPersonDao(): KnownPersonDao
    abstract fun knowledgeGraphDao(): KnowledgeGraphDao
    abstract fun petrichorEventDao(): PetrichorEventDao
    abstract fun recurringPaymentDao(): RecurringPaymentDao
    abstract fun messageInsightDao(): MessageInsightDao

    companion object {
        private val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE place_tasks ADD COLUMN triggerOnExit INTEGER NOT NULL DEFAULT 0")
                db.execSQL("CREATE TABLE IF NOT EXISTS message_insights (id TEXT NOT NULL PRIMARY KEY, sourceNotificationId TEXT NOT NULL, conversationKey TEXT NOT NULL, sender TEXT NOT NULL, appLabel TEXT NOT NULL, category TEXT NOT NULL, summary TEXT NOT NULL, commitmentText TEXT, dueAt INTEGER, status TEXT NOT NULL, confidence REAL NOT NULL, sourceTimestamp INTEGER NOT NULL, updatedAt INTEGER NOT NULL)")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_message_insights_sourceNotificationId ON message_insights(sourceNotificationId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_message_insights_conversationKey ON message_insights(conversationKey)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_message_insights_category ON message_insights(category)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_message_insights_status ON message_insights(status)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_message_insights_dueAt ON message_insights(dueAt)")
            }
        }

        private val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE gmail_messages ADD COLUMN threadId TEXT")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_gmail_messages_threadId ON gmail_messages(threadId)")
            }
        }

        private val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS knowledge_nodes (id TEXT NOT NULL PRIMARY KEY, kind TEXT NOT NULL, name TEXT NOT NULL, normalizedName TEXT NOT NULL, description TEXT NOT NULL, sourceId TEXT, confidence REAL NOT NULL, updatedAt INTEGER NOT NULL)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_knowledge_nodes_kind ON knowledge_nodes(kind)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_knowledge_nodes_normalizedName ON knowledge_nodes(normalizedName)")
                db.execSQL("CREATE TABLE IF NOT EXISTS knowledge_edges (id TEXT NOT NULL PRIMARY KEY, fromNodeId TEXT NOT NULL, toNodeId TEXT NOT NULL, relation TEXT NOT NULL, evidence TEXT NOT NULL, confidence REAL NOT NULL, createdAt INTEGER NOT NULL)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_knowledge_edges_fromNodeId ON knowledge_edges(fromNodeId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_knowledge_edges_toNodeId ON knowledge_edges(toNodeId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_knowledge_edges_relation ON knowledge_edges(relation)")
                db.execSQL("CREATE TABLE IF NOT EXISTS petrichor_events (id TEXT NOT NULL PRIMARY KEY, title TEXT NOT NULL, details TEXT NOT NULL, startAt INTEGER, endAt INTEGER, placeName TEXT, sourceApp TEXT NOT NULL, sourceId TEXT NOT NULL, status TEXT NOT NULL, confidence REAL NOT NULL, createdAt INTEGER NOT NULL, updatedAt INTEGER NOT NULL)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_petrichor_events_startAt ON petrichor_events(startAt)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_petrichor_events_status ON petrichor_events(status)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_petrichor_events_sourceId ON petrichor_events(sourceId)")
                db.execSQL("CREATE TABLE IF NOT EXISTS recurring_payments (id TEXT NOT NULL PRIMARY KEY, payee TEXT NOT NULL, normalizedPayee TEXT NOT NULL, typicalAmount REAL NOT NULL, currency TEXT NOT NULL, cadence TEXT NOT NULL, occurrenceCount INTEGER NOT NULL, lastPaidAt INTEGER NOT NULL, nextExpectedAt INTEGER, confidence REAL NOT NULL, isConfirmed INTEGER NOT NULL, updatedAt INTEGER NOT NULL)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_recurring_payments_normalizedPayee ON recurring_payments(normalizedPayee)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_recurring_payments_nextExpectedAt ON recurring_payments(nextExpectedAt)")
            }
        }
        @Volatile
        private var INSTANCE: RembrandtDatabase? = null

        fun getInstance(context: Context): RembrandtDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    RembrandtDatabase::class.java,
                    "rembrandt_local.db"
                )
                    .addMigrations(MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7)
                    .fallbackToDestructiveMigration(true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
