package com.example.system

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.local.DeliveryMode
import com.example.domain.LocalJournalSummarizer

object AlertDispatcher {

    const val CHANNEL_URGENT = "rembrandt_urgent_alerts"
    const val CHANNEL_ALARM = "rembrandt_alarm_alerts"
    const val CHANNEL_DIGEST = "rembrandt_evening_digest"

    const val EXTRA_ALERT_KIND = "extra_alert_kind"
    const val EXTRA_TITLE = "extra_title"
    const val EXTRA_SUBTITLE = "extra_subtitle"
    const val EXTRA_REF_ID = "extra_ref_id"
    const val EXTRA_AMOUNT = "extra_amount"
    const val EXTRA_MERCHANT = "extra_merchant"
    const val EXTRA_UPI_APP = "extra_upi_app"
    const val EXTRA_PACKAGE_NAME = "extra_package_name"
    const val EXTRA_CHECKLIST_JSON = "extra_checklist_json"
    const val EXTRA_MESSAGE_TIMESTAMP = "extra_message_timestamp"

    const val KIND_MISSED_REPLY = "MISSED_REPLY"
    const val KIND_UPI_PAYMENT = "UPI_PAYMENT"
    const val KIND_PLACE_ARRIVAL = "PLACE_ARRIVAL"
    const val KIND_PROACTIVE_MESSAGE = "PROACTIVE_MESSAGE"
    const val EXTRA_MESSAGE_TEXT = "extra_message_text"
    const val EXTRA_REMINDER_AT = "extra_reminder_at"

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        val urgent = NotificationChannel(
            CHANNEL_URGENT,
            "Memory Nudges & Splits",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Missed reply nudges, UPI split prompts, and place arrival cards"
            enableVibration(true)
        }

        val alarmSound = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        val alarm = NotificationChannel(
            CHANNEL_ALARM,
            "Place & Reply Alarms",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Audible alarm chimes for high-priority reminders"
            enableVibration(true)
            setSound(
                alarmSound,
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            )
        }

        val digest = NotificationChannel(
            CHANNEL_DIGEST,
            "Evening Daily Journal",
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "End-of-day local summary of notifications and memories"
        }

        nm.createNotificationChannel(urgent)
        nm.createNotificationChannel(alarm)
        nm.createNotificationChannel(digest)
    }

    fun triggerMissedReplyAlert(
        context: Context,
        notificationId: String,
        sender: String,
        appLabel: String,
        packageName: String,
        preview: String,
        delayMinutes: Int,
        mode: DeliveryMode,
        messageTimestamp: Long = System.currentTimeMillis() - delayMinutes.coerceAtLeast(0) * 60_000L
    ) {
        ensureChannels(context)
        val title = "$sender messaged you ${delayMinutes}m ago"
        val subtitle = "$appLabel • ${preview.take(120)}"

        applyAlertSignals(context, mode)
        if (mode.overlay) {
            val shown = startOverlay(
                context = context,
                kind = KIND_MISSED_REPLY,
                refId = notificationId,
                title = title,
                subtitle = subtitle,
                packageName = packageName,
                messageTimestamp = messageTimestamp
            )
            if (shown) return
        }

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPi = PendingIntent.getActivity(
            context,
            notificationId.hashCode(),
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val repliedPi = OverlayActionReceiver.pendingIntent(
            context,
            OverlayActionReceiver.ACTION_MARK_REPLIED,
            notificationId,
            notificationId.hashCode() + 1
        )
        val snoozePi = OverlayActionReceiver.pendingIntent(
            context,
            OverlayActionReceiver.ACTION_SNOOZE_REPLY,
            notificationId,
            notificationId.hashCode() + 2
        )

        val channel = if (mode == DeliveryMode.ALARM) CHANNEL_ALARM else CHANNEL_URGENT
        val builder = NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(subtitle)
            .setStyle(NotificationCompat.BigTextStyle().bigText(subtitle))
            .setWhen(messageTimestamp)
            .setUsesChronometer(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(contentPi)
            .addAction(0, "Mark Replied", repliedPi)
            .addAction(0, "Snooze 15m", snoozePi)

        notifyIfPermitted(context, notificationId.hashCode(), builder.build())
    }

    fun triggerUpiAlert(
        context: Context,
        notifId: String,
        amount: Double,
        merchant: String,
        upiApp: String,
        mode: DeliveryMode
    ) {
        ensureChannels(context)
        val formatted = LocalJournalSummarizer.formatMoney(amount)
        val title = "Paid ₹$formatted to $merchant"
        val subtitle = "via $upiApp • Split this payment or attach a bill photo?"

        if (mode == DeliveryMode.OVERLAY && Settings.canDrawOverlays(context)) {
            val shown = startOverlay(
                context = context,
                kind = KIND_UPI_PAYMENT,
                refId = notifId,
                title = title,
                subtitle = subtitle,
                amount = amount,
                merchant = merchant,
                upiApp = upiApp
            )
            if (shown) return
        }

        if (mode == DeliveryMode.ALARM) {
            applyAlertSignals(context, mode)
        }

        val splitIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_ALERT_KIND, KIND_UPI_PAYMENT)
            putExtra(EXTRA_AMOUNT, amount)
            putExtra(EXTRA_MERCHANT, merchant)
            putExtra(EXTRA_UPI_APP, upiApp)
        }
        val contentPi = PendingIntent.getActivity(
            context,
            notifId.hashCode(),
            splitIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val justMePi = OverlayActionReceiver.upiQuickSavePendingIntent(
            context, notifId, amount, merchant, upiApp, peopleCount = 1, requestCode = notifId.hashCode() + 10
        )
        val splitTwoPi = OverlayActionReceiver.upiQuickSavePendingIntent(
            context, notifId, amount, merchant, upiApp, peopleCount = 2, requestCode = notifId.hashCode() + 11
        )

        val channel = if (mode == DeliveryMode.ALARM) CHANNEL_ALARM else CHANNEL_URGENT
        val builder = NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(subtitle)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(contentPi)
            .addAction(0, "Just Me", justMePi)
            .addAction(0, "Split 2-way", splitTwoPi)
            .addAction(0, "Add Bill Photo", contentPi)

        notifyIfPermitted(context, notifId.hashCode(), builder.build())
    }

    fun triggerPlaceAlert(
        context: Context,
        taskId: String,
        placeName: String,
        title: String,
        checklistJson: String,
        mode: DeliveryMode
    ) {
        ensureChannels(context)
        val header = "Arrived at $placeName"
        if (mode == DeliveryMode.OVERLAY && Settings.canDrawOverlays(context)) {
            val shown = startOverlay(
                context = context,
                kind = KIND_PLACE_ARRIVAL,
                refId = taskId,
                title = header,
                subtitle = title,
                checklistJson = checklistJson
            )
            if (shown) return
        }

        if (mode == DeliveryMode.ALARM) {
            applyAlertSignals(context, mode)
        }

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_ALERT_KIND, KIND_PLACE_ARRIVAL)
            putExtra(EXTRA_REF_ID, taskId)
        }
        val contentPi = PendingIntent.getActivity(
            context,
            taskId.hashCode(),
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val donePi = OverlayActionReceiver.pendingIntent(
            context,
            OverlayActionReceiver.ACTION_COMPLETE_PLACE_TASK,
            taskId,
            taskId.hashCode() + 21
        )

        val channel = if (mode == DeliveryMode.ALARM) CHANNEL_ALARM else CHANNEL_URGENT
        val builder = NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(header)
            .setContentText(title)
            .setStyle(NotificationCompat.BigTextStyle().bigText(title))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setAutoCancel(true)
            .setContentIntent(contentPi)
            .addAction(0, "Done", donePi)

        notifyIfPermitted(context, taskId.hashCode(), builder.build())
    }

    fun triggerProactiveMessagePrompt(
        context: Context,
        refId: String,
        appLabel: String,
        sender: String,
        messageText: String,
        reminderAtMillis: Long?
    ) {
        ensureChannels(context)
        val title = "Petrichor noticed a possible plan"
        val subtitle = "$appLabel · $sender\n$messageText"
        if (Settings.canDrawOverlays(context)) {
            val intent = Intent(context, RembrandtOverlayService::class.java).apply {
                putExtra(EXTRA_ALERT_KIND, KIND_PROACTIVE_MESSAGE)
                putExtra(EXTRA_REF_ID, refId)
                putExtra(EXTRA_TITLE, title)
                putExtra(EXTRA_SUBTITLE, subtitle)
                putExtra(EXTRA_MESSAGE_TEXT, messageText)
                putExtra(EXTRA_REMINDER_AT, reminderAtMillis ?: 0L)
            }
            val shown = try {
                context.startService(intent)
                true
            } catch (_: Exception) {
                OverlayWindowHost.show(context, intent)
            }
            if (shown) return
        }
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pi = PendingIntent.getActivity(context, refId.hashCode(), openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val builder = NotificationCompat.Builder(context, CHANNEL_URGENT)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText("$appLabel · $sender")
            .setStyle(NotificationCompat.BigTextStyle().bigText(subtitle))
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(pi)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
        notifyIfPermitted(context, refId.hashCode(), builder.build())
    }

    fun postEveningDigestNotification(context: Context, headline: String, narrative: String) {
        ensureChannels(context)
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pi = PendingIntent.getActivity(
            context,
            4040,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_DIGEST)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("Your Evening Rembrandt Digest")
            .setContentText(headline)
            .setStyle(NotificationCompat.BigTextStyle().bigText("$headline\n$narrative"))
            .setAutoCancel(true)
            .setContentIntent(pi)
            .build()

        notifyIfPermitted(context, 4040, notification)
    }

    fun postMorningBriefingNotification(context: Context, headline: String, narrative: String) {
        ensureChannels(context)
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pi = PendingIntent.getActivity(
            context,
            7073,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_DIGEST)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("Your Morning Rembrandt Briefing")
            .setContentText(headline)
            .setStyle(NotificationCompat.BigTextStyle().bigText("$headline\n$narrative"))
            .setAutoCancel(true)
            .setContentIntent(pi)
            .build()
        notifyIfPermitted(context, 7073, notification)
    }

    private fun startOverlay(
        context: Context,
        kind: String,
        refId: String,
        title: String,
        subtitle: String,
        amount: Double = 0.0,
        merchant: String = "",
        upiApp: String = "",
        packageName: String = "",
        checklistJson: String = "[]",
        messageTimestamp: Long = 0L
    ): Boolean {
        val intent = Intent(context, RembrandtOverlayService::class.java).apply {
            putExtra(EXTRA_ALERT_KIND, kind)
            putExtra(EXTRA_REF_ID, refId)
            putExtra(EXTRA_TITLE, title)
            putExtra(EXTRA_SUBTITLE, subtitle)
            putExtra(EXTRA_AMOUNT, amount)
            putExtra(EXTRA_MERCHANT, merchant)
            putExtra(EXTRA_UPI_APP, upiApp)
            putExtra(EXTRA_PACKAGE_NAME, packageName)
            putExtra(EXTRA_CHECKLIST_JSON, checklistJson)
            putExtra(EXTRA_MESSAGE_TIMESTAMP, messageTimestamp)
        }
        return try {
            context.startService(intent)
            true
        } catch (_: Exception) {
            // Android 8+ blocks background startService() from BroadcastReceivers; draw via WindowManager host on main looper
            OverlayWindowHost.show(context, intent)
        }
    }

    private fun notifyIfPermitted(context: Context, id: Int, notification: android.app.Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }
        NotificationManagerCompat.from(context).notify(id, notification)
    }

    private fun applyAlertSignals(context: Context, mode: DeliveryMode) {
        if (mode.sound) {
            runCatching {
                val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                    ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                RingtoneManager.getRingtone(context, uri)?.play()
            }
        }
        if (mode.vibration) {
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
                    vm.defaultVibrator.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 220, 140, 260), -1))
                } else {
                    @Suppress("DEPRECATION")
                    val v = context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
                    @Suppress("DEPRECATION")
                    v.vibrate(longArrayOf(0, 220, 140, 260), -1)
                }
            }
        }
    }
}
