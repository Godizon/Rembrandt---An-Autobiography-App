package com.example.system

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.data.local.MemoryEntryEntity
import com.example.data.local.MemoryType
import com.example.data.local.RembrandtRepository
import com.example.data.local.currentDayKey
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.util.Calendar

class WeeklyFinancialReportReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val repo = RembrandtRepository(context)
                val report = repo.buildWeeklyFinancialReport()
                val body = buildString {
                    appendLine("Weekly financial report")
                    appendLine("Debits: ₹${"%.2f".format(java.util.Locale.ROOT, report.totalDebits)}")
                    appendLine("Credits: ₹${"%.2f".format(java.util.Locale.ROOT, report.totalCredits)}")
                    appendLine("Transactions analysed: ${report.transactionCount}")
                    report.byPayee.forEach { (payee, amount) ->
                        appendLine("$payee — ₹${"%.2f".format(java.util.Locale.ROOT, amount)}")
                    }
                    appendLine("Based on transaction SMS captured by Rembrandt; this is not a bank statement.")
                }
                repo.saveMemory(
                    MemoryEntryEntity(
                        type = MemoryType.NOTE.name,
                        title = "Weekly financial report",
                        body = body,
                        sourceApp = "Petrichor · Weekly report",
                        dayKey = currentDayKey(),
                        createdAt = System.currentTimeMillis()
                    )
                )
                scheduleNext(context)
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        fun scheduleNext(context: Context) {
            val calendar = Calendar.getInstance().apply {
                set(Calendar.DAY_OF_WEEK, Calendar.SUNDAY)
                set(Calendar.HOUR_OF_DAY, 19)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
                if (timeInMillis <= System.currentTimeMillis()) add(Calendar.WEEK_OF_YEAR, 1)
            }
            val intent = Intent(context, WeeklyFinancialReportReceiver::class.java)
            val pending = PendingIntent.getBroadcast(
                context, 7071, intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val alarm = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            alarm.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, calendar.timeInMillis, pending)
        }
    }
}
