package com.myapk.assistant.core.config

import android.content.Context
import com.myapk.assistant.data.SecurePreferencesStore
import com.myapk.assistant.security.KeystoreAesGcm
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking

/**
 * All durable assistant preferences are serialized, AES-GCM encrypted, and stored in DataStore.
 * The synchronous facade is retained for the existing Service/Receiver APIs; disk work executes
 * on Dispatchers.IO. Callers should avoid invoking this repeatedly in tight UI loops.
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
    val keepScreenAwakeDuringTasks: Boolean = false,
    val pendingEnable: Boolean = false,
    val edgeEnabled: Boolean = false,
    val floatingPositionX: Int = 0,
    val floatingPositionY: Int = 420
) {
    init {
        require(floatingOpacity in 10..100)
        require(floatingSizeDp in 40..80)
    }

    enum class PerformanceMode { POWER_SAVER, BALANCED, RESPONSIVE }

    companion object {
        private const val LEGACY_PREFS = "myassist_settings_v1"
        private const val LEGACY_RUNTIME_PREFS = "assistant"

        private fun store(context: Context) = SecurePreferencesStore(
            context.applicationContext,
            KeystoreAesGcm("myassist_settings_aes_gcm_v1")
        )

        fun load(context: Context): AssistantSettings = runBlocking(Dispatchers.IO) {
            val secureStore = store(context)
            val encrypted = secureStore.readOrNull()
            if (encrypted != null) return@runBlocking decode(encrypted)

            // One-time migration: persist the legacy values encrypted before clearing plaintext stores.
            val legacy = context.getSharedPreferences(LEGACY_PREFS, Context.MODE_PRIVATE)
            val runtime = context.getSharedPreferences(LEGACY_RUNTIME_PREFS, Context.MODE_PRIVATE)
            val migrated = AssistantSettings(
                floatingEnabled = legacy.getBoolean("floating_enabled", false),
                floatingOpacity = legacy.getInt("floating_opacity", 88).coerceIn(10, 100),
                floatingSizeDp = legacy.getInt("floating_size_dp", 48).coerceIn(40, 80),
                floatingPanelEnabled = legacy.getBoolean("floating_panel_enabled", true),
                animationsEnabled = legacy.getBoolean("animations_enabled", false),
                wakePhraseEnabled = legacy.getBoolean("wake_phrase_enabled", false),
                autoStartAfterReboot = legacy.getBoolean("auto_start_after_reboot", false),
                performanceMode = runCatching {
                    PerformanceMode.valueOf(legacy.getString("performance_mode", "BALANCED") ?: "BALANCED")
                }.getOrDefault(PerformanceMode.BALANCED),
                keepScreenAwakeDuringTasks = legacy.getBoolean("keep_screen_awake", false),
                pendingEnable = runtime.getBoolean("pending_enable", false),
                edgeEnabled = runtime.getBoolean("edge_enabled", false)
            )
            secureStore.write(encode(migrated))
            legacy.edit().clear().commit()
            runtime.edit().clear().commit()
            migrated
        }

        fun save(context: Context, settings: AssistantSettings) {
            runBlocking(Dispatchers.IO) { store(context).write(encode(settings)) }
        }

        /** Deletes only encrypted MyAssist preferences after the user explicitly confirms reset. */
        fun resetEncryptedSettings(context: Context) {
            runBlocking(Dispatchers.IO) { store(context).resetAfterUserConfirmation() }
        }

        private fun encode(value: AssistantSettings): String = listOf(
            "v2",
            value.floatingEnabled,
            value.floatingOpacity,
            value.floatingSizeDp,
            value.floatingPanelEnabled,
            value.animationsEnabled,
            value.wakePhraseEnabled,
            value.autoStartAfterReboot,
            value.performanceMode.name,
            value.keepScreenAwakeDuringTasks,
            value.pendingEnable,
            value.edgeEnabled,
            value.floatingPositionX,
            value.floatingPositionY
        ).joinToString("|")

        private fun decode(value: String): AssistantSettings {
            val fields = value.split("|")
            if (fields.size == 12 && fields[0] == "v1") {
                return AssistantSettings(
                    floatingEnabled = fields[1].toBooleanStrict(),
                    floatingOpacity = fields[2].toInt().coerceIn(10, 100),
                    floatingSizeDp = fields[3].toInt().coerceIn(40, 80),
                    floatingPanelEnabled = fields[4].toBooleanStrict(),
                    animationsEnabled = fields[5].toBooleanStrict(),
                    wakePhraseEnabled = fields[6].toBooleanStrict(),
                    autoStartAfterReboot = fields[7].toBooleanStrict(),
                    performanceMode = PerformanceMode.valueOf(fields[8]),
                    keepScreenAwakeDuringTasks = fields[9].toBooleanStrict(),
                    pendingEnable = fields[10].toBooleanStrict(),
                    edgeEnabled = fields[11].toBooleanStrict(),
                floatingPositionX = fields[12].toInt().coerceAtLeast(0),
                floatingPositionY = fields[13].toInt().coerceAtLeast(0)
                )
            }
            require(fields.size == 14 && fields[0] == "v2") { "Unsupported encrypted settings format" }
            return AssistantSettings(
                floatingEnabled = fields[1].toBooleanStrict(),
                floatingOpacity = fields[2].toInt().coerceIn(10, 100),
                floatingSizeDp = fields[3].toInt().coerceIn(40, 80),
                floatingPanelEnabled = fields[4].toBooleanStrict(),
                animationsEnabled = fields[5].toBooleanStrict(),
                wakePhraseEnabled = fields[6].toBooleanStrict(),
                autoStartAfterReboot = fields[7].toBooleanStrict(),
                performanceMode = PerformanceMode.valueOf(fields[8]),
                keepScreenAwakeDuringTasks = fields[9].toBooleanStrict(),
                pendingEnable = fields[10].toBooleanStrict(),
                edgeEnabled = fields[11].toBooleanStrict()
            )
        }
    }
}
