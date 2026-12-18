package com.myapk.assistant

import android.Manifest
import android.app.Activity
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.widget.*
import android.graphics.Color
import android.graphics.Typeface

/**
 * Local phone-control dashboard. Restricted connectivity changes are handed to Android's
 * own system panels; MyAssist never claims a setting changed merely because a panel opened.
 */
class PhoneControlActivity : Activity() {
    private val bg = MyAssistDesign.PAGE
    private val ink = MyAssistDesign.INK
    private val muted = MyAssistDesign.MUTED
    private var torchOn = false
    private var torchCameraId: String? = null
    private var torchStatus: TextView? = null
    private var status: TextView? = null
    private var brightnessLabel: TextView? = null
    private var brightnessSeek: SeekBar? = null
    private var command: EditText? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        buildDashboard()
        intent.getStringExtra(EXTRA_INITIAL_INSTRUCTION)?.takeIf { it.isNotBlank() }?.let { instruction ->
            command?.setText(instruction)
            command?.post { runQuickInstruction(instruction) }
        }
    }

    override fun onResume() {
        super.onResume()
        refreshStatus()
        refreshBrightness()
    }

    private fun buildDashboard() {
        window.statusBarColor = MyAssistDesign.PAGE
        window.navigationBarColor = MyAssistDesign.PAGE
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(8), dp(18), dp(8))
            setBackgroundColor(MyAssistDesign.PAGE)
            setOnApplyWindowInsetsListener { view, insets ->
                val bars = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R)
                    insets.getInsets(android.view.WindowInsets.Type.systemBars())
                else null
                view.setPadding(
                    (bars?.left ?: insets.systemWindowInsetLeft) + dp(18),
                    (bars?.top ?: insets.systemWindowInsetTop) + dp(8),
                    (bars?.right ?: insets.systemWindowInsetRight) + dp(18),
                    (bars?.bottom ?: insets.systemWindowInsetBottom) + dp(8)
                )
                insets
            }
        }
        val scrollContent = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(2), dp(8), dp(2), dp(18)) }
        val scroll = ScrollView(this).apply { clipToPadding = false; overScrollMode = View.OVER_SCROLL_NEVER; addView(scrollContent) }
        scrollContent.addView(TextView(this).apply {
            text = "Phone control"
            textSize = 28f
            typeface = Typeface.create("sans-serif", Typeface.BOLD)
            setTextColor(ink)
        })
        scrollContent.addView(TextView(this).apply {
            text = "Run an approved English or Hindi instruction, or use the controls below. Restricted settings open Android's own secure panels."
            textSize = 14f
            setTextColor(muted)
            setPadding(0, dp(8), 0, dp(14)); setLineSpacing(dp(3).toFloat(), 1f)
        })
        status = TextView(this).apply {
            textSize = 13f
            setTextColor(ink)
            setPadding(dp(16), dp(14), dp(16), dp(14))
            background = MyAssistDesign.cardBackground(this@PhoneControlActivity)
        }
        scrollContent.addView(status)
        section(scrollContent, "Quick instruction")
        command = EditText(this).apply {
            hint = "Try: turn on torch / open Wi-Fi / pair Bluetooth"
            textSize = 14f
            setSingleLine(true)
            setPadding(dp(14), dp(12), dp(14), dp(12))
            background = MyAssistDesign.fieldBackground(this@PhoneControlActivity)
        }
        scrollContent.addView(command)
        scrollContent.addView(actionButton("Run instruction") { runQuickInstruction(command?.text?.toString().orEmpty()) })
        scrollContent.addView(TextView(this).apply {
            text = "Quick instructions recognise common English and Hindi phrases for flashlight, Bluetooth, Wi-Fi, mobile data, hotspot, airplane mode, brightness, volume, location, DND and battery saver. Android may require you to finish the action in its system panel."
            textSize = 12f
            setTextColor(muted)
            setPadding(0, dp(4), 0, dp(12))
        })

        section(scrollContent, "Connectivity")
        card(scrollContent, "Bluetooth", "Turn Bluetooth on/off, view paired devices, discover and pair new devices, or connect/disconnect using Android's device interface.",
            "Bluetooth controls" to { openPanel("android.settings.panel.action.BLUETOOTH", Settings.ACTION_BLUETOOTH_SETTINGS) },
            "Paired / new devices" to { openSettings(Settings.ACTION_BLUETOOTH_SETTINGS) })
        card(scrollContent, "Wi-Fi & internet", "Open Wi-Fi controls, select a saved network, or connect to a new network. Android manages credentials and secure network selection.",
            "Wi-Fi controls" to { openPanel("android.settings.panel.action.WIFI", Settings.ACTION_WIFI_SETTINGS) },
            "Internet / saved networks" to { openPanel("android.settings.panel.action.INTERNET_CONNECTIVITY", Settings.ACTION_WIFI_SETTINGS) })
        card(scrollContent, "Mobile data & SIM", "Manage mobile data, preferred SIM, roaming and network mode in the phone's SIM settings.",
            "Mobile network settings" to { openSettings(Settings.ACTION_DATA_ROAMING_SETTINGS) },
            "SIM & network settings" to { openSettings(Settings.ACTION_NETWORK_OPERATOR_SETTINGS) })
        card(scrollContent, "Airplane mode", "Android restricts direct airplane-mode changes for ordinary apps. Use the system control.",
            "Open airplane / network settings" to { openSettings(Settings.ACTION_AIRPLANE_MODE_SETTINGS) })
        card(scrollContent, "Hotspot & tethering", "Configure hotspot name, password and tethering options in Android settings.",
            "Open hotspot settings" to { openSettings("android.settings.TETHER_SETTINGS") })
        card(scrollContent, "NFC", "Open NFC settings where the device and Android build expose them.",
            "NFC settings" to { openSettings(Settings.ACTION_NFC_SETTINGS) })

        section(scrollContent, "Device controls")
        card(scrollContent, "Flashlight", "Toggle the phone torch. Android may ask for camera permission because the torch is controlled through the camera service.",
            "Toggle flashlight" to { toggleTorch() })
        torchStatus = TextView(this).apply { text = "Flashlight state: not checked"; textSize = 12f; setTextColor(muted); setPadding(dp(4), 0, dp(4), dp(8)) }
        scrollContent.addView(torchStatus)
        card(scrollContent, "Volume", "Adjust media volume using the phone's normal volume stream.",
            "Media volume" to { showVolumeControl() },
            "Sound & vibration settings" to { openSettings(Settings.ACTION_SOUND_SETTINGS) })
        section(scrollContent, "Display & accessibility")
        brightnessLabel = TextView(this).apply { textSize = 13f; setTextColor(ink); setPadding(0, dp(6), 0, dp(4)) }
        scrollContent.addView(brightnessLabel)
        brightnessSeek = SeekBar(this).apply {
            max = 100
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                    brightnessLabel?.text = "Screen brightness: $progress%"
                    if (fromUser) applyBrightness(progress)
                }
                override fun onStartTrackingTouch(seekBar: SeekBar?) {}
                override fun onStopTrackingTouch(seekBar: SeekBar?) {}
            })
        }
        scrollContent.addView(brightnessSeek)
        card(scrollContent, "Rotation & display", "Open display settings for auto-rotate, refresh rate, screen timeout and display preferences.",
            "Display settings" to { openSettings(Settings.ACTION_DISPLAY_SETTINGS) })
        card(scrollContent, "Do Not Disturb", "Manage DND and grant notification-policy access if Android requires it.",
            "DND access settings" to { openSettings(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS) },
            "Sound settings" to { openSettings(Settings.ACTION_SOUND_SETTINGS) })
        card(scrollContent, "Battery saver", "Open battery and power-saving controls.",
            "Battery saver settings" to { openSettings(Settings.ACTION_BATTERY_SAVER_SETTINGS) })
        card(scrollContent, "Location", "Open location controls and app-level location permissions.",
            "Location settings" to { openSettings(Settings.ACTION_LOCATION_SOURCE_SETTINGS) })
        card(scrollContent, "Apps & permissions", "Review permissions and settings for installed apps.",
            "MyAssist app permissions" to { openSettings(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, "package:$packageName") },
            "All app settings" to { openSettings(Settings.ACTION_MANAGE_APPLICATIONS_SETTINGS) })

        scrollContent.addView(TextView(this).apply {
            text = "Privacy & Android limits\nMyAssist works offline. Android may require you to approve a system panel, pairing prompt, special permission or device action. Mobile data, Wi-Fi toggles, airplane mode, DND and some radios cannot be silently changed by ordinary apps. A successful hand-off is not reported as a successful state change."
            textSize = 12f
            setTextColor(muted)
            setPadding(dp(4), dp(18), dp(4), dp(12))
        })
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        val footer = LinearLayout(this).apply { setPadding(dp(12), dp(6), dp(12), dp(8)); gravity = Gravity.CENTER }
        footer.addView(actionButton("← Back to MyAssist") { finish() })
        root.addView(footer)
        setContentView(root)
        root.requestApplyInsets()
        window.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
    }

    private fun section(parent: LinearLayout, title: String) {
        parent.addView(TextView(this).apply {
            text = title
            textSize = 17f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(ink)
            setPadding(0, dp(18), 0, dp(8))
        })
    }

    private fun card(parent: LinearLayout, title: String, description: String, vararg actions: Pair<String, () -> Unit>) {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(16), dp(18), dp(16))
            background = MyAssistDesign.cardBackground(this@PhoneControlActivity)
        }
        box.addView(TextView(this).apply { text = title; textSize = 17f; typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL); setTextColor(ink) })
        box.addView(TextView(this).apply { text = description; textSize = 13f; setTextColor(muted); setPadding(0, dp(6), 0, dp(10)) })
        actions.forEach { (label, action) -> box.addView(actionButton(label, action)) }
        val lp = LinearLayout.LayoutParams(-1, -2)
        lp.bottomMargin = 10
        parent.addView(box, lp)
    }

    private fun actionButton(label: String, action: () -> Unit): Button =
        Button(this).apply {
            text = label
            isAllCaps = false
            textSize = 13f
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            setTextColor(ink)
            background = MyAssistDesign.ripple(this@PhoneControlActivity, MyAssistDesign.buttonBackground(this@PhoneControlActivity))
            minHeight = dp(50)
            setOnClickListener { action() }
        }

    private fun refreshStatus() {
        val bluetooth = try {
            val adapter = (getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager).adapter
            if (Build.VERSION.SDK_INT >= 31 && checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) "permission needed"
            else if (adapter == null) "not available" else if (adapter.isEnabled) "on" else "off"
        } catch (_: Exception) { "restricted / unavailable" }
        val wifi = try {
            @Suppress("DEPRECATION")
            val enabled = (applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager).isWifiEnabled
            if (enabled) "on" else "off"
        } catch (_: Exception) { "not available" }
        status?.text = "Bluetooth: $bluetooth    •    Wi-Fi: $wifi\nOther restricted radio states are shown in Android's system settings."
    }

    private fun openPanel(action: String, fallback: String) {
        val panelIntent = Intent(action)
        try {
            if (panelIntent.resolveActivity(packageManager) != null) {
                startActivity(panelIntent)
                return
            }
        } catch (_: SecurityException) {
            // Fall back to the documented Settings screen; never attempt a privileged toggle.
        } catch (_: android.content.ActivityNotFoundException) {
            // Older One UI builds may not expose the quick settings panel intent.
        }
        openSettings(fallback)
    }

    private fun openSettings(action: String, data: String? = null) {
        val intent = Intent(action).apply {
            if (data != null) this.data = android.net.Uri.parse(data)
        }
        try {
            if (intent.resolveActivity(packageManager) != null) {
                startActivity(intent)
                return
            }
        } catch (_: SecurityException) {
            toast("Android blocked this settings shortcut. Opening the main Settings app instead.")
        } catch (_: android.content.ActivityNotFoundException) {
            toast("This settings page is not exposed on this phone. Opening the main Settings app.")
        }
        try {
            startActivity(Intent(Settings.ACTION_SETTINGS))
        } catch (_: Exception) {
            toast("Android could not open Settings. Please open the Settings app manually.")
        }
    }

    private var requestedTorchState: Boolean? = null

    private fun toggleTorch() = setTorch(!torchOn)

    private fun setTorch(enabled: Boolean) {
        if (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            requestedTorchState = enabled
            requestPermissions(arrayOf(Manifest.permission.CAMERA), 6101)
            return
        }
        try {
            val manager = getSystemService(Context.CAMERA_SERVICE) as CameraManager
            val id = torchCameraId ?: manager.cameraIdList.firstOrNull {
                manager.getCameraCharacteristics(it).get(android.hardware.camera2.CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            }
            if (id == null) { toast("No flashlight is available on this device."); return }
            manager.setTorchMode(id, enabled)
            torchOn = enabled
            torchCameraId = id
            torchStatus?.text = if (torchOn) "Flashlight state: on" else "Flashlight state: off"
        } catch (error: Exception) {
            torchOn = false
            toast("Flashlight could not be changed: ${error.message ?: "permission or camera busy"}")
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 6101) {
            val requested = requestedTorchState
            requestedTorchState = null
            if (grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) setTorch(requested ?: true)
            else toast("Camera permission denied; flashlight control is unavailable.")
        }
    }

    private fun showVolumeControl() {
        val audio = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        val current = audio.getStreamVolume(AudioManager.STREAM_MUSIC)
        val seek = SeekBar(this).apply { this.max = max; progress = current }
        val label = TextView(this).apply { text = "Media volume: $current / $max"; setPadding(4, 4, 4, 4) }
        seek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(bar: SeekBar?, value: Int, fromUser: Boolean) {
                label.text = "Media volume: $value / $max"
                if (fromUser) audio.setStreamVolume(AudioManager.STREAM_MUSIC, value, 0)
            }
            override fun onStartTrackingTouch(bar: SeekBar?) {}
            override fun onStopTrackingTouch(bar: SeekBar?) {}
        })
        val layout = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(20, 8, 20, 8); addView(label); addView(seek) }
        android.app.AlertDialog.Builder(this).setTitle("Media volume").setView(layout).setPositiveButton("Done", null).show()
    }

    private fun refreshBrightness() {
        val canWrite = Build.VERSION.SDK_INT < 23 || Settings.System.canWrite(this)
        val value = try { Settings.System.getInt(contentResolver, Settings.System.SCREEN_BRIGHTNESS) } catch (_: Exception) { 128 }
        val percent = (value * 100 / 255).coerceIn(0, 100)
        brightnessSeek?.progress = percent
        brightnessLabel?.text = "Screen brightness: $percent%" + if (canWrite) "" else " • permission required to adjust"
    }

    private fun applyBrightness(percent: Int) {
        if (Build.VERSION.SDK_INT >= 23 && !Settings.System.canWrite(this)) {
            toast("Allow MyAssist to modify system settings, then adjust brightness.")
            openSettings(Settings.ACTION_MANAGE_WRITE_SETTINGS, "package:$packageName")
            return
        }
        try {
            Settings.System.putInt(contentResolver, Settings.System.SCREEN_BRIGHTNESS, (percent.coerceIn(0, 100) * 255 / 100))
        } catch (_: Exception) { toast("Brightness could not be changed. Check system settings permission.") }
    }

    private fun runQuickInstruction(raw: String) {
        val text = raw.trim().lowercase()
        if (text.isBlank()) { toast("Enter an instruction first."); return }
        fun matches(vararg phrases: String) = phrases.any { phrase -> text.contains(phrase) }
        when {
            matches("torch", "flashlight", "light", "लाइट", "टॉर्च", "फ्लैशलाइट", "बत्ती", "टॉर्च जलाओ", "टॉर्च बंद", "लाइट जलाओ", "लाइट चालू", "लाइट बंद") -> {
                val wantsOff = Regex("""\b(off|disable)\b""").containsMatchIn(text) ||
                    matches("turn off", "switch off", "बंद", "ऑफ", "बंद कर")
                val wantsOn = Regex("""\b(on|enable)\b""").containsMatchIn(text) ||
                    matches("turn on", "switch on", "जलाओ", "चालू", "चालू कर", "ऑन")
                when {
                    wantsOff -> setTorch(false)
                    wantsOn -> setTorch(true)
                    else -> toggleTorch()
                }
            }
            matches("bluetooth", "ब्लूटूथ", "earbud", "earphone", "headphone", "headset", "car audio", "smartwatch", "pair", "connect device", "connect new device", "new device", "paired device", "connect to paired", "डिवाइस जोड़", "हेडफोन", "ईयरफोन", "इयरफोन", "ईयरबड्स", "पेयर", "कनेक्ट ब्लूटूथ") ->
                openPanel("android.settings.panel.action.BLUETOOTH", Settings.ACTION_BLUETOOTH_SETTINGS)

            matches("mobile data", "sim", "मोबाइल डेटा", "मोबाइल इंटरनेट", "सिम सेटिंग", "डेटा चालू", "डेटा बंद") ->
                openSettings(Settings.ACTION_DATA_ROAMING_SETTINGS)
            matches("wi-fi", "wifi", "वाई फाई", "वाई-फाई", "वाईफाई", "internet", "इंटरनेट", "नेटवर्क जोड़") ->
                openPanel("android.settings.panel.action.INTERNET_CONNECTIVITY", Settings.ACTION_WIFI_SETTINGS)
            matches("hotspot", "हॉटस्पॉट", "टेथरिंग", "वाई फाई शेयर") -> openSettings("android.settings.TETHER_SETTINGS")
            matches("airplane", "flight mode", "एयरप्लेन", "हवाई जहाज मोड", "फ्लाइट मोड") ->
                openSettings(Settings.ACTION_AIRPLANE_MODE_SETTINGS)
            matches("brightness", "screen light", "ब्राइटनेस", "स्क्रीन रोशनी", "स्क्रीन की रोशनी") -> {
                val percent = instructionPercent(text)
                if (percent != null) applyBrightness(percent)
                else openSettings(Settings.ACTION_DISPLAY_SETTINGS)
            }
            matches("volume", "आवाज़", "आवाज", "वॉल्यूम", "ध्वनि") -> {
                val percent = instructionPercent(text)
                if (percent != null) setMediaVolumePercent(percent) else showVolumeControl()
            }
            matches("location", "लोकेशन", "स्थान", "जीपीएस", "gps") -> openSettings(Settings.ACTION_LOCATION_SOURCE_SETTINGS)
            matches("dnd", "do not disturb", "डू नॉट डिस्टर्ब", "परेशान न करें", "डिस्टर्ब") ->
                openSettings(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)
            matches("battery saver", "power saving", "बैटरी सेवर", "बैटरी बचत", "पावर सेविंग") ->
                openSettings(Settings.ACTION_BATTERY_SAVER_SETTINGS)
            else -> toast("I couldn't safely map that instruction yet. Use the control cards below.")
        }
    }

    private fun instructionPercent(text: String): Int? {
        val match = Regex("""(?i)(?:to|at|से)\s*(\d{1,3})\s*%?|\b(\d{1,3})\s*%""").find(text)
        val value = (match?.groupValues?.get(1)?.takeIf { it.isNotBlank() }
            ?: match?.groupValues?.get(2))?.toIntOrNull() ?: return null
        if (value !in 0..100) {
            toast("Choose a percentage from 0 to 100.")
            return null
        }
        return value
    }

    private fun setMediaVolumePercent(percent: Int) {
        val audio = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        val target = (max * percent / 100.0).toInt().coerceIn(0, max)
        audio.setStreamVolume(AudioManager.STREAM_MUSIC, target, 0)
        toast("Media volume set to $percent%.")
    }

    private fun dp(value: Int): Int = MyAssistDesign.dp(this, value)

    private fun toast(message: String) = Toast.makeText(this, message, Toast.LENGTH_SHORT).show()

    companion object {
        const val EXTRA_INITIAL_INSTRUCTION = "com.myapk.assistant.INITIAL_PHONE_INSTRUCTION"
    }
}
