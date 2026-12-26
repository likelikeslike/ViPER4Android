package com.llsl.viper4android.viper

import com.llsl.viper4android.utils.WavDecoder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

class ConvolverKernelLoaderTest {
    @get:Rule val temporary = TemporaryFolder()

    private fun kernel(
        rate: Int = 44100,
        frames: Int = 64,
    ): File {
        val dataSize = frames * 4
        val bytes = ByteBuffer.allocate(44 + dataSize).order(ByteOrder.LITTLE_ENDIAN)
        bytes.put("RIFF".toByteArray()).putInt(36 + dataSize).put("WAVEfmt ".toByteArray())
        bytes
            .putInt(16)
            .putShort(3)
            .putShort(1)
            .putInt(rate)
            .putInt(rate * 4)
            .putShort(4)
            .putShort(32)
        bytes.put("data".toByteArray()).putInt(dataSize)
        repeat(frames) { bytes.putFloat(if (it == 0) 1f else 0f) }
        return temporary.newFile().also { it.writeBytes(bytes.array()) }
    }

    private class Driver {
        var id = 0
        var failParam: Int? = null
        var commitCount = 0
        var uploadedSamples = 0
        var enabled = false
        val parameters = mutableListOf<Int>()

        fun send(
            param: Int,
            value: ParamValue,
        ): Boolean {
            parameters.add(param)
            if (failParam == param) return false
            when (param) {
                ViperParams.PARAM_CONVOLVER_PREPARE_BUFFER -> {
                    uploadedSamples = (value as ParamValue.Ints).v[0]
                }

                ViperParams.PARAM_CONVOLVER_COMMIT_BUFFER -> {
                    id = (value as ParamValue.Ints).v[2]
                    commitCount++
                }

                ViperParams.PARAM_CONVOLVER_ENABLE -> {
                    enabled = (value as ParamValue.Bool).v
                }
            }
            return true
        }
    }

    @Test fun decodesAdvertisedRate() {
        val decoded = WavDecoder.decode(kernel(44100).readBytes())
        assertEquals(44100, decoded.sampleRate)
        assertEquals(64, decoded.frameCount)
    }

    @Test(expected = IllegalArgumentException::class)
    fun decoderRejectsInvalidAdvertisedRate() {
        WavDecoder.decode(kernel(0).readBytes())
    }

    @Test fun sameInstanceSkipsButNewInstanceAndRateReload() {
        val loader = ConvolverKernelLoader()
        val file = kernel()
        val driver = Driver()

        fun load(
            rate: Int,
            generation: Long,
        ) = loader.load(file, rate, generation, false, driver.id, { true }, driver::send)
        assertTrue(load(48000, 1))
        val count48 = driver.uploadedSamples
        val id48 = driver.id
        assertFalse(load(48000, 1))
        assertEquals(1, driver.commitCount)
        assertTrue(load(48000, 2))
        assertTrue(load(96000, 2))
        assertNotEquals(id48, driver.id)
        assertTrue(driver.uploadedSamples > count48)
        assertTrue(load(48000, 2))
        assertEquals(id48, driver.id)
        assertEquals(count48, driver.uploadedSamples)
        assertTrue(driver.enabled)
    }

    @Test fun lostDriverKernelIsRestoredEvenWithoutGenerationChange() {
        val loader = ConvolverKernelLoader()
        val file = kernel()
        val driver = Driver()
        loader.load(file, 48000, 1, false, 0, { true }, driver::send)
        driver.id = 0
        assertTrue(loader.load(file, 48000, 1, false, driver.id, { true }, driver::send))
        assertEquals(2, driver.commitCount)
    }

    @Test fun failedUploadIsNotCachedAndRetryStartsWithPrepare() {
        val loader = ConvolverKernelLoader()
        val file = kernel(frames = 4096)
        val driver = Driver().also { it.failParam = ViperParams.PARAM_CONVOLVER_SET_BUFFER }
        assertThrows(IllegalStateException::class.java) {
            loader.load(file, 48000, 1, false, 0, { true }, driver::send)
        }
        assertEquals(0, driver.commitCount)
        assertFalse(driver.enabled)
        driver.failParam = null
        driver.parameters.clear()
        assertTrue(loader.load(file, 48000, 1, false, 0, { true }, driver::send))
        assertEquals(ViperParams.PARAM_CONVOLVER_PREPARE_BUFFER, driver.parameters[1])
        assertTrue(driver.enabled)
    }

    @Test fun failedEnableIsRetriedEvenIfCommitSucceeded() {
        val loader = ConvolverKernelLoader()
        val file = kernel()
        val driver = Driver()
        assertThrows(IllegalStateException::class.java) {
            loader.load(file, 48000, 1, false, 0, { true }, { param, value ->
                if (param == ViperParams.PARAM_CONVOLVER_ENABLE && value == ParamValue.Bool(true)) false else driver.send(param, value)
            })
        }
        assertTrue(loader.load(file, 48000, 1, false, driver.id, { true }, driver::send))
        assertTrue(driver.enabled)
    }

    @Test fun stalePreparationDoesNotTouchDriver() {
        val loader = ConvolverKernelLoader()
        val driver = Driver()
        assertFalse(loader.load(kernel(), 48000, 1, false, 0, { false }, driver::send))
        assertTrue(driver.parameters.isEmpty())
    }

    @Test fun sessionChangeDuringChunksCannotCommit() {
        val loader = ConvolverKernelLoader()
        val driver = Driver()
        var current = true
        assertThrows(IllegalStateException::class.java) {
            loader.load(kernel(frames = 4096), 48000, 1, false, 0, { current }, { param, value ->
                driver.send(param, value).also { if (param == ViperParams.PARAM_CONVOLVER_SET_BUFFER) current = false }
            })
        }
        assertEquals(0, driver.commitCount)
    }
}
