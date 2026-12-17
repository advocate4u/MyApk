package com.myapk.assistant.speech

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.SystemClock
import kotlin.math.sqrt

/** Foreground Activity microphone capture. Produces 16 kHz mono PCM16 and trims quiet edges. */
class OfflineAudioRecorder(private val context: Context) {
    @Volatile private var recorder: AudioRecord? = null
    @Volatile private var stopped = false

    fun record(maxDurationMs: Long = 30_000L): ShortArray {
        check(context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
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
        return VoiceActivityTrimmer.trim(all)
    }

    fun stop() { stopped = true; runCatching { recorder?.stop() } }

    companion object {
        const val SAMPLE_RATE = 16_000
        private const val FRAME_SAMPLES = 320
        private const val CHANNEL = AudioFormat.CHANNEL_IN_MONO
        private const val ENCODING = AudioFormat.ENCODING_PCM_16BIT
    }
}
