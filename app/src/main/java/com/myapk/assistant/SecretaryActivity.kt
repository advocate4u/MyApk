package com.myapk.assistant

import android.app.Activity
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.CalendarContract
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.util.Calendar

/**
 * Personal secretary entry points. Sensitive communication remains in the user's chosen
 * Android app: MyAssist opens a dialer/composer/editor and never silently calls or sends.
 */
class SecretaryActivity : Activity() {
    private val ink = MyAssistDesign.INK
    private val muted = MyAssistDesign.MUTED
    private var phone: EditText? = null
    private var message: EditText? = null
    private var alarmTime: EditText? = null
    private var eventTitle: EditText? = null
    private var eventLocation: EditText? = null
    private var eventNotes: EditText? = null
    private var eventDuration: EditText? = null
    private var eventDateTimeLabel: TextView? = null
    private var selectedStart = Calendar.getInstance().apply { add(Calendar.HOUR_OF_DAY, 1); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = MyAssistDesign.PAGE
        window.navigationBarColor = MyAssistDesign.PAGE
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(8), dp(18), dp(8))
            setBackgroundColor(MyAssistDesign.PAGE)
            setOnApplyWindowInsetsListener { view, insets ->
                val bars = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R)
                    insets.getInsets(android.view.WindowInsets.Type.systemBars()) else null
                view.setPadding(
                    (bars?.left ?: insets.systemWindowInsetLeft) + dp(18),
                    (bars?.top ?: insets.systemWindowInsetTop) + dp(8),
                    (bars?.right ?: insets.systemWindowInsetRight) + dp(18),
                    (bars?.bottom ?: insets.systemWindowInsetBottom) + dp(8)
                )
                insets
            }
        }
        val content = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(2), dp(8), dp(2), dp(18)) }
        val scroll = ScrollView(this).apply { clipToPadding = false; overScrollMode = View.OVER_SCROLL_NEVER; addView(content) }
        content.addView(TextView(this).apply {
            text = "Personal secretary"; textSize = 28f; setTextColor(ink); typeface = android.graphics.Typeface.create("sans-serif", android.graphics.Typeface.BOLD)
            setTypeface(null, android.graphics.Typeface.BOLD)
            setPadding(dp(2), dp(8), dp(2), dp(4))
        })
        content.addView(TextView(this).apply {
            text = "Create reminders and meetings, set alarms, or open your phone's communication apps. Android keeps the final action under your control."
            textSize = 14f; setTextColor(muted); setPadding(dp(2), dp(8), dp(2), dp(16)); setLineSpacing(dp(3).toFloat(), 1f)
        })

        section(content, "Calls & messages")
        phone = field(content, "Phone number")
        content.addView(action("Open dialer") { dial() })
        message = field(content, "SMS message (optional)", 3)
        content.addView(action("Open SMS composer") { composeSms() })
        content.addView(action("Open messaging app / inbox") {
            launch(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_MESSAGING), "No messaging app is available.")
        })
        content.addView(TextView(this).apply {
            text = "Privacy: MyAssist does not read SMS or call logs. Calls and messages are handed to Android's dialer or messaging app; you review and complete them there."
            textSize = 12f; setTextColor(muted); setPadding(0, dp(4), 0, dp(12))
        })

        section(content, "Calendar & reminders")
        eventTitle = field(content, "Meeting / reminder title")
        eventLocation = field(content, "Location (optional)")
        eventNotes = field(content, "Notes (optional)", 3)
        eventDuration = field(content, "Duration in minutes (5–1440; default 60)")
        eventDuration?.setText("60")
        eventDuration?.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = updateEventDateTimeLabel()
            override fun afterTextChanged(s: android.text.Editable?) = Unit
        })
        content.addView(action("Choose date and time") { chooseEventDateTime() })
        eventDateTimeLabel = TextView(this).apply {
            textSize = 13f
            setTextColor(ink)
            setPadding(dp(12), dp(8), dp(12), dp(8))
            background = MyAssistDesign.cardBackground(this@SecretaryActivity)
        }
        content.addView(eventDateTimeLabel)
        updateEventDateTimeLabel()
        content.addView(action("Create calendar event / reminder") { createCalendarEvent() })
        content.addView(action("Open calendar") {
            launch(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_CALENDAR), "No calendar app is available.")
        })

        section(content, "Alarms")
        alarmTime = field(content, "Alarm time (24-hour HH:mm, e.g. 07:30)")
        content.addView(action("Set alarm") { setAlarm() })
        content.addView(TextView(this).apply {
            text = "Android may show a confirmation screen. MyAssist does not silently send messages, place calls, or alter alarms without the system app."
            textSize = 12f; setTextColor(muted); setPadding(0, dp(12), 0, dp(12))
        })
        val footer = LinearLayout(this).apply { gravity = Gravity.CENTER; setPadding(dp(8), dp(6), dp(8), dp(8)) }
        footer.addView(action("← Back to MyAssist") { finish() })
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        root.addView(footer)
        setContentView(root)
        root.requestApplyInsets()
        window.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        intent.getStringExtra(EXTRA_INITIAL_INSTRUCTION)?.takeIf { it.isNotBlank() }?.let { instruction ->
            val parsed = SecretaryInstructionParser.parse(instruction)
            eventTitle?.setText(parsed.title)
            if (parsed.dayOffset != null || parsed.hourOfDay != null) {
                val now = Calendar.getInstance()
                selectedStart = (now.clone() as Calendar).apply {
                    if (parsed.dayOffset != null) add(Calendar.DAY_OF_YEAR, parsed.dayOffset)
                    if (parsed.hourOfDay != null) {
                        set(Calendar.HOUR_OF_DAY, parsed.hourOfDay)
                        set(Calendar.MINUTE, parsed.minute ?: 0)
                        set(Calendar.SECOND, 0)
                        set(Calendar.MILLISECOND, 0)
                        if (parsed.dayOffset == null && timeInMillis <= now.timeInMillis) add(Calendar.DAY_OF_YEAR, 1)
                    } else {
                        add(Calendar.HOUR_OF_DAY, 1)
                        set(Calendar.MINUTE, 0)
                        set(Calendar.SECOND, 0)
                        set(Calendar.MILLISECOND, 0)
                    }
                }
            }
            updateEventDateTimeLabel()
            val detected = buildList {
                if (parsed.dayOffset != null) add(if (parsed.dayOffset == 1) "tomorrow" else "today")
                if (parsed.hourOfDay != null) add(String.format(java.util.Locale.getDefault(), "%02d:%02d", parsed.hourOfDay, parsed.minute ?: 0))
            }
            toast(if (detected.isEmpty()) "Instruction received. Review the title and choose the date and time."
                else "Detected ${detected.joinToString(" at ")}. Review the title and date/time before creating it.")
        }
    }

    private fun section(parent: LinearLayout, title: String) {
        val header = TextView(this).apply {
            text = title
            textSize = 12f
            letterSpacing = 0.06f
            setTextColor(MyAssistDesign.ACCENT)
            setTypeface(android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL))
            setPadding(dp(16), dp(14), dp(16), dp(14))
            background = MyAssistDesign.cardBackground(this@SecretaryActivity)
        }
        parent.addView(header, LinearLayout.LayoutParams(-1, -2).apply {
            topMargin = dp(14)
            bottomMargin = dp(8)
        })
    }

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density + 0.5f).toInt()

    private fun field(parent: LinearLayout, hintText: String, lines: Int = 1): EditText {
        val edit = EditText(this).apply {
            hint = hintText; textSize = 15f; minLines = lines; maxLines = if (lines == 1) 2 else 5
            setPadding(dp(14), dp(12), dp(14), dp(12)); setBackgroundColor(android.graphics.Color.WHITE)
        }
        edit.background = MyAssistDesign.fieldBackground(this)
        edit.setTextColor(ink)
        edit.setHintTextColor(0xff8996a8.toInt())
        parent.addView(edit, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(5); bottomMargin = dp(7) })
        return edit
    }

    private fun action(label: String, run: () -> Unit): Button = Button(this).apply {
        text = label; isAllCaps = false; textSize = 14f
        typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL)
        setTextColor(MyAssistDesign.ACCENT)
        background = MyAssistDesign.ripple(this@SecretaryActivity, MyAssistDesign.buttonBackground(this@SecretaryActivity))
        minHeight = dp(52); elevation = dp(1).toFloat(); setPadding(dp(16), dp(10), dp(16), dp(10))
        layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(4); bottomMargin = dp(4) }
        setOnClickListener { run() }
    }

    private fun dial() {
        val number = phone?.text?.toString()?.trim().orEmpty()
        if (number.isBlank()) { toast("Enter a phone number first."); return }
        launch(Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + Uri.encode(number))), "The phone dialer is unavailable.")
    }

    private fun composeSms() {
        val number = phone?.text?.toString()?.trim().orEmpty()
        val body = message?.text?.toString().orEmpty()
        val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:" + Uri.encode(number)))
            .putExtra("sms_body", body)
        launch(intent, "No SMS composer is available.")
    }

    private fun chooseEventDateTime() {
        val now = selectedStart
        DatePickerDialog(this, { _, year, month, day ->
            TimePickerDialog(this, { _, hour, minute ->
                selectedStart.set(year, month, day, hour, minute, 0)
                selectedStart.set(Calendar.SECOND, 0)
                selectedStart.set(Calendar.MILLISECOND, 0)
                updateEventDateTimeLabel()
                toast("Event time updated.")
            }, now.get(Calendar.HOUR_OF_DAY), now.get(Calendar.MINUTE), true).show()
        }, now.get(Calendar.YEAR), now.get(Calendar.MONTH), now.get(Calendar.DAY_OF_MONTH)).show()
    }

    private fun createCalendarEvent() {
        val title = eventTitle?.text?.toString()?.trim().orEmpty()
        if (title.isBlank()) { toast("Enter a meeting or reminder title."); return }
        val begin = selectedStart.timeInMillis
        if (begin < System.currentTimeMillis()) {
            toast("Choose a future date and time for this event.")
            return
        }
        val durationMinutes = eventDuration?.text?.toString()?.trim()?.toIntOrNull()
        if (durationMinutes == null || durationMinutes !in 5..1440) {
            toast("Enter a duration between 5 and 1440 minutes.")
            return
        }
        val end = begin + durationMinutes * 60_000L
        val intent = Intent(Intent.ACTION_INSERT).setData(CalendarContract.Events.CONTENT_URI)
            .putExtra(CalendarContract.Events.TITLE, title)
            .putExtra(CalendarContract.Events.EVENT_LOCATION, eventLocation?.text?.toString().orEmpty())
            .putExtra(CalendarContract.Events.DESCRIPTION, eventNotes?.text?.toString().orEmpty())
            .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, begin)
            .putExtra(CalendarContract.EXTRA_EVENT_END_TIME, end)
        launch(intent, "No calendar app can create this event.")
    }

    private fun updateEventDateTimeLabel() {
        val startText = android.text.format.DateFormat.format("EEE, dd MMM yyyy • HH:mm", selectedStart)
        val minutes = eventDuration?.text?.toString()?.toIntOrNull()?.takeIf { it in 5..1440 }
        val durationText = minutes?.let { "$it min" } ?: "Enter 5–1440 min"
        val endText = minutes?.let {
            val end = (selectedStart.clone() as Calendar).apply { add(Calendar.MINUTE, it) }
            android.text.format.DateFormat.format("EEE, dd MMM yyyy • HH:mm", end)
        } ?: "—"
        eventDateTimeLabel?.text = "Start: $startText\nEnd: $endText\nDuration: $durationText"
    }

    private fun setAlarm() {
        val raw = alarmTime?.text?.toString()?.trim().orEmpty()
        val match = Regex("^(\\d{1,2}):(\\d{2})$").matchEntire(raw)
        val hour = match?.groupValues?.get(1)?.toIntOrNull()
        val minute = match?.groupValues?.get(2)?.toIntOrNull()
        if (hour == null || minute == null || hour !in 0..23 || minute !in 0..59) {
            toast("Enter alarm time in 24-hour HH:mm format, for example 07:30."); return
        }
        val label = eventTitle?.text?.toString()?.trim().orEmpty().ifBlank { "MyAssist reminder" }
        val intent = Intent(android.provider.AlarmClock.ACTION_SET_ALARM)
            .putExtra(android.provider.AlarmClock.EXTRA_HOUR, hour)
            .putExtra(android.provider.AlarmClock.EXTRA_MINUTES, minute)
            .putExtra(android.provider.AlarmClock.EXTRA_MESSAGE, label)
            .putExtra(android.provider.AlarmClock.EXTRA_SKIP_UI, false)
        launch(intent, "No alarm app is available.")
    }

    private fun launch(intent: Intent, failure: String) {
        try { startActivity(intent) } catch (_: ActivityNotFoundException) { toast(failure) }
        catch (_: SecurityException) { toast("Android blocked this action. Use the phone's system app.") }
    }

    private fun toast(value: String) = Toast.makeText(this, value, Toast.LENGTH_LONG).show()

    companion object {
        const val EXTRA_INITIAL_INSTRUCTION = "com.myapk.assistant.INITIAL_SECRETARY_INSTRUCTION"
    }
}
