package com.llsl.viper4android.utils

import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import java.math.BigDecimal
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.file.FileAlreadyExistsException
import java.nio.file.Files

object KernelFiles {
    fun rateInKhz(rate: Int): String = BigDecimal.valueOf(rate.toLong(), 3).stripTrailingZeros().toPlainString()

    /** Float WAV preserves IR coefficients outside [-1, 1] as well as small filter tails. */
    fun writeFloatWav(
        output: OutputStream,
        samples: FloatArray,
        channels: Int,
        sampleRate: Int,
    ) {
        require(channels in 1..2 && samples.isNotEmpty() && samples.size % channels == 0)
        require(sampleRate in 8_000..384_000 && samples.all { it.isFinite() })
        require(samples.size.toLong() * 4 + 48 <= Int.MAX_VALUE)
        val dataSize = samples.size * 4
        val header = ByteBuffer.allocate(56).order(ByteOrder.LITTLE_ENDIAN)
        header.put("RIFF".toByteArray(Charsets.US_ASCII)).putInt(dataSize + 48)
        header.put("WAVEfmt ".toByteArray(Charsets.US_ASCII)).putInt(16)
        header.putShort(3).putShort(channels.toShort()).putInt(sampleRate)
        header.putInt(sampleRate * channels * 4).putShort((channels * 4).toShort()).putShort(32)
        header.put("fact".toByteArray(Charsets.US_ASCII)).putInt(4).putInt(samples.size / channels)
        header.put("data".toByteArray(Charsets.US_ASCII)).putInt(dataSize)
        output.write(header.array())
        val buffer = ByteBuffer.allocate(16_384).order(ByteOrder.LITTLE_ENDIAN)
        for (sample in samples) {
            if (!buffer.hasRemaining()) {
                output.write(buffer.array())
                buffer.clear()
            }
            buffer.putFloat(sample)
        }
        if (buffer.position() > 0) output.write(buffer.array(), 0, buffer.position())
    }

    fun saveResampled(
        source: File,
        targetRate: Int,
        checkCancelled: () -> Unit = {},
    ): File {
        val decoded = WavDecoder.decode(source.readBytes())
        val samples = ImpulseResponseResampler.resample(decoded, targetRate, checkCancelled)
        checkCancelled()
        val directory = requireNotNull(source.parentFile)
        val temporary = File.createTempFile(".kernel-", ".tmp", directory)
        try {
            FileOutputStream(temporary).use { stream ->
                val buffered = BufferedOutputStream(stream)
                writeFloatWav(buffered, samples, decoded.channels, targetRate)
                buffered.flush()
                stream.fd.sync()
            }
            // Never replace the source or an existing export, including on repeated clicks.
            val stem = "${source.nameWithoutExtension} | ${rateInKhz(targetRate)} kHz"
            var suffix = 0
            while (true) {
                checkCancelled()
                val name = if (suffix == 0) "$stem.wav" else "$stem ($suffix).wav"
                val destination = File(directory, name)
                try {
                    Files.move(temporary.toPath(), destination.toPath())
                    return destination
                } catch (_: FileAlreadyExistsException) {
                    suffix++
                }
            }
        } finally {
            temporary.delete()
        }
    }
}
