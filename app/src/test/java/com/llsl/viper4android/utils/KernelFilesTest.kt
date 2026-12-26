package com.llsl.viper4android.utils

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream

class KernelFilesTest {
    @get:Rule val temporary = TemporaryFolder()

    private fun source(rate: Int = 44100) =
        temporary.newFile("Sony Hi-Fi Groove On.irs").also { file ->
            file.outputStream().use { KernelFiles.writeFloatWav(it, floatArrayOf(2.25f, -0.125f, 0f, 0.000001f), 2, rate) }
        }

    @Test fun floatWavRoundTripsWithoutClippingOrQuantization() {
        val samples = floatArrayOf(2.25f, -3.5f, 0f, 0.00000001f)
        val bytes = ByteArrayOutputStream().also { KernelFiles.writeFloatWav(it, samples, 2, 96000) }.toByteArray()
        val decoded = WavDecoder.decode(bytes)
        assertEquals(96000, decoded.sampleRate)
        assertEquals(2, decoded.channels)
        assertEquals(2, decoded.frameCount)
        assertArrayEquals(samples, decoded.samples, 0f)
    }

    @Test fun savesTheSameCoefficientsAsLiveResamplingWithCorrectRate() {
        val source = source()
        val original = source.readBytes()
        val expected = ImpulseResponseResampler.resample(WavDecoder.decode(original), 96000)
        val saved = KernelFiles.saveResampled(source, 96000)
        assertEquals("Sony Hi-Fi Groove On | 96 kHz.wav", saved.name)
        assertEquals(source.parentFile, saved.parentFile)
        val decoded = WavDecoder.decode(saved.readBytes())
        assertEquals(96000, decoded.sampleRate)
        assertArrayEquals(expected, decoded.samples, 0f)
        assertArrayEquals(original, source.readBytes())
        // Selecting the saved file at its advertised rate cannot resample it a second time.
        assertSame(decoded.samples, ImpulseResponseResampler.resample(decoded, 96000))
    }

    @Test fun repeatedSavesNeverOverwriteAnExistingCopy() {
        val source = source()
        val first = KernelFiles.saveResampled(source, 48000)
        val originalCopy = first.readBytes()
        val second = KernelFiles.saveResampled(source, 48000)
        assertNotEquals(first, second)
        assertEquals("Sony Hi-Fi Groove On | 48 kHz (1).wav", second.name)
        assertArrayEquals(originalCopy, first.readBytes())
        assertArrayEquals(originalCopy, second.readBytes())
    }

    @Test fun cancellationAfterWritingDoesNotPublishPartialFile() {
        val source = source(48000)
        var checks = 0
        assertThrows(InterruptedException::class.java) {
            KernelFiles.saveResampled(source, 48000) {
                if (++checks == 2) throw InterruptedException()
            }
        }
        assertEquals(listOf(source.name), temporary.root.listFiles()!!.map { it.name })
    }

    @Test fun multiBufferOutputContainsEveryCoefficient() {
        val samples = FloatArray(10002) { (it % 1000) / 100f }
        val output = ByteArrayOutputStream()
        KernelFiles.writeFloatWav(output, samples, 2, 48000)
        assertArrayEquals(samples, WavDecoder.decode(output.toByteArray()).samples, 0f)
    }

    @Test fun usesExactFractionalRateInName() {
        assertEquals("44.1", KernelFiles.rateInKhz(44100))
        assertEquals("96", KernelFiles.rateInKhz(96000))
        assertEquals("22.05", KernelFiles.rateInKhz(22050))
        val saved = KernelFiles.saveResampled(source(48000), 44100)
        assertTrue(saved.name.endsWith(" | 44.1 kHz.wav"))
        assertFalse(temporary.root.listFiles()!!.any { it.extension == "tmp" })
    }
}
