package com.example.system

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.data.local.RembrandtPreferences
import com.example.data.local.RembrandtRepository
import com.example.data.local.currentDayKey
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.util.Calendar

class EveningDigestReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val repo = RembrandtRepository(context)
                val digest = repo.generateDailyDigest(currentDayKey())
                AlertDispatcher.postEveningDigestNotification(
                    context = context,
                    headline = digest.headline,
                    narrative = digest.narrative
                )
                val settings = RembrandtPreferences(context).currentSettings()
                scheduleDaily(context, settings.eveningDigestHour, settings.eveningDigestMinute)
                MorningBriefingReceiver.scheduleNext(context)
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        fun scheduleDaily(context: Context, hour: Int, minute: Int) {
            val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            val intent = Intent(context, EveningDigestReceiver::class.java)
            val pi = PendingIntent.getBroadcast(
                context,
                7070,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val cal = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, hour)
                set(Calendar.MINUTE, minute)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
                if (timeInMillis <= System.currentTimeMillis() + 60_000L) {
                    add(Calendar.DAY_OF_YEAR, 1)
                }
            }
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, cal.timeInMillis, pi)
        }
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action
        if (action != Intent.ACTION_BOOT_COMPLETED && action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                RembrandtNotificationListener.requestRebindService(context)
                val settings = RembrandtPreferences(context).currentSettings()
                EveningDigestReceiver.scheduleDaily(
                    context,
                    settings.eveningDigestHour,
                    settings.eveningDigestMinute
                )
                MorningBriefingReceiver.scheduleNext(context)
                WeeklyFinancialReportReceiver.scheduleNext(context)
                GeofenceManager.syncGeofences(context)
                PetrichorReminderScheduler.reschedulePending(context)

                val repo = RembrandtRepository(context)
                val now = System.currentTimeMillis()
                val pending = repo.getPendingReminderNotifications()
                val rules = repo.getEnabledWatchRules()
                val people = repo.getAllPeople()
                pending.forEach { notif ->
                    val matchedRule = rules.firstOrNull { rule ->
                        com.example.domain.NotificationParsers.matchesWatchRule(
                            rule = rule,
                            packageName = notif.packageName,
                            senderOrTitle = notif.senderOrTitle,
                            contentText = notif.contentText,
                            knownPeople = people
                        )
                    } ?: return@forEach

                    val targetAt = notif.snoozedUntil
                        ?: (notif.timestamp + matchedRule.delayMinutes.coerceAtLeast(1) * 60_000L)
                    val remainingMins = (((targetAt - now) + 59_999L) / 60_000L).toInt().coerceAtLeast(1)
                    MissedReplyReceiver.schedule(
                        context = context,
                        notificationId = notif.id,
                        delayMinutes = remainingMins,
                        ruleMode = matchedRule.deliveryMode
                    )
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
