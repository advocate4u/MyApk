package com.myapk.assistant.speech

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.SystemClock
import androidx.core.content.ContextCompat
import kotlin.math.sqrt

/** Foreground Activity microphone capture. Produces 16 kHz mono PCM16 and trims quiet edges. */
class OfflineAudioRecorder(private val context: Context) {
    @Volatile private var recorder: AudioRecord? = null
    @Volatile private var stopped = false

    fun record(maxDurationMs: Long = 30_000L): ShortArray {
        check(ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            "Microphone permission is required."
        }
        val minBuffer = AudioRecord.getMinBufferSize(SAMPLE_RATE, CHANNEL, ENCODING)
        check(minBuffer > 0) { "This device does not support the required audio format." }
        val audio = AudioRecord(MediaRecorder.AudioSource.MIC, SAMPLE_RATE, CHANNEL, ENCODING, maxOf(minBuffer, FRAME_SAMPLES * 2 * 4))
        check(audio.state == AudioRecord.STATE_INITIALIZED) { "Unable to initialize microphone." }
        recorder = audio
        stopped = false
        val frames = ArrayList<ShortArray>()
        val deadline = SystemClock.elapsedRealtime() + maxDurationMs
        try {
            audio.startRecording()
            while (!stopped && SystemClock.elapsedRealtime() < deadline) {
                val frame = ShortArray(FRAME_SAMPLES)
                val count = audio.read(frame, 0, frame.size)
                if (count > 0) frames.add(if (count == frame.size) frame else frame.copyOf(count))
            }
        } finally {
            runCatching { audio.stop() }
            audio.release()
            recorder = null
        }
        val all = ShortArray(frames.sumOf { it.size })
        var offset = 0
        frames.forEach { frame -> frame.copyInto(all, offset); offset += frame.size }
        return trimSilence(all)
    }

    fun stop() { stopped = true; runCatching { recorder?.stop() } }

    private fun trimSilence(input: ShortArray): ShortArray {
        if (input.isEmpty()) return input
        val frame = 320 // 20 ms at 16 kHz
        val active = input.indices.step(frame).filter { start ->
            val end = minOf(start + frame, input.size)
            var energy = 0.0
            for (i in start until end) energy += input[i].toDouble() * input[i].toDouble()
            sqrt(energy / (end - start)) > 220.0
        }
        if (active.isEmpty()) return input
        val from = (active.first() - frame * 10).coerceAtLeast(0)
        val to = (active.last() + frame * 11).coerceAtMost(input.size)
        return input.copyOfRange(from, to)
    }

    companion object {
        const val SAMPLE_RATE = 16_000
        private const val FRAME_SAMPLES = 320
        private const val CHANNEL = AudioFormat.CHANNEL_IN_MONO
        private const val ENCODING = AudioFormat.ENCODING_PCM_16BIT
    }
}
