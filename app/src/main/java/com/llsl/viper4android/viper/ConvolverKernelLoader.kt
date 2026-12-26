package com.llsl.viper4android.viper

import com.llsl.viper4android.utils.DecodedWav
import com.llsl.viper4android.utils.ImpulseResponseResampler
import com.llsl.viper4android.utils.WavDecoder
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.CRC32

/** Serialised by its caller; the decoded/prepared cache is independent of driver instance lifetime. */
internal class ConvolverKernelLoader {
    private data class FileKey(
        val path: String,
        val size: Long,
        val modified: Long,
    )

    private data class PreparedKey(
        val file: FileKey,
        val rate: Int,
    )

    private data class UploadKey(
        val prepared: PreparedKey,
        val generation: Long,
    )

    private class Prepared(
        val samples: FloatArray,
        val channels: Int,
        val sourceRate: Int,
        val crc: Int,
        val id: Int,
    )

    private val decoded =
        object : LinkedHashMap<FileKey, DecodedWav>(4, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<FileKey, DecodedWav>?) = size > 3
        }
    private val prepared =
        object : LinkedHashMap<PreparedKey, Prepared>(4, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<PreparedKey, Prepared>?) = size > 3
        }
    private var uploaded: UploadKey? = null

    @Volatile
    var loadedKernel: LoadedKernelInfo? = null
        private set

    fun load(
        file: File,
        targetRate: Int,
        generation: Long,
        force: Boolean,
        currentKernelId: Int,
        isCurrent: () -> Boolean,
        send: (Int, ParamValue) -> Boolean,
        checkCancelled: () -> Unit = {},
    ): Boolean {
        require(file.isFile) { "Kernel file missing: ${file.name}" }
        val key = PreparedKey(FileKey(file.absolutePath, file.length(), file.lastModified()), targetRate)
        val uploadKey = UploadKey(key, generation)
        val cached = prepared[key]
        if (!force && uploaded == uploadKey && cached != null && currentKernelId == cached.id) return false

        val kernel =
            cached ?: run {
                val wav = decoded.getOrPut(key.file) { WavDecoder.decode(file.readBytes()) }
                val samples = ImpulseResponseResampler.resample(wav, targetRate, checkCancelled)
                val crc = CRC32()
                val word = ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN)
                for (sample in samples) {
                    word.clear()
                    word.putFloat(sample)
                    crc.update(word.array())
                }
                // Include both content and target rate. Zero denotes "no kernel" in driver status.
                val id = (31 * crc.value.toInt() + targetRate).let { if (it == 0) 1 else it }
                Prepared(samples, wav.channels, wav.sampleRate, crc.value.toInt(), id).also { prepared[key] = it }
            }
        checkCancelled()
        if (!isCurrent()) return false

        fun dispatch(
            param: Int,
            value: ParamValue,
        ) {
            checkCancelled()
            check(isCurrent()) { "Effect or kernel selection changed during upload" }
            check(send(param, value)) { "Kernel transaction failed: $param" }
        }
        // Mark only a fully completed transaction sequence as uploaded. A retry starts with
        // PREPARE, replacing any partial buffer left by cancellation or a failed Binder call.
        uploaded = null
        loadedKernel = null
        dispatch(ViperParams.PARAM_CONVOLVER_ENABLE, ParamValue.Bool(false))
        dispatch(ViperParams.PARAM_CONVOLVER_PREPARE_BUFFER, ParamValue.Ints(intArrayOf(kernel.samples.size, kernel.channels, 0)))
        var offset = 0
        while (offset < kernel.samples.size) {
            val end = minOf(offset + 2046, kernel.samples.size)
            dispatch(ViperParams.PARAM_CONVOLVER_SET_BUFFER, ParamValue.Floats(kernel.samples.copyOfRange(offset, end)))
            offset = end
        }
        dispatch(ViperParams.PARAM_CONVOLVER_COMMIT_BUFFER, ParamValue.Ints(intArrayOf(kernel.samples.size, kernel.crc, kernel.id)))
        dispatch(ViperParams.PARAM_CONVOLVER_ENABLE, ParamValue.Bool(true))
        if (isCurrent()) {
            uploaded = uploadKey
            loadedKernel = LoadedKernelInfo(file.name, kernel.sourceRate, targetRate, kernel.id, generation)
        }
        return true
    }
}
