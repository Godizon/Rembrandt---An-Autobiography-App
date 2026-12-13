package com.example.system

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationManagerCompat
import com.example.data.local.RembrandtRepository
import com.example.data.local.SplitMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class OverlayActionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val refId = intent.getStringExtra(AlertDispatcher.EXTRA_REF_ID).orEmpty()
        val pendingResult = goAsync()

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val repo = RembrandtRepository(context)
                when (action) {
                    ACTION_MARK_REPLIED -> {
                        if (refId.isNotBlank()) {
                            repo.markNotificationReplied(refId)
                            NotificationManagerCompat.from(context).cancel(refId.hashCode())
                        }
                    }
                    ACTION_SNOOZE_REPLY -> {
                        if (refId.isNotBlank()) {
                            val snoozeUntil = System.currentTimeMillis() + 15 * 60_000L
                            repo.snoozeNotification(refId, snoozeUntil)
                            MissedReplyReceiver.schedule(
                                context = context,
                                notificationId = refId,
                                delayMinutes = 15,
                                ruleMode = repo.getNotificationById(refId)?.let { "OVERLAY" } ?: "OVERLAY"
                            )
                            NotificationManagerCompat.from(context).cancel(refId.hashCode())
                        }
                    }
                    ACTION_UPI_QUICK_SAVE -> {
                        val amount = intent.getDoubleExtra(AlertDispatcher.EXTRA_AMOUNT, 0.0)
                        val merchant = intent.getStringExtra(AlertDispatcher.EXTRA_MERCHANT).orEmpty()
                        val upiApp = intent.getStringExtra(AlertDispatcher.EXTRA_UPI_APP).orEmpty()
                        val people = intent.getIntExtra(EXTRA_PEOPLE_COUNT, 1)
                        if (amount > 0.0) {
                            repo.saveExpenseWithMemory(
                                merchant = merchant.ifBlank { "UPI Payment" },
                                upiApp = upiApp.ifBlank { "UPI" },
                                totalAmount = amount,
                                splitMode = if (people > 1) SplitMode.EQUAL else SplitMode.NONE,
                                peopleCount = people,
                                participants = "",
                                billPhotoPath = null
                            )
                        }
                        if (refId.isNotBlank()) {
                            NotificationManagerCompat.from(context).cancel(refId.hashCode())
                        }
                    }
                    ACTION_COMPLETE_PLACE_TASK -> {
                        if (refId.isNotBlank()) {
                            repo.setPlaceTaskActive(refId, false)
                            GeofenceManager.syncGeofences(context)
                            NotificationManagerCompat.from(context).cancel(refId.hashCode())
                        }
                    }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        const val ACTION_MARK_REPLIED = "com.example.rembrandt.ACTION_MARK_REPLIED"
        const val ACTION_SNOOZE_REPLY = "com.example.rembrandt.ACTION_SNOOZE_REPLY"
        const val ACTION_UPI_QUICK_SAVE = "com.example.rembrandt.ACTION_UPI_QUICK_SAVE"
        const val ACTION_COMPLETE_PLACE_TASK = "com.example.rembrandt.ACTION_COMPLETE_PLACE_TASK"
        const val EXTRA_PEOPLE_COUNT = "extra_people_count"

        fun pendingIntent(
            context: Context,
            action: String,
            refId: String,
            requestCode: Int
        ): PendingIntent {
            val intent = Intent(context, OverlayActionReceiver::class.java).apply {
                this.action = action
                putExtra(AlertDispatcher.EXTRA_REF_ID, refId)
            }
            return PendingIntent.getBroadcast(
                context,
                requestCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }

        fun upiQuickSavePendingIntent(
            context: Context,
            refId: String,
            amount: Double,
            merchant: String,
            upiApp: String,
            peopleCount: Int,
            requestCode: Int
        ): PendingIntent {
            val intent = Intent(context, OverlayActionReceiver::class.java).apply {
                action = ACTION_UPI_QUICK_SAVE
                putExtra(AlertDispatcher.EXTRA_REF_ID, refId)
                putExtra(AlertDispatcher.EXTRA_AMOUNT, amount)
                putExtra(AlertDispatcher.EXTRA_MERCHANT, merchant)
                putExtra(AlertDispatcher.EXTRA_UPI_APP, upiApp)
                putExtra(EXTRA_PEOPLE_COUNT, peopleCount)
            }
            return PendingIntent.getBroadcast(
                context,
                requestCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }
    }
}
