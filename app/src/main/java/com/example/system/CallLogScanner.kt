package com.example.system

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.CallLog
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Date

data class CallLogRecord(
    val cachedName: String,
    val number: String,
    val type: Int,
    val timestamp: Long,
    val durationSeconds: Long
) {
    val directionLabel: String
        get() = when (type) {
            CallLog.Calls.INCOMING_TYPE -> "Incoming"
            CallLog.Calls.OUTGOING_TYPE -> "Outgoing"
            CallLog.Calls.MISSED_TYPE -> "Missed"
            CallLog.Calls.REJECTED_TYPE -> "Rejected"
            else -> "Other"
        }
}

object CallLogScanner {
    fun hasPermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALL_LOG) ==
            PackageManager.PERMISSION_GRANTED

    suspend fun readRecent(context: Context, limit: Int = 500): List<CallLogRecord> =
        withContext(Dispatchers.IO) {
            if (!hasPermission(context)) return@withContext emptyList()
            val projection = arrayOf(
                CallLog.Calls.CACHED_NAME,
                CallLog.Calls.NUMBER,
                CallLog.Calls.TYPE,
                CallLog.Calls.DATE,
                CallLog.Calls.DURATION
            )
            val results = mutableListOf<CallLogRecord>()
            context.contentResolver.query(
                CallLog.Calls.CONTENT_URI,
                projection,
                null,
                null,
                "${CallLog.Calls.DATE} DESC"
            )?.use { cursor ->
                val nameIndex = cursor.getColumnIndex(CallLog.Calls.CACHED_NAME)
                val numberIndex = cursor.getColumnIndex(CallLog.Calls.NUMBER)
                val typeIndex = cursor.getColumnIndex(CallLog.Calls.TYPE)
                val dateIndex = cursor.getColumnIndex(CallLog.Calls.DATE)
                val durationIndex = cursor.getColumnIndex(CallLog.Calls.DURATION)
                while (cursor.moveToNext() && results.size < limit) {
                    val number = if (numberIndex >= 0) cursor.getString(numberIndex).orEmpty() else ""
                    val date = if (dateIndex >= 0) cursor.getLong(dateIndex) else 0L
                    if (number.isBlank() || date <= 0L) continue
                    results += CallLogRecord(
                        cachedName = if (nameIndex >= 0) cursor.getString(nameIndex).orEmpty() else "",
                        number = number,
                        type = if (typeIndex >= 0) cursor.getInt(typeIndex) else CallLog.Calls.MISSED_TYPE,
                        timestamp = date,
                        durationSeconds = if (durationIndex >= 0) cursor.getLong(durationIndex) else 0L
                    )
                }
            }
            results
        }
}
