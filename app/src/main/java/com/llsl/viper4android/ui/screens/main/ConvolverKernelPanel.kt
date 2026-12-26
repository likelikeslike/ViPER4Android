package com.llsl.viper4android.ui.screens.main

import android.widget.Toast
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.llsl.viper4android.R
import com.llsl.viper4android.utils.KernelFiles
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

@Composable
fun ConvolverKernelPanel(
    fileName: String,
    enabled: Boolean,
    viewModel: MainViewModel,
) {
    if (fileName.isEmpty()) return
    val observed by viewModel.convolverDetails.collectAsStateWithLifecycle()
    val saving by viewModel.savingKernel.collectAsStateWithLifecycle()
    val details = observed.takeIf { it.fileName == fileName } ?: ConvolverDetails(fileName = fileName)
    val lifecycleOwner = LocalLifecycleOwner.current
    val context = LocalContext.current
    val saveFailedMessage = stringResource(R.string.kernel_save_failed)
    val savedMessageFormat = stringResource(R.string.kernel_saved)
    LaunchedEffect(fileName, lifecycleOwner) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (isActive) {
                viewModel.refreshConvolverDetails()
                delay(500)
            }
        }
    }

    val unknown = stringResource(R.string.kernel_rate_unknown)
    val source = details.sourceRate?.let(KernelFiles::rateInKhz)
    val target = details.targetRate?.let(KernelFiles::rateInKhz)
    val status =
        when (details.processingState(enabled)) {
            KernelProcessingState.INACTIVE -> stringResource(R.string.kernel_status_inactive)
            KernelProcessingState.WAITING -> stringResource(R.string.kernel_status_waiting)
            KernelProcessingState.PREPARING -> stringResource(R.string.kernel_status_preparing)
            KernelProcessingState.NATIVE -> stringResource(R.string.kernel_status_native)
            KernelProcessingState.RESAMPLED -> stringResource(R.string.kernel_status_resampled, source.orEmpty(), target.orEmpty())
            KernelProcessingState.UNREADABLE -> stringResource(R.string.kernel_status_unreadable)
        }
    val fileRateLabel =
        if (source == null) {
            stringResource(R.string.kernel_file_rate_unknown)
        } else {
            stringResource(R.string.kernel_file_rate, source)
        }
    Column {
        Text(
            text = fileRateLabel,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = if (target == null) unknown else stringResource(R.string.kernel_target_rate, target),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = status,
            style = MaterialTheme.typography.bodySmall,
            color = if (details.unreadable) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
        )
        TextButton(
            onClick = {
                viewModel.saveResampledKernel { saved ->
                    val message =
                        if (saved == null) {
                            saveFailedMessage
                        } else {
                            savedMessageFormat.format(saved)
                        }
                    Toast.makeText(context, message, Toast.LENGTH_LONG).show()
                }
            },
            enabled = details.canSaveResampled && !saving,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                when {
                    saving -> stringResource(R.string.kernel_saving)
                    target != null -> stringResource(R.string.kernel_save_rate_copy, target)
                    else -> stringResource(R.string.kernel_save_copy)
                },
            )
        }
    }
}
