package com.example.system

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import org.json.JSONArray
import org.json.JSONObject

data class ScheduledPetrichorReminder(
    val id: String,
    val title: String,
    val triggerAtMillis: Long
)

object PetrichorReminderScheduler {
    private const val PREFS = "petrichor_time_reminders"
    private const val KEY_ITEMS = "items"

    fun schedule(context: Context, reminder: ScheduledPetrichorReminder) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val all = readAll(context).filterNot { it.id == reminder.id } + reminder
        prefs.edit().putString(KEY_ITEMS, JSONArray().apply {
            all.forEach { item ->
                put(JSONObject().apply {
                    put("id", item.id)
                    put("title", item.title)
                    put("triggerAtMillis", item.triggerAtMillis)
                })
            }
        }.toString()).apply()
        scheduleAlarm(context, reminder)
    }

    fun reschedulePending(context: Context) {
        val now = System.currentTimeMillis()
        readAll(context).filter { it.triggerAtMillis > now }.forEach {
            scheduleAlarm(context, it)
        }
        saveAll(context, readAll(context).filter { it.triggerAtMillis > now })
    }

    fun getPending(context: Context): List<ScheduledPetrichorReminder> =
        readAll(context).filter { it.triggerAtMillis > System.currentTimeMillis() }.sortedBy { it.triggerAtMillis }

    fun cancel(context: Context, id: String) {
        saveAll(context, readAll(context).filterNot { it.id == id })
        val intent = Intent(context, PetrichorReminderReceiver::class.java).apply {
            putExtra(PetrichorReminderReceiver.EXTRA_ID, id)
        }
        val pending = PendingIntent.getBroadcast(context, id.hashCode(), intent, PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE)
        pending?.let {
            (context.getSystemService(Context.ALARM_SERVICE) as AlarmManager).cancel(it)
            it.cancel()
        }
    }
    fun consume(context: Context, id: String): ScheduledPetrichorReminder? {
        val all = readAll(context)
        val found = all.firstOrNull { it.id == id }
        saveAll(context, all.filterNot { it.id == id })
        return found
    }

    private fun readAll(context: Context): List<ScheduledPetrichorReminder> {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_ITEMS, "[]") ?: "[]"
        return runCatching {
            val array = JSONArray(raw)
            (0 until array.length()).mapNotNull { index ->
                val obj = array.optJSONObject(index) ?: return@mapNotNull null
                val id = obj.optString("id")
                val title = obj.optString("title")
                val at = obj.optLong("triggerAtMillis")
                if (id.isBlank() || title.isBlank() || at <= 0L) null
                else ScheduledPetrichorReminder(id, title, at)
            }
        }.getOrDefault(emptyList())
    }

    private fun saveAll(context: Context, items: List<ScheduledPetrichorReminder>) {
        val array = JSONArray()
        items.forEach { item ->
            array.put(JSONObject().apply {
                put("id", item.id)
                put("title", item.title)
                put("triggerAtMillis", item.triggerAtMillis)
            })
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY_ITEMS, array.toString()).apply()
    }

    private fun scheduleAlarm(context: Context, reminder: ScheduledPetrichorReminder) {
        val intent = Intent(context, PetrichorReminderReceiver::class.java).apply {
            putExtra(PetrichorReminderReceiver.EXTRA_ID, reminder.id)
        }
        val pending = PendingIntent.getBroadcast(
            context,
            reminder.id.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val alarm = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        alarm.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, reminder.triggerAtMillis, pending)
    }
}
