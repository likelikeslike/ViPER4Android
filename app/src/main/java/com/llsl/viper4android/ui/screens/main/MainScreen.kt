package com.llsl.viper4android.ui.screens.main

import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.rememberTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SpeakerGroup
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FabPosition
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.zIndex
import androidx.core.net.toUri
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.llsl.viper4android.R
import com.llsl.viper4android.effect.EffectState
import com.llsl.viper4android.ui.components.UiDimens
import com.llsl.viper4android.ui.screens.debug.DebugLogDialog
import com.llsl.viper4android.ui.screens.device.DeviceDialog
import com.llsl.viper4android.ui.screens.preset.PresetDialog
import com.llsl.viper4android.ui.screens.settings.AppFilterDialog
import com.llsl.viper4android.ui.screens.settings.SettingsDialog
import com.llsl.viper4android.ui.screens.settings.UpdateDialog
import com.llsl.viper4android.ui.screens.status.DriverStatusDialog
import com.llsl.viper4android.ui.theme.master_on_container_dark
import com.llsl.viper4android.ui.theme.master_on_container_light
import com.llsl.viper4android.ui.theme.master_on_onContainer_dark
import com.llsl.viper4android.ui.theme.master_on_onContainer_light
import com.llsl.viper4android.ui.theme.status_active_green
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.time.Duration.Companion.milliseconds

@Composable
fun MainScreen(viewModel: MainViewModel = hiltViewModel()) {
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        viewModel.saveSettingsOnBackground()
    }

    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val presets by viewModel.presetList.collectAsStateWithLifecycle()
    val deviceSettings by viewModel.deviceSettingsList.collectAsStateWithLifecycle()
    val driverStatus by viewModel.driverStatus.collectAsStateWithLifecycle()
    val autoStart by viewModel.autoStartEnabled.collectAsStateWithLifecycle()
    val globalMode by viewModel.globalModeEnabled.collectAsStateWithLifecycle()
    val effectOrder by viewModel.effectOrder.collectAsStateWithLifecycle()
    val hiddenEffects by viewModel.hiddenEffects.collectAsStateWithLifecycle()
    val effectLayoutLoaded by viewModel.effectLayoutLoaded.collectAsStateWithLifecycle()
    val effectSettingsLoaded by viewModel.effectSettingsLoaded.collectAsStateWithLifecycle()
    val aidlMode by viewModel.aidlModeEnabled.collectAsStateWithLifecycle()
    val debugMode by viewModel.debugModeEnabled.collectAsStateWithLifecycle()
    val updateState by viewModel.updateState.collectAsStateWithLifecycle()
    val excludedApps by viewModel.excludedApps.collectAsStateWithLifecycle()
    val includedApps by viewModel.includedApps.collectAsStateWithLifecycle()
    val appFilterMode by viewModel.appFilterMode.collectAsStateWithLifecycle()

    var showPresetDialog by remember { mutableStateOf(false) }
    var showDriverStatusDialog by remember { mutableStateOf(false) }
    var showSettingsDialog by remember { mutableStateOf(false) }
    var showDebugLog by remember { mutableStateOf(false) }
    var showDeviceDialog by remember { mutableStateOf(false) }
    var showAppFilterDialog by remember { mutableStateOf(false) }
    var isEditingEffects by remember { mutableStateOf(false) }
    val effectActions = remember { MutableTransitionState(false) }
    val effectActionsTransition = rememberTransition(effectActions, label = "effectActions")
    var finishingEdit by remember { mutableStateOf(false) }
    var draftEffectOrder by remember { mutableStateOf(effectOrder) }
    var draftHiddenEffects by remember { mutableStateOf(hiddenEffects) }
    var editSessionVersion by remember { mutableIntStateOf(0) }

    fun finishEditing() {
        finishingEdit = true
        effectActions.targetState = false
    }

    LaunchedEffect(finishingEdit, effectActions.isIdle) {
        if (finishingEdit && effectActions.isIdle) {
            isEditingEffects = false
            finishingEdit = false
            editSessionVersion++
        }
    }

    BackHandler(enabled = isEditingEffects) {
        finishEditing()
    }

    val context = LocalContext.current
    val appVersionName =
        remember {
            try {
                context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: ""
            } catch (_: Exception) {
                ""
            }
        }

    val clearAllProgressStr = stringResource(R.string.preset_clear_all_progress)
    val clearedStr = stringResource(R.string.preset_cleared)

    if (showAppFilterDialog) {
        AppFilterDialog(
            filterMode = appFilterMode,
            onFilterModeChange = viewModel::setAppFilterMode,
            excludedApps = excludedApps,
            includedApps = includedApps,
            onToggleExcluded = viewModel::setAppExcluded,
            onToggleIncluded = viewModel::setAppIncluded,
            loadInstalledApps = viewModel::loadInstalledApps,
            onDismiss = { showAppFilterDialog = false },
        )
    }

    if (showPresetDialog) {
        PresetDialog(
            presets = presets,
            onSave = viewModel::savePreset,
            onLoad = { id ->
                viewModel.loadPreset(id)
                showPresetDialog = false
            },
            onDelete = viewModel::deletePreset,
            onRename = viewModel::renamePreset,
            onUpdate = viewModel::updatePreset,
            onClearAll = {
                viewModel.clearAllPresets(
                    notificationTitle = clearAllProgressStr,
                    successStr = clearedStr,
                ) { count ->
                    Toast.makeText(context, "$clearedStr: $count", Toast.LENGTH_SHORT).show()
                }
            },
            onDismiss = { showPresetDialog = false },
        )
    }

    if (showDriverStatusDialog) {
        LaunchedEffect(Unit) {
            while (true) {
                viewModel.queryDriverStatus()
                delay(500.milliseconds)
            }
        }
        DriverStatusDialog(
            driverStatus = driverStatus,
            onDismiss = { showDriverStatusDialog = false },
        )
    }

    if (showDebugLog) {
        DebugLogDialog(
            onDisableDebug = {
                viewModel.disableDebugMode()
                showDebugLog = false
            },
            onDismiss = { showDebugLog = false },
        )
    }

    if (showDeviceDialog) {
        DeviceDialog(
            devices = deviceSettings,
            activeDeviceId = state.activeDeviceId,
            onRename = viewModel::renameDevice,
            onLoad = viewModel::loadDevicePreset,
            onUpdate = viewModel::saveDevicePreset,
            onDelete = viewModel::deleteDeviceSettings,
            onDismiss = { showDeviceDialog = false },
        )
    }

    val importSuccessStr = stringResource(R.string.import_success)
    val importFailedStr = stringResource(R.string.import_failed)
    val importPresetStr = stringResource(R.string.settings_import_preset)
    val importPresetLauncher =
        rememberLauncherForActivityResult(
            contract = ActivityResultContracts.OpenMultipleDocuments(),
        ) { uris ->
            if (uris.isNotEmpty()) {
                viewModel.importPresetFiles(uris, notificationTitle = importPresetStr, successStr = importSuccessStr) { success ->
                    val msg = if (success) importSuccessStr else importFailedStr
                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                }
            }
        }

    val importKernelStr = stringResource(R.string.settings_import_kernel)
    val importKernelLauncher =
        rememberLauncherForActivityResult(
            contract = ActivityResultContracts.OpenMultipleDocuments(),
        ) { uris ->
            if (uris.isNotEmpty()) {
                viewModel.importKernels(uris, notificationTitle = importKernelStr, successStr = importSuccessStr) { success ->
                    val msg = if (success) importSuccessStr else importFailedStr
                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                }
            }
        }

    val importVdcStr = stringResource(R.string.settings_import_vdc)
    val importVdcLauncher =
        rememberLauncherForActivityResult(
            contract = ActivityResultContracts.OpenMultipleDocuments(),
        ) { uris ->
            if (uris.isNotEmpty()) {
                viewModel.importVdcs(uris, notificationTitle = importVdcStr, successStr = importSuccessStr) { success ->
                    val msg = if (success) importSuccessStr else importFailedStr
                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                }
            }
        }

    if (showSettingsDialog) {
        LaunchedEffect(Unit) { viewModel.queryDriverStatus() }
        SettingsDialog(
            autoStartEnabled = autoStart,
            globalModeEnabled = globalMode,
            appFilterMode = appFilterMode,
            excludedAppsCount = excludedApps.size,
            includedAppsCount = includedApps.size,
            aidlModeActive = aidlMode,
            debugModeEnabled = debugMode,
            onGlobalModeChanged = viewModel::toggleGlobalMode,
            onOpenAppFilter = { showAppFilterDialog = true },
            driverStatus = driverStatus,
            appVersionName = appVersionName,
            onAutoStartChanged = viewModel::toggleAutoStart,
            onImportPreset = { importPresetLauncher.launch(arrayOf("application/json")) },
            onImportKernel = {
                importKernelLauncher.launch(
                    arrayOf(
                        "audio/*",
                        "application/octet-stream",
                        "*/*",
                    ),
                )
            },
            onDebugUnlocked = viewModel::enableDebugMode,
            onImportVdc = { importVdcLauncher.launch(arrayOf("*/*")) },
            onCheckUpdate = { viewModel.checkForUpdate() },
            onDismiss = { showSettingsDialog = false },
        )
    }

    val updateCheckingStr = stringResource(R.string.update_checking)
    val updateNoApkStr = stringResource(R.string.update_no_apk_asset)
    val updateCheckFailedFmt = stringResource(R.string.update_check_failed)
    LaunchedEffect(updateState.checking) {
        if (updateState.checking) {
            Toast.makeText(context, updateCheckingStr, Toast.LENGTH_SHORT).show()
        }
    }
    LaunchedEffect(updateState.error) {
        val err = updateState.error
        if (err != null) {
            Toast.makeText(context, updateCheckFailedFmt.format(err), Toast.LENGTH_LONG).show()
            viewModel.dismissUpdate()
        }
    }
    updateState.release?.let { release ->
        UpdateDialog(
            release = release,
            currentVersion = appVersionName,
            upToDate = updateState.upToDate,
            downloading = updateState.downloading,
            downloadProgress = updateState.downloadProgress,
            onDownloadInstall = {
                viewModel.downloadAndInstall(release) {
                    Toast.makeText(context, updateNoApkStr, Toast.LENGTH_SHORT).show()
                }
            },
            onViewOnGithub = {
                context.startActivity(Intent(Intent.ACTION_VIEW, release.htmlUrl.toUri()))
            },
            onDismiss = { viewModel.dismissUpdate() },
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(stringResource(R.string.app_name))
                        val deviceName = state.activeDeviceName
                        if (deviceName.isNotEmpty()) {
                            val dotColor =
                                if (state.masterEnable) {
                                    status_active_green
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Canvas(modifier = Modifier.size(UiDimens.Small)) {
                                    drawCircle(dotColor)
                                }
                                Spacer(modifier = Modifier.width(UiDimens.Small))
                                Text(
                                    text = deviceName,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                )
                            }
                        }
                    }
                },
                colors =
                    TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        titleContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        actionIconContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    ),
                actions = {
                    if (!isEditingEffects) {
                        if (debugMode) {
                            IconButton(onClick = { showDebugLog = true }) {
                                Icon(
                                    Icons.Default.BugReport,
                                    contentDescription = stringResource(R.string.debug_log_title),
                                )
                            }
                        }
                        IconButton(onClick = { showDeviceDialog = true }) {
                            Icon(
                                Icons.Filled.SpeakerGroup,
                                contentDescription = stringResource(R.string.menu_devices),
                            )
                        }
                        IconButton(onClick = { showDriverStatusDialog = true }) {
                            Icon(
                                Icons.Default.Info,
                                contentDescription = stringResource(R.string.menu_driver_status),
                            )
                        }
                        IconButton(onClick = { showPresetDialog = true }) {
                            Icon(
                                Icons.Default.LibraryMusic,
                                contentDescription = stringResource(R.string.menu_presets),
                            )
                        }
                        IconButton(onClick = { showSettingsDialog = true }) {
                            Icon(
                                Icons.Default.Settings,
                                contentDescription = stringResource(R.string.menu_settings),
                            )
                        }
                    }
                },
            )
        },
        floatingActionButton = {
            if (effectSettingsLoaded) {
                val masterOn = state.masterEnable
                val darkTheme = isSystemInDarkTheme()
                val containerColor =
                    when {
                        !masterOn -> MaterialTheme.colorScheme.errorContainer
                        darkTheme -> master_on_container_dark
                        else -> master_on_container_light
                    }
                val onContainerColor =
                    when {
                        !masterOn -> MaterialTheme.colorScheme.onErrorContainer
                        darkTheme -> master_on_onContainer_dark
                        else -> master_on_onContainer_light
                    }
                Box(contentAlignment = Alignment.BottomEnd) {
                    effectActionsTransition.AnimatedVisibility(
                        visible = { it },
                        modifier = Modifier.offset(x = -(UiDimens.FabSize + UiDimens.FabMenuSpacing)),
                        enter =
                            fadeIn(tween(160)) +
                                scaleIn(initialScale = 0.7f, animationSpec = tween(180)) +
                                slideInHorizontally(animationSpec = tween(180)) { it },
                        exit =
                            fadeOut(tween(100)) +
                                scaleOut(targetScale = 0.7f, animationSpec = tween(120)) +
                                slideOutHorizontally(animationSpec = tween(120)) { it },
                    ) {
                        FloatingActionButton(
                            onClick = {
                                if (!effectActions.targetState) return@FloatingActionButton
                                if (isEditingEffects) {
                                    finishEditing()
                                } else {
                                    viewModel.setMasterEnabled(!masterOn)
                                    effectActions.targetState = false
                                }
                            },
                            containerColor = if (isEditingEffects) MaterialTheme.colorScheme.surfaceContainerHigh else containerColor,
                            contentColor = if (isEditingEffects) MaterialTheme.colorScheme.onSurface else onContainerColor,
                        ) {
                            Icon(
                                imageVector = if (isEditingEffects) Icons.Default.Close else Icons.Default.PowerSettingsNew,
                                contentDescription = null,
                            )
                        }
                    }
                    effectActionsTransition.AnimatedVisibility(
                        visible = { it },
                        modifier =
                            Modifier.offset(y = -(UiDimens.FabSize + UiDimens.FabMenuSpacing)),
                        enter =
                            fadeIn(tween(160, delayMillis = 35)) +
                                scaleIn(initialScale = 0.7f, animationSpec = tween(180, delayMillis = 35)) +
                                slideInVertically(animationSpec = tween(180, delayMillis = 35)) { it },
                        exit =
                            fadeOut(tween(90)) +
                                scaleOut(targetScale = 0.7f, animationSpec = tween(110)) +
                                slideOutVertically(animationSpec = tween(110)) { it },
                    ) {
                        FloatingActionButton(
                            onClick = {
                                if (!effectActions.targetState) return@FloatingActionButton
                                if (isEditingEffects) {
                                    val enabledIds = effectOrderEnabledIds(state)
                                    viewModel.saveEffectLayout(draftEffectOrder, draftHiddenEffects - enabledIds)
                                    finishEditing()
                                } else {
                                    draftEffectOrder = effectOrder
                                    draftHiddenEffects = hiddenEffects
                                    isEditingEffects = true
                                    effectActions.targetState = true
                                }
                            },
                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        ) {
                            Icon(
                                imageVector = if (isEditingEffects) Icons.Default.Check else Icons.Default.Edit,
                                contentDescription = null,
                            )
                        }
                    }
                    FloatingActionButton(
                        onClick = { if (!finishingEdit) effectActions.targetState = !effectActions.targetState },
                        shape = MaterialTheme.shapes.large,
                        containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                        contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                    ) {
                        Icon(imageVector = Icons.Default.MoreVert, contentDescription = null)
                    }
                }
            }
        },
        floatingActionButtonPosition = FabPosition.End,
    ) { paddingValues ->
        if (effectLayoutLoaded && effectSettingsLoaded) {
            EffectList(
                state = state,
                viewModel = viewModel,
                editing = isEditingEffects,
                order = if (isEditingEffects) draftEffectOrder else effectOrder,
                hiddenEffects = if (isEditingEffects) draftHiddenEffects else hiddenEffects,
                actionsExpanded = effectActions.targetState,
                editSessionVersion = editSessionVersion,
                onMoveEffect = { from, to ->
                    val hiddenIds = draftHiddenEffects - effectOrderEnabledIds(state)
                    draftEffectOrder = moveVisibleEffect(draftEffectOrder, hiddenIds, from, to)
                },
                onToggleHidden = { id, hidden ->
                    val [newOrder, newHidden] = updateHiddenEffect(draftEffectOrder, draftHiddenEffects, id, hidden)
                    draftEffectOrder = newOrder
                    draftHiddenEffects = newHidden
                },
                modifier = Modifier.padding(paddingValues),
            )
        }
    }
}

@Composable
private fun EffectList(
    state: EffectState,
    viewModel: MainViewModel,
    editing: Boolean,
    order: List<String>,
    hiddenEffects: Set<String>,
    actionsExpanded: Boolean,
    editSessionVersion: Int,
    onMoveEffect: (String, String) -> Unit,
    onToggleHidden: (String, Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val targetAlpha = if (state.masterEnable) 1f else 0.38f
    val alpha by animateFloatAsState(
        targetValue = targetAlpha,
        animationSpec = tween(durationMillis = 200),
        label = "effectListAlpha",
    )
    val bottomPadding by animateDpAsState(
        targetValue = if (actionsExpanded) UiDimens.FabMenuListPadding else UiDimens.FabListPadding,
        animationSpec = tween(180),
        label = "effectListBottomPadding",
    )
    val effectCards =
        listOf(
            EffectCardItem("playbackGainControl", stringResource(R.string.section_agc), state.playbackGainControl.enable) {
                PlaybackGainSection(state, viewModel)
            },
            EffectCardItem("lufs", stringResource(R.string.section_lufs_targeting), state.lufs.enable) {
                LUFSTargetingSection(state, viewModel)
            },
            EffectCardItem("multibandCompressor", stringResource(R.string.section_multiband_compressor), state.multibandCompressor.enable) {
                MultibandCompressorSection(state, viewModel)
            },
            EffectCardItem("fetCompressor", stringResource(R.string.section_fet_compressor), state.fetCompressor.enable) {
                FetCompressorSection(state, viewModel)
            },
            EffectCardItem("ddc", stringResource(R.string.section_ddc), state.ddc.enable) { DdcSection(state, viewModel) },
            EffectCardItem("spectrumExtension", stringResource(R.string.section_spectrum_extension), state.spectrumExtension.enable) {
                SpectrumExtensionSection(state, viewModel)
            },
            EffectCardItem("equalizer", stringResource(R.string.section_equalizer), state.eq.enable) {
                EqualizerSection(state, viewModel)
            },
            EffectCardItem("dynamicEq", stringResource(R.string.section_dynamic_eq), state.dynamicEq.enable) {
                DynamicEqSection(state, viewModel)
            },
            EffectCardItem("convolver", stringResource(R.string.section_convolver), state.convolver.enable) {
                ConvolverSection(state, viewModel)
            },
            EffectCardItem("fieldSurround", stringResource(R.string.section_field_surround), state.fieldSurround.enable) {
                FieldSurroundSection(state, viewModel)
            },
            EffectCardItem("diffSurround", stringResource(R.string.section_diff_surround), state.diffSurround.enable) {
                DiffSurroundSection(state, viewModel)
            },
            EffectCardItem("stereoImager", stringResource(R.string.section_stereo_imager), state.stereoImager.enable) {
                StereoImagerSection(state, viewModel)
            },
            EffectCardItem("headphoneSurround", stringResource(R.string.section_headphone_surround), state.headphoneSurround.enable) {
                HeadphoneSurroundSection(state, viewModel)
            },
            EffectCardItem("reverb", stringResource(R.string.section_reverb), state.reverb.enable) {
                ReverberationSection(state, viewModel)
            },
            EffectCardItem("dynamicSystem", stringResource(R.string.section_dynamic_system), state.dynamicSystem.enable) {
                DynamicSystemSection(state, viewModel)
            },
            EffectCardItem("tubeSimulator", stringResource(R.string.section_tube_simulator), state.tubeSimulator.enable) {
                TubeSimulatorSection(state, viewModel)
            },
            EffectCardItem("psychoacousticBass", stringResource(R.string.section_psycho_bass), state.psychoacousticBass.enable) {
                PsychoacousticBassSection(state, viewModel)
            },
            EffectCardItem("bass", stringResource(R.string.section_viper_bass), state.bass.enable) {
                ViperBassSection(state, viewModel)
            },
            EffectCardItem("bassMono", stringResource(R.string.section_viper_bass_mono), state.bassMono.enable) {
                ViperBassMonoSection(state, viewModel)
            },
            EffectCardItem("clarity", stringResource(R.string.section_viper_clarity), state.clarity.enable) {
                ViperClaritySection(state, viewModel)
            },
            EffectCardItem("cure", stringResource(R.string.section_cure), state.cure.enable) {
                AuditoryProtectionSection(state, viewModel)
            },
            EffectCardItem("analogX", stringResource(R.string.section_analogx), state.analogX.enable) {
                AnalogXSection(state, viewModel)
            },
            EffectCardItem("speakerCorrection", stringResource(R.string.section_speaker_optimization), state.speakerCorrection.enable) {
                SpeakerOptSection(state, viewModel)
            },
        ).associateBy(EffectCardItem::id)
    val orderedCards = order.mapNotNull(effectCards::get)
    val hiddenIds = hiddenEffects.filter { id -> effectCards[id]?.enabled == false }.toSet()
    val visibleCards = orderedCards.filterNot { it.id in hiddenIds }
    val hiddenCards = orderedCards.filter { it.id in hiddenIds }
    val listState = rememberLazyListState()
    val density = LocalDensity.current
    val visibleIds by rememberUpdatedState(visibleCards.mapTo(hashSetOf(), EffectCardItem::id))
    val currentOnMove by rememberUpdatedState(onMoveEffect)
    var draggedId by remember { mutableStateOf<String?>(null) }
    var draggedTop by remember { mutableFloatStateOf(0f) }
    var pendingIndex by remember { mutableStateOf<Int?>(null) }

    fun moveDraggedItem(id: String) {
        val items = listState.layoutInfo.visibleItemsInfo
        val dragged = items.firstOrNull { it.key == id } ?: return
        if (pendingIndex != null && dragged.index != pendingIndex) return
        pendingIndex = null
        val center = draggedTop + dragged.size / 2f
        val target =
            items
                .filter { it.key in visibleIds }
                .minByOrNull { abs(it.offset + it.size / 2f - center) }
        val targetId = target?.key as? String ?: return
        if (targetId != id) {
            pendingIndex = target.index
            currentOnMove(id, targetId)
        }
    }

    LaunchedEffect(draggedId) {
        val id = draggedId ?: return@LaunchedEffect
        var lastFrame = withFrameNanos { it }
        val edge = with(density) { UiDimens.FabSize.toPx() }
        while (true) {
            val frame = withFrameNanos { it }
            val seconds = (frame - lastFrame) / 1_000_000_000f
            lastFrame = frame
            val layout = listState.layoutInfo
            val item = layout.visibleItemsInfo.firstOrNull { it.key == id } ?: continue
            val center = draggedTop + item.size / 2f
            val speed =
                when {
                    center < layout.viewportStartOffset + edge -> (center - layout.viewportStartOffset - edge) / edge
                    center > layout.viewportEndOffset - edge -> (center - layout.viewportEndOffset + edge) / edge
                    else -> 0f
                }.coerceIn(-1f, 1f)
            if (speed != 0f) draggedTop += listState.scrollBy(speed * edge * 10f * seconds)
            moveDraggedItem(id)
        }
    }

    LazyColumn(
        state = listState,
        modifier = modifier.fillMaxSize().graphicsLayer { this.alpha = alpha },
        contentPadding = PaddingValues(bottom = bottomPadding),
    ) {
        item { Spacer(modifier = Modifier.height(UiDimens.Medium)) }
        item(key = "masterLimiter") {
            AnimatedContent(
                targetState = editing,
                modifier = Modifier.animateItem(placementSpec = spring(stiffness = Spring.StiffnessMediumLow)),
                transitionSpec = { fadeIn(tween(140)) togetherWith fadeOut(tween(100)) },
                label = "masterLimiterEditMode",
            ) { editMode ->
                if (editMode) {
                    MasterLimiterEditHeader()
                } else {
                    key(editSessionVersion) { MasterLimiterRows(state, viewModel) }
                }
            }
        }
        items(visibleCards, key = EffectCardItem::id) { card ->
            val dragging = draggedId == card.id
            AnimatedContent(
                targetState = editing,
                modifier =
                    if (dragging) {
                        Modifier.zIndex(1f).graphicsLayer {
                            val item = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == card.id }
                            translationY = if (item != null) draggedTop - item.offset else 0f
                        }
                    } else {
                        Modifier.animateItem(placementSpec = spring(stiffness = Spring.StiffnessMediumLow))
                    },
                transitionSpec = { fadeIn(tween(140)) togetherWith fadeOut(tween(100)) },
                label = "effectEditMode",
            ) { editMode ->
                if (editMode) {
                    EffectEditRow(
                        card = card,
                        dragHandle =
                            Modifier.pointerInput(card.id) {
                                fun finishDrag() {
                                    draggedId = null
                                    pendingIndex = null
                                }
                                detectDragGesturesAfterLongPress(
                                    onDragStart = {
                                        listState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == card.id }?.let {
                                            draggedTop = it.offset.toFloat()
                                            draggedId = card.id
                                        }
                                    },
                                    onDragEnd = { finishDrag() },
                                    onDragCancel = { finishDrag() },
                                    onDrag = { change, amount ->
                                        change.consume()
                                        if (draggedId == card.id) {
                                            draggedTop += amount.y
                                            moveDraggedItem(card.id)
                                        }
                                    },
                                )
                            },
                        onHide = { onToggleHidden(card.id, true) },
                    )
                } else {
                    key(card.id, editSessionVersion) { card.content() }
                }
            }
        }
        if (editing && hiddenCards.isNotEmpty()) {
            item(key = "hiddenEffectsHeader") {
                Text(
                    text = stringResource(R.string.effect_hidden_section),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = UiDimens.Standard, vertical = UiDimens.Large),
                )
            }
            items(hiddenCards, key = { "hidden-${it.id}" }) { card ->
                AnimatedVisibility(
                    visible = true,
                    modifier = Modifier.animateItem(placementSpec = spring(stiffness = Spring.StiffnessMediumLow)),
                    enter = fadeIn(tween(150)) + androidx.compose.animation.expandVertically(tween(150)),
                    exit = fadeOut(tween(100)) + androidx.compose.animation.shrinkVertically(tween(100)),
                ) {
                    EffectEditRow(
                        card = card,
                        hidden = true,
                        onRestore = { onToggleHidden(card.id, false) },
                    )
                }
            }
        }
    }
}

private data class EffectCardItem(
    val id: String,
    val title: String,
    val enabled: Boolean,
    val content: @Composable () -> Unit,
)

@Composable
private fun EffectEditRow(
    card: EffectCardItem,
    dragHandle: Modifier = Modifier,
    hidden: Boolean = false,
    onHide: () -> Unit = {},
    onRestore: () -> Unit = {},
) {
    Card(
        modifier = Modifier.fillMaxWidth().padding(horizontal = UiDimens.Standard, vertical = UiDimens.XSmall),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = UiDimens.Standard, vertical = UiDimens.Large),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (!hidden) {
                Box(
                    modifier = Modifier.size(UiDimens.SwitchSlotHeight).then(dragHandle),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Default.DragHandle,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(UiDimens.IconLarge),
                    )
                }
                Spacer(modifier = Modifier.width(UiDimens.Standard))
            }
            Text(
                text = card.title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            Switch(checked = card.enabled, onCheckedChange = null, enabled = false)
            if (hidden) {
                IconButton(onClick = onRestore) {
                    Icon(Icons.Default.Visibility, contentDescription = null)
                }
            } else if (!card.enabled) {
                IconButton(onClick = onHide) {
                    Icon(Icons.Default.VisibilityOff, contentDescription = null)
                }
            }
        }
    }
}

@Composable
private fun MasterLimiterEditHeader() {
    Card(
        modifier = Modifier.fillMaxWidth().padding(horizontal = UiDimens.Standard, vertical = UiDimens.XSmall),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Text(
            text = stringResource(R.string.section_master_limiter),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(horizontal = UiDimens.Standard, vertical = UiDimens.Large),
        )
    }
}

private fun moveVisibleEffect(
    order: List<String>,
    hidden: Set<String>,
    from: String,
    to: String,
): List<String> {
    val visible = order.filterNot(hidden::contains).toMutableList()
    val fromIndex = visible.indexOf(from)
    val toIndex = visible.indexOf(to)
    if (fromIndex == -1 || toIndex == -1) return order
    visible.add(toIndex, visible.removeAt(fromIndex))
    return visible + order.filter(hidden::contains)
}

private fun updateHiddenEffect(
    order: List<String>,
    hidden: Set<String>,
    id: String,
    shouldHide: Boolean,
): Pair<List<String>, Set<String>> {
    if (shouldHide) return order to (hidden + id)
    val remainingHidden = hidden - id
    val visible = order.filterNot(hidden::contains) + id
    val hiddenOrder = order.filter(remainingHidden::contains)
    return (visible + hiddenOrder) to remainingHidden
}

private fun effectOrderEnabledIds(state: EffectState): Set<String> =
    buildSet {
        if (state.playbackGainControl.enable) add("playbackGainControl")
        if (state.lufs.enable) add("lufs")
        if (state.multibandCompressor.enable) add("multibandCompressor")
        if (state.fetCompressor.enable) add("fetCompressor")
        if (state.ddc.enable) add("ddc")
        if (state.spectrumExtension.enable) add("spectrumExtension")
        if (state.eq.enable) add("equalizer")
        if (state.dynamicEq.enable) add("dynamicEq")
        if (state.convolver.enable) add("convolver")
        if (state.fieldSurround.enable) add("fieldSurround")
        if (state.diffSurround.enable) add("diffSurround")
        if (state.stereoImager.enable) add("stereoImager")
        if (state.headphoneSurround.enable) add("headphoneSurround")
        if (state.reverb.enable) add("reverb")
        if (state.dynamicSystem.enable) add("dynamicSystem")
        if (state.tubeSimulator.enable) add("tubeSimulator")
        if (state.psychoacousticBass.enable) add("psychoacousticBass")
        if (state.bass.enable) add("bass")
        if (state.bassMono.enable) add("bassMono")
        if (state.clarity.enable) add("clarity")
        if (state.cure.enable) add("cure")
        if (state.analogX.enable) add("analogX")
        if (state.speakerCorrection.enable) add("speakerCorrection")
    }
