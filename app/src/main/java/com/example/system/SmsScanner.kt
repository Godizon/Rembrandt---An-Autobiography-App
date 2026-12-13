package com.example.system

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.Telephony
import androidx.core.content.ContextCompat
import com.example.data.local.SmsRecordEntity
import com.example.domain.SmsCategorizer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object SmsScanner {

    private const val MAX_MESSAGES = 1500
    private const val LOOKBACK_DAYS = 180L

    fun hasReadSmsPermission(context: Context): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_SMS
        ) == PackageManager.PERMISSION_GRANTED
    }

    suspend fun scanInbox(context: Context): List<SmsRecordEntity> = withContext(Dispatchers.IO) {
        if (!hasReadSmsPermission(context)) return@withContext emptyList()

        val cutoffMillis = System.currentTimeMillis() - LOOKBACK_DAYS * 86_400_000L
        val projection = arrayOf(
            Telephony.Sms.ADDRESS,
            Telephony.Sms.BODY,
            Telephony.Sms.DATE
        )
        val selection = "${Telephony.Sms.DATE} >= ?"
        val selectionArgs = arrayOf(cutoffMillis.toString())
        val sortOrder = "${Telephony.Sms.DATE} DESC"

        val results = mutableListOf<SmsRecordEntity>()
        context.contentResolver.query(
            Telephony.Sms.Inbox.CONTENT_URI,
            projection,
            selection,
            selectionArgs,
            sortOrder
        )?.use { cursor ->
            val addressIdx = cursor.getColumnIndex(Telephony.Sms.ADDRESS)
            val bodyIdx = cursor.getColumnIndex(Telephony.Sms.BODY)
            val dateIdx = cursor.getColumnIndex(Telephony.Sms.DATE)

            var count = 0
            while (cursor.moveToNext() && count < MAX_MESSAGES) {
                val address = if (addressIdx >= 0) cursor.getString(addressIdx).orEmpty() else ""
                val body = if (bodyIdx >= 0) cursor.getString(bodyIdx).orEmpty() else ""
                val date = if (dateIdx >= 0) cursor.getLong(dateIdx) else System.currentTimeMillis()
                if (body.isNotBlank()) {
                    results.add(
                        SmsCategorizer.classify(
                            address = address,
                            body = body,
                            timestamp = date
                        )
                    )
                    count++
                }
            }
        }
        results
    }
}
