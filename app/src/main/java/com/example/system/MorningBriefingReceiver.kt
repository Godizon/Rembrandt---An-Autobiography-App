package com.example.system

import android.app.AlarmManager
import android.content.BroadcastReceiver
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.example.data.local.RembrandtRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

class MorningBriefingReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val repo = RembrandtRepository(context)
                val now = System.currentTimeMillis()
                val until = now + 7L * 86_400_000L
                val events = repo.getUpcomingPetrichorEvents(now, until)
                val commitments = repo.getOpenCommitments()
                val payments = repo.getRecurringPaymentCandidates()
                    .filter { it.nextExpectedAt != null && it.nextExpectedAt in now..until }
                val reminders = PetrichorReminderScheduler.getPending(context).take(8)
                val dateFormat = SimpleDateFormat("EEE h:mm a", Locale("en", "IN"))
                val lines = buildList {
                    events.filter { it.status == "CONFIRMED" }.take(5).forEach {
                        add("Meeting/event: ${it.title}" + (it.startAt?.let { at -> " · ${dateFormat.format(Date(at))}" } ?: ""))
                    }
                    commitments.take(5).forEach {
                        add("Follow-up: ${it.sender} — ${it.commitmentText}" +
                            (it.dueAt?.let { at -> " · ${dateFormat.format(Date(at))}" } ?: ""))
                    }
                    reminders.forEach { add("Reminder: ${it.title} · ${dateFormat.format(Date(it.triggerAtMillis))}") }
                    payments.forEach { add("Expected payment: ${it.payee} · ₹${"%.0f".format(Locale.ROOT, it.typicalAmount)}") }
                }
                val overnight = repo.getCapturedSignalsSince(now - 12L * 60L * 60L * 1000L)
                    .filter { it.category == "MESSAGE" || it.category == "EMAIL" }
                    .take(5)
                val overnightLines = overnight.map { "New message: ${it.senderOrTitle} — ${it.contentText.take(90)}" }
                val allLines = lines + overnightLines
                val headline = if (allLines.isEmpty()) "Your day is clear. No confirmed events or urgent follow-ups found." else "${allLines.size} items may need your attention today."
                val narrative = allLines.joinToString("\\n").ifBlank { "Petrichor checked your local reminders, events, commitments, recent messages and expected recurring payments." }
                AlertDispatcher.postMorningBriefingNotification(context, headline, narrative)
                scheduleNext(context)
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        fun scheduleNext(context: Context) {
            val calendar = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, 7)
                set(Calendar.MINUTE, 30)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
                if (timeInMillis <= System.currentTimeMillis()) add(Calendar.DAY_OF_YEAR, 1)
            }
            val intent = Intent(context, MorningBriefingReceiver::class.java)
            val pending = PendingIntent.getBroadcast(
                context, 7072, intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val alarm = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            alarm.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, calendar.timeInMillis, pending)
        }
    }
}
