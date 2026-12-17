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
    private val ink = Color.rgb(25, 45, 75)
    private val muted = Color.rgb(90, 105, 125)
    private var accessibilityStatus: TextView? = null
    private var overlayStatus: TextView? = null
    private var overallStatus: TextView? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(20, 24, 20, 20)
            setBackgroundColor(Color.rgb(246, 248, 251))
        }
        val scrollContent = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val scroll = ScrollView(this).apply { addView(scrollContent) }
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        header.addView(actionButton("‹ Back") { finish() }, LinearLayout.LayoutParams(-2, -2))
        header.addView(TextView(this).apply {
            text = "Keyboard detection setup"
            textSize = 21f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(ink)
            setPadding(12, 0, 0, 0)
        }, LinearLayout.LayoutParams(0, -2, 1f))
        scrollContent.addView(header)
        scrollContent.addView(TextView(this).apply {
            text = "Keyboard detection setup"
            textSize = 24f
            typeface = Typeface.DEFAULT_BOLD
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
        setContentView(root)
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
            setPadding(14, 12, 14, 12)
            setBackgroundColor(Color.WHITE)
        }
        val lp = LinearLayout.LayoutParams(-1, -2)
        lp.bottomMargin = 8
        parent.addView(view, lp)
        return view
    }

    private fun section(parent: LinearLayout, text: String) {
        parent.addView(TextView(this).apply {
            this.text = text
            textSize = 17f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(ink)
            setPadding(0, 16, 0, 6)
        })
    }

    private fun actionButton(label: String, action: () -> Unit) = android.widget.Button(this).apply {
        text = label
        isAllCaps = false
        textSize = 14f
        setTextColor(ink)
        setOnClickListener { action() }
    }

    private fun isServiceEnabled(): Boolean {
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
