package com.myapk.assistant.core.config

import android.content.Context

/**
 * User-controlled, device-local preferences. Defaults favor low background work
 * and avoid keeping microphones, models, or animations active while idle.
 */
data class AssistantSettings(
    val floatingEnabled: Boolean = false,
    val floatingOpacity: Int = 88,
    val floatingSizeDp: Int = 48,
    val floatingPanelEnabled: Boolean = true,
    val animationsEnabled: Boolean = false,
    val wakePhraseEnabled: Boolean = false,
    val autoStartAfterReboot: Boolean = false,
    val performanceMode: PerformanceMode = PerformanceMode.BALANCED,
    val keepScreenAwakeDuringTasks: Boolean = false
) {
    init {
        require(floatingOpacity in 10..100)
        require(floatingSizeDp in 40..80)
    }

    enum class PerformanceMode { POWER_SAVER, BALANCED, RESPONSIVE }

    companion object {
        private const val PREFS = "myassist_settings_v1"

        fun load(context: Context): AssistantSettings {
            val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            return AssistantSettings(
                floatingEnabled = p.getBoolean("floating_enabled", false),
                floatingOpacity = p.getInt("floating_opacity", 88).coerceIn(10, 100),
                floatingSizeDp = p.getInt("floating_size_dp", 48).coerceIn(40, 80),
                floatingPanelEnabled = p.getBoolean("floating_panel_enabled", true),
                animationsEnabled = p.getBoolean("animations_enabled", false),
                wakePhraseEnabled = p.getBoolean("wake_phrase_enabled", false),
                autoStartAfterReboot = p.getBoolean("auto_start_after_reboot", false),
                performanceMode = runCatching {
                    PerformanceMode.valueOf(p.getString("performance_mode", "BALANCED") ?: "BALANCED")
                }.getOrDefault(PerformanceMode.BALANCED),
                keepScreenAwakeDuringTasks = p.getBoolean("keep_screen_awake", false)
            )
        }

        fun save(context: Context, settings: AssistantSettings) {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putBoolean("floating_enabled", settings.floatingEnabled)
                .putInt("floating_opacity", settings.floatingOpacity.coerceIn(10, 100))
                .putInt("floating_size_dp", settings.floatingSizeDp.coerceIn(40, 80))
                .putBoolean("floating_panel_enabled", settings.floatingPanelEnabled)
                .putBoolean("animations_enabled", settings.animationsEnabled)
                .putBoolean("wake_phrase_enabled", settings.wakePhraseEnabled)
                .putBoolean("auto_start_after_reboot", settings.autoStartAfterReboot)
                .putString("performance_mode", settings.performanceMode.name)
                .putBoolean("keep_screen_awake", settings.keepScreenAwakeDuringTasks)
                .apply()
        }
    }
}
