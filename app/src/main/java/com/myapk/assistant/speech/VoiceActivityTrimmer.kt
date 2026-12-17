package com.myapk.assistant.speech

import kotlin.math.sqrt

/** Lightweight RMS energy gate. This trims quiet edges; it is not a neural VAD. */
object VoiceActivityTrimmer {
    fun trim(input: ShortArray, thresholdRms: Double = 220.0, frameSamples: Int = 320): ShortArray {
        require(thresholdRms >= 0.0)
        require(frameSamples > 0)
        if (input.isEmpty()) return input
        val active = input.indices.step(frameSamples).filter { start ->
            val end = minOf(start + frameSamples, input.size)
            var energy = 0.0
            for (i in start until end) energy += input[i].toDouble() * input[i].toDouble()
            sqrt(energy / (end - start)) > thresholdRms
        }
        if (active.isEmpty()) return input
        val from = (active.first() - frameSamples * 10).coerceAtLeast(0)
        val to = (active.last() + frameSamples * 11).coerceAtMost(input.size)
        return input.copyOfRange(from, to)
    }
}
