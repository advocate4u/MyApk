package com.myapk.assistant.speech

/** JNI boundary for the pinned whisper.cpp native runtime. Audio is PCM16 mono at 16 kHz. */
object WhisperNative {
    init { System.loadLibrary("myassist_whisper") }
    @JvmStatic external fun nativeTranscribe(modelPath: String, pcm16: ShortArray, language: String): String
}
