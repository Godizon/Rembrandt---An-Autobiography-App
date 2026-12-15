package com.example.system

import android.app.Service
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import com.example.MainActivity
import com.example.data.local.ChecklistItem
import com.example.data.local.MemoryEntryEntity
import com.example.data.local.MemoryType
import com.example.data.local.currentDayKey
import com.example.data.local.RembrandtRepository
import com.example.data.local.SplitMode
import com.example.domain.LocalJournalSummarizer
import java.util.UUID
import java.util.Calendar
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

object OverlayWindowHost {
    private val mainHandler = Handler(Looper.getMainLooper())
    private var windowManager: WindowManager? = null
    private var currentView: View? = null

    fun show(
        context: Context,
        intent: Intent,
        onDismissed: (() -> Unit)? = null
    ): Boolean {
        val appCtx = context.applicationContext
        if (!Settings.canDrawOverlays(appCtx)) return false
        return try {
            val wm = appCtx.getSystemService(Context.WINDOW_SERVICE) as WindowManager
            val showBlock = {
                try {
                    dismissCurrent()
                    val view = buildOverlayCard(appCtx, intent) {
                        dismissCurrent()
                        onDismissed?.invoke()
                    }
                    val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                    } else {
                        @Suppress("DEPRECATION")
                        WindowManager.LayoutParams.TYPE_PHONE
                    }
                    val kind = intent.getStringExtra(AlertDispatcher.EXTRA_ALERT_KIND).orEmpty()
                    val flagFocusable = if (kind == AlertDispatcher.KIND_UPI_PAYMENT) {
                        WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                    } else {
                        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                    }
                    val params = WindowManager.LayoutParams(
                        (appCtx.resources.displayMetrics.widthPixels * 0.92f).toInt(),
                        WindowManager.LayoutParams.WRAP_CONTENT,
                        type,
                        flagFocusable,
                        PixelFormat.TRANSLUCENT
                    ).apply {
                        gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
                        y = (48 * appCtx.resources.displayMetrics.density).toInt()
                    }
                    windowManager = wm
                    currentView = view
                    wm.addView(view, params)
                } catch (_: Exception) {
                }
            }
            if (Looper.myLooper() == Looper.getMainLooper()) {
                showBlock()
            } else {
                mainHandler.post(showBlock)
            }
            true
        } catch (_: Exception) {
            false
        }
    }

    fun dismissCurrent() {
        val view = currentView
        if (view != null) {
            try {
                windowManager?.removeView(view)
            } catch (_: Exception) {
            }
        }
        currentView = null
    }

    private fun buildOverlayCard(
        ctx: Context,
        intent: Intent,
        onClose: () -> Unit
    ): View {
        val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        fun dp(v: Int): Int = (v * ctx.resources.displayMetrics.density).toInt()

        fun styledBtn(label: String, primary: Boolean, onClick: () -> Unit): Button {
            return Button(ctx).apply {
                text = label
                isAllCaps = false
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                setTextColor(if (primary) Color.WHITE else Color.parseColor("#231C16"))
                background = GradientDrawable().apply {
                    setColor(Color.parseColor(if (primary) "#9E472A" else "#F2EAD9"))
                    cornerRadius = dp(12).toFloat()
                    if (!primary) setStroke(dp(1), Color.parseColor("#D8C9AE"))
                }
                minimumHeight = dp(40)
                setPadding(dp(10), dp(6), dp(10), dp(6))
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                setOnClickListener { onClick() }
            }
        }

        fun hRow() = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        fun spacerW(w: Int) = View(ctx).apply { layoutParams = LinearLayout.LayoutParams(dp(w), 1) }
        fun spacerH(h: Int) = View(ctx).apply { layoutParams = LinearLayout.LayoutParams(1, dp(h)) }

        // These dialogs are launched from an application-overlay window, not an Activity.
        // Give their windows the overlay type before showing so Android can attach them.
        fun showOverlayPicker(dialog: android.app.Dialog) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                dialog.window?.setType(WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY)
            } else {
                @Suppress("DEPRECATION")
                dialog.window?.setType(WindowManager.LayoutParams.TYPE_PHONE)
            }
            dialog.show()
        }

        val kind = intent.getStringExtra(AlertDispatcher.EXTRA_ALERT_KIND).orEmpty()
        val refId = intent.getStringExtra(AlertDispatcher.EXTRA_REF_ID).orEmpty()
        val title = intent.getStringExtra(AlertDispatcher.EXTRA_TITLE).orEmpty()
        val subtitle = intent.getStringExtra(AlertDispatcher.EXTRA_SUBTITLE).orEmpty()

        val card = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            val pad = dp(18)
            setPadding(pad, pad, pad, pad)
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#FAF6EE"))
                cornerRadius = dp(20).toFloat()
                setStroke(dp(1), Color.parseColor("#D8C9AE"))
            }
            elevation = dp(12).toFloat()
        }

        val headerRow = hRow()
        val badge = TextView(ctx).apply {
            text = when (kind) {
                AlertDispatcher.KIND_UPI_PAYMENT -> "REMBRANDT · UPI SPLIT"
                AlertDispatcher.KIND_PLACE_ARRIVAL -> "REMBRANDT · PLACE ARRIVAL"
                else -> "REMBRANDT · MEMORY NUDGE"
            }
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            setTextColor(Color.parseColor("#9E472A"))
            typeface = Typeface.DEFAULT_BOLD
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val closeBtn = TextView(ctx).apply {
            text = "✕"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            setTextColor(Color.parseColor("#6B5E52"))
            setPadding(dp(8), dp(2), dp(4), dp(2))
            setOnClickListener { onClose() }
        }
        headerRow.addView(badge)
        headerRow.addView(closeBtn)
        card.addView(headerRow)

        card.addView(TextView(ctx).apply {
            text = title
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
            setTextColor(Color.parseColor("#231C16"))
            typeface = Typeface.SERIF
            setPadding(0, dp(8), 0, dp(4))
        })

        card.addView(TextView(ctx).apply {
            text = subtitle
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            setTextColor(Color.parseColor("#5A4E43"))
            setPadding(0, 0, 0, dp(12))
        })

        when (kind) {
            AlertDispatcher.KIND_MISSED_REPLY -> {
                val targetPkg = intent.getStringExtra(AlertDispatcher.EXTRA_PACKAGE_NAME).orEmpty()
                val row = hRow()
                row.addView(styledBtn("Open App", primary = true) {
                    val launch = if (targetPkg.isNotBlank()) {
                        ctx.packageManager.getLaunchIntentForPackage(targetPkg)
                    } else null
                    val target = launch ?: Intent(ctx, MainActivity::class.java)
                    target.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    ctx.startActivity(target)
                    ioScope.launch {
                        RembrandtRepository(ctx).markNotificationReplied(refId)
                    }
                    onClose()
                })
                row.addView(spacerW(6))
                row.addView(styledBtn("Snooze 15m", primary = false) {
                    ioScope.launch {
                        val repo = RembrandtRepository(ctx)
                        repo.snoozeNotification(refId, System.currentTimeMillis() + 15 * 60_000L)
                        MissedReplyReceiver.schedule(
                            context = ctx,
                            notificationId = refId,
                            delayMinutes = 15,
                            ruleMode = "OVERLAY"
                        )
                    }
                    onClose()
                })
                row.addView(spacerW(6))
                row.addView(styledBtn("Replied", primary = false) {
                    ioScope.launch {
                        RembrandtRepository(ctx).markNotificationReplied(refId)
                    }
                    onClose()
                })
                card.addView(row)
            }

            AlertDispatcher.KIND_UPI_PAYMENT -> {
                val amount = intent.getDoubleExtra(AlertDispatcher.EXTRA_AMOUNT, 0.0)
                val merchant = intent.getStringExtra(AlertDispatcher.EXTRA_MERCHANT).orEmpty()
                val upiApp = intent.getStringExtra(AlertDispatcher.EXTRA_UPI_APP).orEmpty()
                var selectedPeople = 2

                val participantsInput = EditText(ctx).apply {
                    hint = "With whom? (e.g. Rohan, Maya)"
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                    setTextColor(Color.parseColor("#231C16"))
                    setHintTextColor(Color.parseColor("#8A7C6E"))
                    background = GradientDrawable().apply {
                        setColor(Color.parseColor("#FFFDF8"))
                        cornerRadius = dp(10).toFloat()
                        setStroke(dp(1), Color.parseColor("#D8C9AE"))
                    }
                    setPadding(dp(12), dp(10), dp(12), dp(10))
                }
                val sharePreview = TextView(ctx).apply {
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                    setTextColor(Color.parseColor("#3F6A4F"))
                    typeface = Typeface.DEFAULT_BOLD
                    setPadding(0, dp(6), 0, dp(8))
                }
                fun refreshPreview() {
                    val perPerson = amount / selectedPeople.coerceAtLeast(1)
                    sharePreview.text = if (selectedPeople == 1) {
                        "Just Me • ₹${LocalJournalSummarizer.formatMoney(amount)}"
                    } else {
                        "Split $selectedPeople ways • ₹${LocalJournalSummarizer.formatMoney(perPerson)} each"
                    }
                }
                refreshPreview()

                val chipsRow = hRow()
                listOf(1 to "Just Me", 2 to "2-way", 3 to "3-way", 4 to "4-way").forEachIndexed { idx, (cnt, label) ->
                    if (idx > 0) chipsRow.addView(spacerW(6))
                    chipsRow.addView(styledBtn(label, primary = false) {
                        selectedPeople = cnt
                        refreshPreview()
                    })
                }
                card.addView(chipsRow)
                card.addView(spacerH(8))
                card.addView(participantsInput)
                card.addView(sharePreview)

                val actionRow = hRow()
                actionRow.addView(styledBtn("Save Split", primary = true) {
                    val friends = participantsInput.text?.toString().orEmpty().trim()
                    ioScope.launch {
                        RembrandtRepository(ctx).saveExpenseWithMemory(
                            merchant = merchant.ifBlank { "UPI Merchant" },
                            upiApp = upiApp.ifBlank { "UPI" },
                            totalAmount = amount,
                            splitMode = if (selectedPeople > 1) SplitMode.EQUAL else SplitMode.NONE,
                            peopleCount = selectedPeople,
                            participants = friends,
                            billPhotoPath = null
                        )
                    }
                    onClose()
                })
                actionRow.addView(spacerW(8))
                actionRow.addView(styledBtn("Snap / Bill Photo", primary = false) {
                    val friends = participantsInput.text?.toString().orEmpty().trim()
                    val openApp = Intent(ctx, MainActivity::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                        putExtra(AlertDispatcher.EXTRA_ALERT_KIND, AlertDispatcher.KIND_UPI_PAYMENT)
                        putExtra(AlertDispatcher.EXTRA_AMOUNT, amount)
                        putExtra(AlertDispatcher.EXTRA_MERCHANT, merchant)
                        putExtra(AlertDispatcher.EXTRA_UPI_APP, upiApp)
                        putExtra("extra_people_count", selectedPeople)
                        putExtra("extra_participants", friends)
                    }
                    ctx.startActivity(openApp)
                    onClose()
                })
                card.addView(actionRow)
            }

            AlertDispatcher.KIND_PROACTIVE_MESSAGE -> {
                val messageText = intent.getStringExtra(AlertDispatcher.EXTRA_MESSAGE_TEXT).orEmpty()
                val reminderAt = intent.getLongExtra(AlertDispatcher.EXTRA_REMINDER_AT, 0L)
                card.addView(TextView(ctx).apply {
                    text = if (reminderAt > System.currentTimeMillis()) {
                        "Would you like me to remind you? I found a possible time in this message."
                    } else {
                        "Would you like to set a reminder for this? Choose a date and time."
                    }
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                    setTextColor(Color.parseColor("#5A4E43"))
                    setPadding(0, dp(4), 0, dp(10))
                })
                val row = hRow()
                row.addView(styledBtn("Save memory", primary = true) {
                    ioScope.launch {
                        val firstLine = messageText.lineSequence().firstOrNull().orEmpty().take(72)
                        RembrandtRepository(ctx).saveMemory(
                            MemoryEntryEntity(
                                type = MemoryType.NOTE.name,
                                title = firstLine.ifBlank { "Message from Petrichor" },
                                body = messageText,
                                sourceApp = "Petrichor · Incoming message",
                                dayKey = currentDayKey(),
                                createdAt = System.currentTimeMillis()
                            )
                        )
                    }
                    onClose()
                })
                row.addView(spacerW(6))
                row.addView(styledBtn(if (reminderAt > System.currentTimeMillis()) "Use detected time" else "Choose time", primary = true) {
                    fun pickTime(base: Calendar) {
                        val dateDialog = DatePickerDialog(
                            ctx,
                            { _, year, month, day ->
                                val selected = Calendar.getInstance().apply {
                                    set(Calendar.YEAR, year)
                                    set(Calendar.MONTH, month)
                                    set(Calendar.DAY_OF_MONTH, day)
                                }
                                val timeDialog = TimePickerDialog(
                                    ctx,
                                    { _, hour, minute ->
                                        selected.set(Calendar.HOUR_OF_DAY, hour)
                                        selected.set(Calendar.MINUTE, minute)
                                        selected.set(Calendar.SECOND, 0)
                                        selected.set(Calendar.MILLISECOND, 0)
                                        val at = selected.timeInMillis
                                        if (at > System.currentTimeMillis()) {
                                            ioScope.launch {
                                                PetrichorReminderScheduler.schedule(
                                                    ctx,
                                                    ScheduledPetrichorReminder(
                                                        id = UUID.randomUUID().toString(),
                                                        title = messageText.take(120),
                                                        triggerAtMillis = at
                                                    )
                                                )
                                            }
                                            onClose()
                                        }
                                    },
                                    base.get(Calendar.HOUR_OF_DAY),
                                    base.get(Calendar.MINUTE),
                                    false
                                )
                                showOverlayPicker(timeDialog)
                            },
                            base.get(Calendar.YEAR),
                            base.get(Calendar.MONTH),
                            base.get(Calendar.DAY_OF_MONTH)
                        )
                        showOverlayPicker(dateDialog)
                    }
                    if (reminderAt > System.currentTimeMillis()) {
                        ioScope.launch {
                            PetrichorReminderScheduler.schedule(
                                ctx,
                                ScheduledPetrichorReminder(
                                    id = UUID.randomUUID().toString(),
                                    title = messageText.take(120),
                                    triggerAtMillis = reminderAt
                                )
                            )
                        }
                        onClose()
                    } else {
                        pickTime(Calendar.getInstance().apply {
                            add(Calendar.DAY_OF_YEAR, 1)
                            set(Calendar.HOUR_OF_DAY, 9)
                            set(Calendar.MINUTE, 0)
                        })
                    }
                })
                card.addView(row)
                card.addView(spacerH(6))
                card.addView(styledBtn("Not now", primary = false) { onClose() })
            }

            AlertDispatcher.KIND_PLACE_ARRIVAL -> {
                val checklistJson = intent.getStringExtra(AlertDispatcher.EXTRA_CHECKLIST_JSON).orEmpty()
                val items = ChecklistItem.listFromJson(checklistJson)
                if (items.isNotEmpty()) {
                    items.take(5).forEach { item ->
                        card.addView(CheckBox(ctx).apply {
                            text = item.text
                            isChecked = item.done
                            setTextColor(Color.parseColor("#231C16"))
                            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                            setOnCheckedChangeListener { _, _ ->
                                ioScope.launch {
                                    RembrandtRepository(ctx).togglePlaceChecklistItem(refId, item.id)
                                }
                            }
                        })
                    }
                    card.addView(spacerH(8))
                }
                val row = hRow()
                row.addView(styledBtn("Mark Done", primary = true) {
                    ioScope.launch {
                        RembrandtRepository(ctx).setPlaceTaskActive(refId, false)
                        GeofenceManager.syncGeofences(ctx)
                    }
                    onClose()
                })
                row.addView(spacerW(8))
                row.addView(styledBtn("Open Places", primary = false) {
                    val openIntent = Intent(ctx, MainActivity::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                        putExtra(AlertDispatcher.EXTRA_ALERT_KIND, AlertDispatcher.KIND_PLACE_ARRIVAL)
                    }
                    ctx.startActivity(openIntent)
                    onClose()
                })
                card.addView(row)
            }
        }

        return card
    }
}

class RembrandtOverlayService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (!Settings.canDrawOverlays(this)) {
            stopSelf()
            return START_NOT_STICKY
        }
        val safeIntent = intent ?: run {
            stopSelf()
            return START_NOT_STICKY
        }

        val shown = OverlayWindowHost.show(this, safeIntent) {
            stopSelf()
        }
        if (!shown) stopSelf()
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        OverlayWindowHost.dismissCurrent()
        super.onDestroy()
    }
}
