package com.llsl.viper4android.utils

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.sin

/** Offline, band-limited conversion of FIR coefficients (not an audio-stream resampler). */
object ImpulseResponseResampler {
    private const val RADIUS = 48
    private const val MAX_SAMPLES = 8_000_000

    fun resample(
        source: DecodedWav,
        targetRate: Int,
        checkCancelled: () -> Unit = {},
    ): FloatArray {
        require(source.sampleRate in 8_000..384_000 && targetRate in 8_000..384_000) { "Unsupported sample rate" }
        require(source.channels in 1..2 && source.frameCount > 0)
        require(source.samples.size.toLong() == source.frameCount.toLong() * source.channels)
        require(source.samples.all { it.isFinite() }) { "IR contains non-finite coefficients" }
        if (source.sampleRate == targetRate) return source.samples

        val ratio = targetRate.toDouble() / source.sampleRate
        // Leave a transition band below the smaller Nyquist frequency; Blackman-windowed sinc.
        val cutoff = 0.95 * min(1.0, ratio)
        val halfWidth = ceil(RADIUS / cutoff).toInt()
        // Keep both filter tails, including for an impulse at frame zero. This introduces a
        // common delay of halfWidth/sourceRate seconds, but does not discard pre-ringing.
        val outputFrames = ceil((source.frameCount - 1.0 + 2.0 * halfWidth) * ratio) + 1.0
        require(outputFrames * source.channels <= MAX_SAMPLES) { "Resampled IR is too large" }
        val result = FloatArray(outputFrames.toInt() * source.channels)
        val weights = DoubleArray(2 * halfWidth + 1)
        for (frame in 0 until outputFrames.toInt()) {
            if (frame % 256 == 0) checkCancelled()
            val position = frame / ratio - halfWidth
            val first = ceil(position - halfWidth).toInt().coerceAtLeast(0)
            val last = floor(position + halfWidth).toInt().coerceAtMost(source.frameCount - 1)
            for (input in first..last) {
                val distance = (position - input) * cutoff
                val x = distance / RADIUS
                val window = if (abs(x) < 1.0) 0.42 + 0.5 * cos(PI * x) + 0.08 * cos(2 * PI * x) else 0.0
                val sinc = if (abs(distance) < 1e-12) 1.0 else sin(PI * distance) / (PI * distance)
                // FIR gain is the sum of its coefficients. Ordinary audio resampling would
                // multiply that sum by ratio, so compensate by 1/ratio here.
                weights[input - first] = cutoff * sinc * window / ratio
            }
            for (channel in 0 until source.channels) {
                var sum = 0.0
                for (input in first..last) sum += source.samples[input * source.channels + channel] * weights[input - first]
                result[frame * source.channels + channel] = sum.toFloat()
            }
        }
        return result
    }
}
