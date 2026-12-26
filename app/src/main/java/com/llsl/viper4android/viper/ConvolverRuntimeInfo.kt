package com.llsl.viper4android.viper

data class LoadedKernelInfo(
    val fileName: String,
    val sourceRate: Int,
    val targetRate: Int,
    val kernelId: Int,
    val generation: Long,
)

data class ConvolverRuntimeInfo(
    val targetRate: Int? = null,
    val loadedKernel: LoadedKernelInfo? = null,
)
