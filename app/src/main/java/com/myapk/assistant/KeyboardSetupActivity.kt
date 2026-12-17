package com.myapk.assistant

import android.app.Activity
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.widget.*
import android.graphics.Color
import android.graphics.Typeface

/** Guided setup and live status for the optional keyboard visibility accessibility service. */
class KeyboardSetupActivity : Activity() {
    private val ink = MyAssistDesign.INK
    private val muted = MyAssistDesign.MUTED
    private var accessibilityStatus: TextView? = null
    private var overlayStatus: TextView? = null
    private var overallStatus: TextView? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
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
        val scrollContent = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val scroll = ScrollView(this).apply { clipToPadding = false; overScrollMode = android.view.View.OVER_SCROLL_NEVER; addView(scrollContent) }
        scrollContent.addView(actionButton("← Back") { finish() })
        scrollContent.addView(TextView(this).apply {
            text = "Keyboard detection setup"
            textSize = 28f
            typeface = Typeface.create("sans-serif", Typeface.BOLD)
            setTextColor(ink)
        })
        scrollContent.addView(TextView(this).apply {
            text = "MyAssist needs an Android Accessibility service only to detect when the on-screen keyboard appears or disappears. It does not read typed text, passwords, messages or screen contents."
            textSize = 14f
            setTextColor(muted)
            setPadding(0, 8, 0, 16)
        })
        overallStatus = statusCard(scrollContent, "Setup status")
        accessibilityStatus = statusCard(scrollContent, "Accessibility service")
        overlayStatus = statusCard(scrollContent, "Floating button permission")

        section(scrollContent, "Step 1 — Enable MyAssist keyboard detection")
        scrollContent.addView(TextView(this).apply {
            text = "Tap the button below. In Android Accessibility settings, open Installed apps (on Samsung: Installed apps under Accessibility), select MyAssist, turn on the service and approve the system warning."
            textSize = 14f
            setTextColor(ink)
            setPadding(0, 4, 0, 10)
        })
        scrollContent.addView(actionButton("Open Accessibility settings") {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        })
        section(scrollContent, "Step 2 — Allow the floating button")
        scrollContent.addView(TextView(this).apply {
            text = "Allow MyAssist to appear on top of other apps. This is required for the floating A button; keyboard detection can still be enabled separately."
            textSize = 14f
            setTextColor(ink)
            setPadding(0, 4, 0, 10)
        })
        scrollContent.addView(actionButton("Open display-over-other-apps permission") {
            try {
                startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, android.net.Uri.parse("package:$packageName")))
            } catch (_: Exception) { toast("Open Settings → Apps → MyAssist → Appear on top.") }
        })
        section(scrollContent, "Step 3 — Verify")
        scrollContent.addView(TextView(this).apply {
            text = "Return to this screen and tap Check status. Then open another app and show its keyboard. The floating A should appear; it should disappear when the keyboard closes."
            textSize = 14f
            setTextColor(ink)
            setPadding(0, 4, 0, 10)
        })
        scrollContent.addView(actionButton("↻  Check status") { refreshStatus() })
        scrollContent.addView(TextView(this).apply {
            text = "Samsung Galaxy / One UI path\nSettings → Accessibility → Installed apps → MyAssist → On. If MyAssist is not listed, install the latest MyAssist APK again and reopen this screen."
            textSize = 13f
            setTextColor(muted)
            setPadding(0, 18, 0, 12)
        })
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        root.addView(actionButton("← Back") { finish() })
        setContentView(root)
        root.requestApplyInsets()
    }

    override fun onResume() {
        super.onResume()
        refreshStatus()
    }

    private fun statusCard(parent: LinearLayout, title: String): TextView {
        val view = TextView(this).apply {
            text = "$title\nChecking…"
            textSize = 14f
            setTextColor(ink)
            setPadding(dp(16), dp(14), dp(16), dp(14))
            background = MyAssistDesign.cardBackground(this@KeyboardSetupActivity)
        }
        val lp = LinearLayout.LayoutParams(-1, -2)
        lp.bottomMargin = 8
        parent.addView(view, lp)
        return view
    }

    private fun section(parent: LinearLayout, text: String) {
        parent.addView(TextView(this).apply {
            this.text = text
            textSize = 16f
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            setTextColor(ink)
            setPadding(0, 16, 0, 6)
        })
    }

    private fun actionButton(label: String, action: () -> Unit) = android.widget.Button(this).apply {
        text = label
        isAllCaps = false
        textSize = 14f
        minHeight = dp(52)
        setTextColor(MyAssistDesign.ACCENT)
        background = MyAssistDesign.ripple(this@KeyboardSetupActivity, MyAssistDesign.buttonBackground(this@KeyboardSetupActivity))
        setOnClickListener { action() }
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density + 0.5f).toInt()

    private fun isServiceEnabled(): Boolean {
        val accessibilityGloballyEnabled = Settings.Secure.getInt(
            contentResolver, Settings.Secure.ACCESSIBILITY_ENABLED, 0
        ) == 1
        if (!accessibilityGloballyEnabled) return false
        val enabled = Settings.Secure.getString(contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
            ?: return false
        val expected = ComponentName(this, KeyboardVisibilityService::class.java)
        return enabled.split(':').mapNotNull { ComponentName.unflattenFromString(it) }
            .any { it == expected }
    }

    private fun refreshStatus() {
        val serviceOn = isServiceEnabled()
        val overlayOn = Settings.canDrawOverlays(this)
        accessibilityStatus?.text = "Accessibility service\n" + if (serviceOn) "✓ Enabled" else "Not enabled — MyAssist must be switched on in Installed apps."
        overlayStatus?.text = "Floating button permission\n" + if (overlayOn) "✓ Allowed" else "Not allowed — grant Appear on top permission."
        overallStatus?.text = "Overall status\n" + when {
            serviceOn && overlayOn -> "✓ Ready. Open another app and show its keyboard to test."
            serviceOn -> "Keyboard detection enabled. Allow overlay permission to show the floating button."
            overlayOn -> "Overlay allowed. Enable MyAssist in Accessibility settings to detect the keyboard."
            else -> "Setup incomplete. Enable both permissions using the steps below."
        }
    }

    private fun toast(message: String) = Toast.makeText(this, message, Toast.LENGTH_LONG).show()
}
