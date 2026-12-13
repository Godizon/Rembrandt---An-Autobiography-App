package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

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
        KnownPersonEntity::class
    ],
    version = 4,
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

    companion object {
        @Volatile
        private var INSTANCE: RembrandtDatabase? = null

        fun getInstance(context: Context): RembrandtDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    RembrandtDatabase::class.java,
                    "rembrandt_local.db"
                )
                    .fallbackToDestructiveMigration(true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
