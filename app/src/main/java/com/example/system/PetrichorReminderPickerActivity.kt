package com.example.system

import android.app.Activity
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.os.Bundle
import android.widget.Toast
import com.example.data.local.PetrichorEventEntity
import com.example.data.local.RembrandtRepository
import java.util.Calendar
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Activity-backed date/time picker launched from the application overlay.
 * Dialogs need an Activity window token; using the application context from
 * WindowManager overlays can silently fail with BadTokenException.
 */
class PetrichorReminderPickerActivity : Activity() {
    private val activityScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val messageText = intent.getStringExtra(EXTRA_MESSAGE_TEXT).orEmpty()
        val sourceId = intent.getStringExtra(EXTRA_SOURCE_ID).orEmpty()
        val sourceApp = intent.getStringExtra(EXTRA_SOURCE_APP).orEmpty()
        val title = intent.getStringExtra(EXTRA_EVENT_TITLE).orEmpty()
            .ifBlank { messageText.lineSequence().firstOrNull().orEmpty().take(120) }
            .ifBlank { "Reminder from Rembrandt" }
        val detectedAt = intent.getLongExtra(EXTRA_DETECTED_AT, 0L)

        if (messageText.isBlank()) {
            finish()
            return
        }

        if (detectedAt > System.currentTimeMillis()) {
            saveReminder(title, messageText, sourceId, sourceApp, detectedAt)
        } else {
            showDatePicker(title, messageText, sourceId, sourceApp)
        }
    }

    private fun showDatePicker(
        title: String,
        messageText: String,
        sourceId: String,
        sourceApp: String
    ) {
        val initial = Calendar.getInstance().apply {
            add(Calendar.DAY_OF_YEAR, 1)
            set(Calendar.HOUR_OF_DAY, 9)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val picker = DatePickerDialog(
            this,
            { _, year, month, day ->
                val selected = Calendar.getInstance().apply {
                    set(Calendar.YEAR, year)
                    set(Calendar.MONTH, month)
                    set(Calendar.DAY_OF_MONTH, day)
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                }
                showTimePicker(title, messageText, sourceId, sourceApp, selected)
            },
            initial.get(Calendar.YEAR),
            initial.get(Calendar.MONTH),
            initial.get(Calendar.DAY_OF_MONTH)
        )
        picker.datePicker.minDate = System.currentTimeMillis()
        picker.setOnCancelListener { finish() }
        picker.show()
    }

    private fun showTimePicker(
        title: String,
        messageText: String,
        sourceId: String,
        sourceApp: String,
        selected: Calendar
    ) {
        TimePickerDialog(
            this,
            { _, hour, minute ->
                selected.set(Calendar.HOUR_OF_DAY, hour)
                selected.set(Calendar.MINUTE, minute)
                val triggerAt = selected.timeInMillis
                if (triggerAt <= System.currentTimeMillis()) {
                    Toast.makeText(this, "Choose a future time.", Toast.LENGTH_SHORT).show()
                    showDatePicker(title, messageText, sourceId, sourceApp)
                } else {
                    saveReminder(title, messageText, sourceId, sourceApp, triggerAt)
                }
            },
            9,
            0,
            false
        ).apply {
            setOnCancelListener { finish() }
        }.show()
    }

    private fun saveReminder(
        title: String,
        messageText: String,
        sourceId: String,
        sourceApp: String,
        triggerAt: Long
    ) {
        PetrichorReminderScheduler.schedule(
            applicationContext,
            ScheduledPetrichorReminder(
                id = UUID.randomUUID().toString(),
                title = title,
                triggerAtMillis = triggerAt
            )
        )
        activityScope.launch {
            withContext(Dispatchers.IO) {
                RembrandtRepository(applicationContext).saveConfirmedEventFromNotification(
                    sourceId = sourceId,
                    title = title,
                    details = messageText,
                    sourceApp = sourceApp,
                    startAt = triggerAt
                )
            }
            Toast.makeText(
                this@PetrichorReminderPickerActivity,
                "Reminder saved.",
                Toast.LENGTH_SHORT
            ).show()
            finish()
        }
    }

    override fun onDestroy() {
        activityScope.cancel()
        super.onDestroy()
    }

    companion object {
        const val EXTRA_MESSAGE_TEXT = "picker_message_text"
        const val EXTRA_SOURCE_ID = "picker_source_id"
        const val EXTRA_SOURCE_APP = "picker_source_app"
        const val EXTRA_EVENT_TITLE = "picker_event_title"
        const val EXTRA_DETECTED_AT = "picker_detected_at"
    }
}
