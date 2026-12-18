package com.myapk.assistant.speech

/** JNI boundary for the pinned whisper.cpp native runtime. Audio is PCM16 mono at 16 kHz. */
object WhisperNative {
    @Volatile private var loadFailure: Throwable? = null
    @Volatile private var loadAttempted = false

    @Synchronized
    fun isAvailable(): Boolean {
        if (!loadAttempted) {
            try {
                System.loadLibrary("myassist_whisper")
            } catch (error: Throwable) {
                loadFailure = error
            } finally {
                loadAttempted = true
            }
        }
        return loadFailure == null
    }

    fun transcribe(modelPath: String, pcm16: ShortArray, language: String): String {
        if (!isAvailable()) {
            return "ERROR:NATIVE_LIBRARY_UNAVAILABLE: ${loadFailure?.message ?: "native speech runtime could not be loaded"}"
        }
        return try {
            nativeTranscribe(modelPath, pcm16, language)
        } catch (error: Throwable) {
            "ERROR:NATIVE_TRANSCRIPTION: ${error.message ?: error.javaClass.simpleName}"
        }
    }

    @JvmStatic external fun nativeTranscribe(modelPath: String, pcm16: ShortArray, language: String): String
}
