package com.example.system

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.data.local.DeliveryMode
import com.example.data.local.RembrandtRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class MissedReplyReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val notifId = intent.getStringExtra(EXTRA_NOTIF_ID) ?: return
        val delayMinutes = intent.getIntExtra(EXTRA_DELAY_MINUTES, 10)
        val modeName = intent.getStringExtra(EXTRA_DELIVERY_MODE) ?: DeliveryMode.OVERLAY.name
        val mode = DeliveryMode.entries.firstOrNull { it.name == modeName } ?: DeliveryMode.OVERLAY

        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val repo = RembrandtRepository(context)
                val captured = repo.getNotificationById(notifId) ?: return@launch
                if (captured.isReplied) return@launch

                repo.markReminderTriggered(notifId)
                AlertDispatcher.triggerMissedReplyAlert(
                    context = context,
                    notificationId = captured.id,
                    sender = captured.senderOrTitle,
                    appLabel = captured.appLabel,
                    packageName = captured.packageName,
                    preview = captured.contentText,
                    delayMinutes = ((System.currentTimeMillis() - captured.timestamp) / 60_000L).toInt().coerceAtLeast(0),
                    mode = mode,
                    messageTimestamp = captured.timestamp
                )
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        private const val EXTRA_NOTIF_ID = "extra_notif_id"
        private const val EXTRA_DELAY_MINUTES = "extra_delay_minutes"
        private const val EXTRA_DELIVERY_MODE = "extra_delivery_mode"

        fun schedule(
            context: Context,
            notificationId: String,
            delayMinutes: Int,
            ruleMode: String
        ) {
            val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            val intent = Intent(context, MissedReplyReceiver::class.java).apply {
                putExtra(EXTRA_NOTIF_ID, notificationId)
                putExtra(EXTRA_DELAY_MINUTES, delayMinutes)
                putExtra(EXTRA_DELIVERY_MODE, ruleMode)
            }
            val pi = PendingIntent.getBroadcast(
                context,
                notificationId.hashCode(),
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val triggerAt = System.currentTimeMillis() + (delayMinutes.coerceAtLeast(1) * 60_000L)
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi)
        }
    }
}
