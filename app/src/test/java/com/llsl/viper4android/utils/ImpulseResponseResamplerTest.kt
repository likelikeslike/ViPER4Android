package com.llsl.viper4android.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

class ImpulseResponseResamplerTest {
    private fun wav(
        samples: FloatArray,
        rate: Int = 44100,
        channels: Int = 1,
    ) = DecodedWav(samples, samples.size / channels, channels, rate)

    private fun magnitude(
        samples: FloatArray,
        rate: Int,
        frequency: Double,
    ): Double {
        var real = 0.0
        var imaginary = 0.0
        samples.forEachIndexed { i, value ->
            val angle = 2 * PI * frequency * i / rate
            real += value * cos(angle)
            imaginary -= value * sin(angle)
        }
        return hypot(real, imaginary)
    }

    @Test fun sameRatePreservesCoefficientsExactly() {
        val input = wav(floatArrayOf(0.25f, -0.5f, 0.125f))
        assertSame(input.samples, ImpulseResponseResampler.resample(input, 44100))
    }

    @Test fun preservesGainEvenForImpulseAtEitherBoundary() {
        for (sourceRate in listOf(44100, 48000, 96000)) {
            for (targetRate in listOf(44100, 48000, 96000)) {
                for (position in listOf(0, 128)) {
                    val samples = FloatArray(129).also { it[position] = 0.75f }
                    val result = ImpulseResponseResampler.resample(wav(samples, sourceRate), targetRate)
                    assertEquals("$sourceRate -> $targetRate at $position", 0.75, result.sumOf { it.toDouble() }, 0.0001)
                    for (frequency in listOf(1000.0, 8000.0, 16000.0)) {
                        assertEquals(0.75, magnitude(result, targetRate, frequency), 0.001)
                    }
                }
            }
        }
    }

    @Test fun preservesFilterShapeAcrossRates() {
        val input =
            FloatArray(129) { i ->
                val t = i - 64.0
                val cutoff = 6000.0 / 44100
                (
                    (if (t == 0.0) 2 * cutoff else sin(2 * PI * cutoff * t) / (PI * t)) *
                        (0.5 + 0.5 * cos(PI * t / 64))
                ).toFloat()
            }
        for (rate in listOf(48000, 96000)) {
            val result = ImpulseResponseResampler.resample(wav(input), rate)
            for (frequency in listOf(100.0, 1000.0, 4000.0, 5800.0, 6000.0, 6200.0, 10000.0)) {
                assertEquals(
                    "Response at $frequency Hz, rate $rate",
                    magnitude(input, 44100, frequency),
                    magnitude(result, rate, frequency),
                    0.001,
                )
            }
        }
    }

    @Test fun downsamplingSuppressesAliasing() {
        val input =
            FloatArray(1025) { i ->
                (cos(2 * PI * 30000 * i / 96000) * (0.5 - 0.5 * cos(2 * PI * i / 1024)) / 256).toFloat()
            }
        assertTrue(magnitude(input, 96000, 30000.0) > 0.9)
        val result = ImpulseResponseResampler.resample(wav(input, 96000), 48000)
        assertTrue("30 kHz must not alias to 18 kHz", magnitude(result, 48000, 18000.0) < 0.0001)
    }

    @Test fun channelsStayIndependent() {
        val input = FloatArray(258).also { it[0] = 1f }
        val result = ImpulseResponseResampler.resample(wav(input, channels = 2), 96000)
        assertEquals(1.0, result.filterIndexed { i, _ -> i % 2 == 0 }.sumOf { it.toDouble() }, 0.0001)
        assertTrue(result.filterIndexed { i, _ -> i % 2 == 1 }.all { it == 0f })
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsInvalidRate() {
        ImpulseResponseResampler.resample(wav(floatArrayOf(1f), 0), 48000)
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsNonFiniteCoefficients() {
        ImpulseResponseResampler.resample(wav(floatArrayOf(Float.NaN)), 48000)
    }

    @Test(expected = InterruptedException::class)
    fun preparationCanBeCancelled() {
        ImpulseResponseResampler.resample(wav(FloatArray(2048)), 48000) { throw InterruptedException() }
    }
}
