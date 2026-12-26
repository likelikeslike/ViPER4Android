package com.llsl.viper4android.ui.screens.main

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ConvolverDetailsTest {
    @Test fun reportsResamplingOnlyOnceKernelIsLoaded() {
        val details = ConvolverDetails("test.irs", 44100, 96000)
        assertEquals(KernelProcessingState.PREPARING, details.processingState(true))
        assertEquals(KernelProcessingState.RESAMPLED, details.copy(loaded = true).processingState(true))
        assertTrue(details.canSaveResampled)
    }

    @Test fun matchingRateNeedsNoConversionOrDuplicateExport() {
        val details = ConvolverDetails("saved.wav", 96000, 96000, loaded = true)
        assertEquals(KernelProcessingState.NATIVE, details.processingState(true))
        assertFalse(details.canSaveResampled)
    }

    @Test fun unknownRateCannotBeSaved() {
        val details = ConvolverDetails("test.irs", 44100)
        assertEquals(KernelProcessingState.WAITING, details.processingState(true))
        assertFalse(details.canSaveResampled)
    }

    @Test fun disabledConvolverDoesNotClaimActiveResampling() {
        val details = ConvolverDetails("test.irs", 44100, 96000, loaded = true)
        assertEquals(KernelProcessingState.INACTIVE, details.processingState(false))
    }

    @Test fun unreadableFileCannotBeSaved() {
        val details = ConvolverDetails("broken.irs", targetRate = 96000, unreadable = true)
        assertEquals(KernelProcessingState.UNREADABLE, details.processingState(true))
        assertFalse(details.canSaveResampled)
    }
}
