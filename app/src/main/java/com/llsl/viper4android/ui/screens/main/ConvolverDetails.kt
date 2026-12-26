package com.llsl.viper4android.ui.screens.main

enum class KernelProcessingState { INACTIVE, WAITING, PREPARING, NATIVE, RESAMPLED, UNREADABLE }

data class ConvolverDetails(
    val fileName: String = "",
    val sourceRate: Int? = null,
    val targetRate: Int? = null,
    val loaded: Boolean = false,
    val unreadable: Boolean = false,
) {
    val canSaveResampled: Boolean
        get() = !unreadable && sourceRate != null && targetRate != null && sourceRate != targetRate

    fun processingState(enabled: Boolean): KernelProcessingState =
        when {
            unreadable -> KernelProcessingState.UNREADABLE
            !enabled -> KernelProcessingState.INACTIVE
            targetRate == null -> KernelProcessingState.WAITING
            !loaded -> KernelProcessingState.PREPARING
            sourceRate == targetRate -> KernelProcessingState.NATIVE
            else -> KernelProcessingState.RESAMPLED
        }
}
