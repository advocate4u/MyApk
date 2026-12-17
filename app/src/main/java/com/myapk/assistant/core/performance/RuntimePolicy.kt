package com.myapk.assistant.core.performance

import android.content.Context
import android.os.PowerManager
import android.app.ActivityManager
import com.myapk.assistant.core.config.AssistantSettings

/**
 * Central place for runtime resource decisions. Heavy work must be on-demand;
 * callers should check this policy before loading models or starting batches.
 */
data class RuntimePolicy(
    val allowBackgroundInference: Boolean,
    val maxConcurrentDocumentJobs: Int,
    val preferredModelContextTokens: Int,
    val allowDecorativeAnimations: Boolean,
    val releaseIdleModelAfterMs: Long
) {
    companion object {
        fun forDevice(context: Context, settings: AssistantSettings): RuntimePolicy {
            val power = context.getSystemService(Context.POWER_SERVICE) as PowerManager
            val activity = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
            val saver = power.isPowerSaveMode ||
                settings.performanceMode == AssistantSettings.PerformanceMode.POWER_SAVER
            val lowRam = activity.isLowRamDevice || activity.memoryClass < 256
            val responsive = settings.performanceMode == AssistantSettings.PerformanceMode.RESPONSIVE && !saver

            return RuntimePolicy(
                allowBackgroundInference = false,
                maxConcurrentDocumentJobs = if (saver || lowRam) 1 else 2,
                preferredModelContextTokens = when {
                    saver || lowRam -> 1024
                    responsive -> 4096
                    else -> 2048
                },
                allowDecorativeAnimations = settings.animationsEnabled && !saver,
                releaseIdleModelAfterMs = if (saver || lowRam) 15_000L else 45_000L
            )
        }
    }
}
