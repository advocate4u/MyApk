package com.myapk.assistant

import android.app.*
import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.view.Gravity
import android.view.MotionEvent
import android.view.WindowManager
import android.content.BroadcastReceiver
import android.content.IntentFilter
import androidx.core.content.ContextCompat
import android.widget.LinearLayout
import android.widget.TextView
import com.myapk.assistant.core.config.AssistantSettings

class EdgeHandleService : Service() {
    private var windowManager: WindowManager? = null
    private var handle: TextView? = null
    private var panel: android.view.View? = null
    private var handleParams: WindowManager.LayoutParams? = null
    private var panelParams: WindowManager.LayoutParams? = null
    private var startX = 0
    private var startY = 0
    private var touchX = 0f
    private var touchY = 0f
    private var dragged = false
    private var keyboardVisible = false
    private val keyboardReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action != ACTION_KEYBOARD_VISIBILITY_CHANGED) return
            keyboardVisible = intent.getBooleanExtra(EXTRA_KEYBOARD_VISIBLE, false)
            if (keyboardVisible) showHandle() else {
                removePanel()
                removeHandle()
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        val notification = if (Build.VERSION.SDK_INT >= 26) {
            Notification.Builder(this, CHANNEL).setContentTitle("MyAssist is ready")
                .setContentText("Tap the floating A to open quick actions.")
                .setSmallIcon(android.R.drawable.ic_dialog_info).setOngoing(true).build()
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this).setContentTitle("MyAssist is ready")
                .setContentText("Tap the floating A to open quick actions.")
                .setSmallIcon(android.R.drawable.ic_dialog_info).setOngoing(true).build()
        }
        startForeground(NOTIFICATION_ID, notification)
        val filter = IntentFilter(ACTION_KEYBOARD_VISIBILITY_CHANGED)
        ContextCompat.registerReceiver(
            this,
            keyboardReceiver,
            filter,
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        // Ask the accessibility service for its current state; its initial callback may
        // have happened before this receiver was registered.
        sendBroadcast(Intent(ACTION_QUERY_KEYBOARD_VISIBILITY).setPackage(packageName))
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            val settings = AssistantSettings.load(this)
            AssistantSettings.save(this, settings.copy(edgeEnabled = false, floatingEnabled = false))
            removePanel()
            removeHandle()
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }
        val settings = AssistantSettings.load(this)
        if (!settings.edgeEnabled) AssistantSettings.save(this, settings.copy(edgeEnabled = true))
        // The accessibility service controls bubble visibility. The panel is never auto-expanded.
        if (keyboardVisible) showHandle()
        return START_STICKY
    }

    private fun showHandle() {
        if (handle != null || !android.provider.Settings.canDrawOverlays(this)) return
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        val settings = AssistantSettings.load(this)
        val size = (settings.floatingSizeDp * resources.displayMetrics.density).toInt()
        val view = TextView(this).apply {
            text = "A"
            textSize = 18f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            contentDescription = "MyAssist floating assistant. Tap to open quick actions."
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.rgb(28, 65, 110))
            }
            alpha = settings.floatingOpacity / 100f
            elevation = 8f
        }
        val params = WindowManager.LayoutParams(
            size, size,
            if (Build.VERSION.SDK_INT >= 26) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY else WindowManager.LayoutParams.TYPE_PHONE,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.END
            x = settings.floatingPositionX.coerceIn(0, (resources.displayMetrics.widthPixels - size).coerceAtLeast(0))
            y = settings.floatingPositionY.coerceIn(0, (resources.displayMetrics.heightPixels - size).coerceAtLeast(0))
        }
        view.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    dragged = false
                    startX = params.x
                    startY = params.y
                    touchX = event.rawX
                    touchY = event.rawY
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - touchX).toInt()
                    val dy = (event.rawY - touchY).toInt()
                    if (kotlin.math.abs(dx) > 8 || kotlin.math.abs(dy) > 8) dragged = true
                    val metrics = resources.displayMetrics
                    params.x = (startX - dx).coerceIn(0, (metrics.widthPixels - view.width).coerceAtLeast(0))
                    params.y = (startY + dy).coerceIn(0, (metrics.heightPixels - view.height).coerceAtLeast(0))
                    windowManager?.updateViewLayout(view, params)
                    panelParams?.let { p ->
                        p.y = params.y
                        runCatching { windowManager?.updateViewLayout(panel, p) }
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (dragged) {
                        val latest = AssistantSettings.load(this)
                        AssistantSettings.save(this, latest.copy(
                            floatingPositionX = params.x.coerceAtLeast(0),
                            floatingPositionY = params.y.coerceAtLeast(0)
                        ))
                    } else {
                        togglePanel()
                    }
                    true
                }
                else -> false
            }
        }
        try {
            windowManager?.addView(view, params)
            handle = view
            handleParams = params
        } catch (_: Exception) {
            handle = null
        }
    }

    private fun togglePanel() {
        if (panel != null) {
            removePanel()
            return
        }
        val settings = AssistantSettings.load(this)
        if (!settings.floatingPanelEnabled) {
            openAssistant()
            return
        }
        val density = resources.displayMetrics.density
        fun dp(value: Int) = (value * density).toInt()
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(14), dp(14), dp(12))
            background = GradientDrawable().apply {
                setColor(Color.argb(250, 255, 255, 255))
                cornerRadius = dp(22).toFloat()
                setStroke(dp(1), Color.rgb(218, 228, 240))
            }
            elevation = dp(12).toFloat()
        }
        card.addView(TextView(this).apply {
            text = "MyAssist"
            textSize = 18f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.rgb(25, 45, 75))
            contentDescription = "MyAssist quick actions"
        })
        card.addView(TextView(this).apply {
            text = "Your private quick actions"
            textSize = 12f
            setTextColor(Color.rgb(103, 119, 140))
            setPadding(0, dp(2), 0, dp(12))
        })
        val quickGrid = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        fun gridRow(vararg entries: Pair<String, () -> Unit>) {
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            entries.forEachIndexed { index, entry ->
                row.addView(action(entry.first, entry.first, entry.second), LinearLayout.LayoutParams(0, dp(64), 1f).apply {
                    if (index > 0) leftMargin = dp(5)
                    rightMargin = dp(5)
                    bottomMargin = dp(6)
                })
            }
            quickGrid.addView(row)
        }
        gridRow(
            "🎙  Voice" to { removePanel(); openAssistant(ACTION_DICTATE) },
            "⌨  Type" to { removePanel(); openAssistant() },
            "📄  Draft" to { removePanel(); openAssistant() }
        )
        gridRow(
            "▤  Search" to { removePanel(); startActivity(Intent(this, MainActivity::class.java).putExtra("myassist_open_tab", "Knowledge").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)) },
            "🔔  Remind" to { removePanel(); startActivity(Intent(this, SecretaryActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) },
            "⚙  Settings" to { removePanel(); startActivity(Intent(this, MainActivity::class.java).putExtra("myassist_open_tab", "Settings").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)) }
        )
        card.addView(quickGrid)
        card.addView(action("📋  Clipboard helper", "Open MyAssist clipboard tools") {
            removePanel()
            openAssistant(ACTION_CLIPBOARD)
        })
        card.addView(action("📅  Personal secretary", "Open calls, messages, calendar and alarm tools") {
            removePanel()
            startActivity(Intent(this, SecretaryActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        })
        card.addView(action("▤  Knowledge Studio", "Open your local document library") {
            removePanel()
            startActivity(Intent(this, MainActivity::class.java).putExtra("myassist_open_tab", "Knowledge")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP))
        })
        card.addView(action("⚙  Phone controls", "Open Bluetooth, Wi-Fi, flashlight and device controls") {
            removePanel()
            startActivity(Intent(this, PhoneControlActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        })
        card.addView(TextView(this).apply {
            text = "Close"
            textSize = 13f
            gravity = Gravity.END
            setTextColor(Color.rgb(35, 75, 125))
            setPadding(0, dp(10), 0, dp(2))
            contentDescription = "Close MyAssist quick actions"
            setOnClickListener { removePanel() }
        })
        card.measure(
            android.view.View.MeasureSpec.makeMeasureSpec(dp(268), android.view.View.MeasureSpec.AT_MOST),
            android.view.View.MeasureSpec.makeMeasureSpec(resources.displayMetrics.heightPixels, android.view.View.MeasureSpec.AT_MOST)
        )
        val maxPanelHeight = (resources.displayMetrics.heightPixels * 0.72f).toInt().coerceAtLeast(dp(180))
        val panelHeight = card.measuredHeight.coerceAtMost(maxPanelHeight)
        val scrollPanel = android.widget.ScrollView(this).apply {
            isFillViewport = false
            clipToPadding = false
            addView(card, android.view.ViewGroup.LayoutParams(-1, -2))
        }
        val params = WindowManager.LayoutParams(
            dp(268), panelHeight,
            if (Build.VERSION.SDK_INT >= 26) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY else WindowManager.LayoutParams.TYPE_PHONE,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.END
            x = dp(8 + settings.floatingSizeDp)
            y = (handleParams?.y ?: dp(420)).coerceIn(
                0, (resources.displayMetrics.heightPixels - panelHeight).coerceAtLeast(0)
            )
        }
        try {
            windowManager?.addView(scrollPanel, params)
            panel = scrollPanel
            panelParams = params
        } catch (_: Exception) {
            panel = null
            panelParams = null
            openAssistant()
        }
    }

    private fun action(label: String, description: String, click: () -> Unit) =
        TextView(this).apply {
            text = label
            textSize = 14f
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            setTextColor(Color.rgb(35, 65, 98))
            setPadding(dp(12), dp(12), dp(10), dp(12))
            background = MyAssistDesign.buttonBackground(this@EdgeHandleService)
            contentDescription = description
            isFocusable = true
            val params = LinearLayout.LayoutParams(-1, -2).apply {
                topMargin = dp(3)
                bottomMargin = dp(3)
            }
            layoutParams = params
            setOnClickListener { click() }
        }

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density + 0.5f).toInt()

    private fun openAssistant(action: String? = null) {
        val intent = Intent(this, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        action?.let { intent.putExtra(EXTRA_QUICK_ACTION, it) }
        startActivity(intent)
    }

    private fun removePanel() {
        try { panel?.let { windowManager?.removeView(it) } } catch (_: Exception) {}
        panel = null
        panelParams = null
    }

    private fun removeHandle() {
        try { handle?.let { windowManager?.removeView(it) } } catch (_: Exception) {}
        handle = null
        handleParams = null
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            val channel = NotificationChannel(CHANNEL, "Assistant availability", NotificationManager.IMPORTANCE_LOW)
            (getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).createNotificationChannel(channel)
        }
    }

    override fun onDestroy() {
        removePanel()
        removeHandle()
        runCatching { unregisterReceiver(keyboardReceiver) }
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val ACTION_STOP = "com.myapk.assistant.STOP_EDGE_HANDLE"
        const val ACTION_KEYBOARD_VISIBILITY_CHANGED = "com.myapk.assistant.KEYBOARD_VISIBILITY_CHANGED"
        const val ACTION_QUERY_KEYBOARD_VISIBILITY = "com.myapk.assistant.QUERY_KEYBOARD_VISIBILITY"
        const val EXTRA_KEYBOARD_VISIBLE = "keyboard_visible"
        const val EXTRA_QUICK_ACTION = "com.myapk.assistant.QUICK_ACTION"
        const val ACTION_DICTATE = "dictate"
        const val ACTION_CLIPBOARD = "clipboard"
        private const val CHANNEL = "my_assistant_edge"
        private const val NOTIFICATION_ID = 7401
    }
}