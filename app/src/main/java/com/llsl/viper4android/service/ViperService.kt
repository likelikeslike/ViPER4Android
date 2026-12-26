package com.llsl.viper4android.service

import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Binder
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.lifecycle.LifecycleService
import androidx.lifecycle.lifecycleScope
import com.llsl.viper4android.R
import com.llsl.viper4android.SERVICE_CHANNEL_ID
import com.llsl.viper4android.audio.AudioDevice
import com.llsl.viper4android.audio.AudioOutputDetector
import com.llsl.viper4android.audio.AudioSessionMonitor
import com.llsl.viper4android.data.model.DeviceSettings
import com.llsl.viper4android.data.repository.ViperRepository
import com.llsl.viper4android.effect.EffectState
import com.llsl.viper4android.effect.deserializeEffectPrefs
import com.llsl.viper4android.effect.loadEffectStateFromPrefs
import com.llsl.viper4android.effect.serializeEffectPrefs
import com.llsl.viper4android.utils.FileLogger
import com.llsl.viper4android.viper.AidlTransport
import com.llsl.viper4android.viper.BulkKind
import com.llsl.viper4android.viper.ConvolverKernelLoader
import com.llsl.viper4android.viper.ConvolverRuntimeInfo
import com.llsl.viper4android.viper.DriverStatus
import com.llsl.viper4android.viper.EffectRegistry
import com.llsl.viper4android.viper.HidlTransport
import com.llsl.viper4android.viper.ParamValue
import com.llsl.viper4android.viper.ViperParams
import com.llsl.viper4android.viper.ViperTransport
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.io.File
import javax.inject.Inject

@AndroidEntryPoint
class ViperService : LifecycleService() {
    @Inject
    lateinit var repository: ViperRepository

    companion object {
        private const val NOTIFICATION_ID = 1

        const val ACTION_START = "com.llsl.viper4android.service.START"
        const val ACTION_STOP = "com.llsl.viper4android.service.STOP"
        const val ACTION_TOGGLE_MASTER = "com.llsl.viper4android.service.TOGGLE_MASTER"
        const val EXTRA_MASTER_ENABLED = "com.llsl.viper4android.service.EXTRA_MASTER_ENABLED"

        fun startService(context: Context) {
            val intent =
                Intent(context, ViperService::class.java).apply {
                    action = ACTION_START
                }
            context.startForegroundService(intent)
        }

        fun toggleMaster(
            context: Context,
            enabled: Boolean,
        ) {
            val intent =
                Intent(context, ViperService::class.java).apply {
                    action = ACTION_TOGGLE_MASTER
                    putExtra(EXTRA_MASTER_ENABLED, enabled)
                }
            context.startForegroundService(intent)
        }
    }

    inner class LocalBinder : Binder() {
        val service: ViperService get() = this@ViperService
    }

    private val binder = LocalBinder()
    private val effectRegistry = EffectRegistry()
    private lateinit var transport: ViperTransport
    private var useAidlTypeUuid: Boolean = true
    private var globalMode: Boolean = false
    private var audioOutputDetector: AudioOutputDetector? = null
    private var sessionMonitor: AudioSessionMonitor? = null
    private var stateProvider: (() -> EffectState)? = null
    private var lastUiState: EffectState? = null

    @Volatile
    private var excludedApps: Set<String> = emptySet()

    @Volatile
    private var includedApps: Set<String> = emptySet()

    @Volatile
    private var appFilterMode: String = ViperRepository.FILTER_MODE_EXCLUDE

    private data class KernelRequest(
        val name: String = "",
        val enabled: Boolean = false,
        val revision: Long = 0,
    )

    @Volatile
    private var kernelRequest = KernelRequest()
    private val kernelLoader = ConvolverKernelLoader()
    private val kernelStateLock = Any()
    private var kernelUploadJob: Job? = null

    @Volatile
    private var completedKernelRevision = -1L

    // Called on the main thread. A changed selection invalidates any in-flight preparation.
    private fun requestKernel(
        name: String,
        enabled: Boolean,
        force: Boolean = false,
    ) {
        synchronized(kernelStateLock) {
            val previous = kernelRequest
            if (force || previous.name != name || previous.enabled != enabled) {
                kernelRequest = KernelRequest(name, enabled, previous.revision + 1)
                if (!enabled && ::transport.isInitialized) {
                    transport.set(ViperParams.PARAM_CONVOLVER_ENABLE, ParamValue.Bool(false))
                    if (name.isEmpty()) {
                        transport.set(ViperParams.PARAM_CONVOLVER_PREPARE_BUFFER, ParamValue.Ints(intArrayOf(0, 0, 1)))
                    }
                }
            }
        }
    }

    private fun refreshConvolverKernel() {
        val request = kernelRequest
        if (!request.enabled || request.name.isEmpty() || !masterEnabled || kernelUploadJob?.isActive == true) return
        if (effectRegistry.liveEffects().isEmpty()) return
        val generation = effectRegistry.generation
        kernelUploadJob =
            lifecycleScope.launch(Dispatchers.IO) {
                fun isCurrent() = kernelRequest == request && effectRegistry.generation == generation && isActive
                try {
                    val status = transport.probeStatus() ?: return@launch
                    if (status.sampleRate !in 8_000..384_000 || !isCurrent()) return@launch
                    val file = File(File(getExternalFilesDir(null), "Kernel"), request.name)
                    val loaded =
                        kernelLoader.load(
                            file = file,
                            targetRate = status.sampleRate,
                            generation = generation,
                            force = completedKernelRevision != request.revision,
                            currentKernelId = status.kernelId,
                            isCurrent = ::isCurrent,
                            send = { param, value ->
                                synchronized(kernelStateLock) {
                                    if (!isCurrent() ||
                                        (
                                            param == ViperParams.PARAM_CONVOLVER_ENABLE && value == ParamValue.Bool(true) &&
                                                transport.probeStatus()?.sampleRate != status.sampleRate
                                        )
                                    ) {
                                        false
                                    } else {
                                        transport.set(param, value)
                                    }
                                }
                            },
                            checkCancelled = {
                                ensureActive()
                                if (!isCurrent()) throw CancellationException("Kernel request superseded")
                            },
                        )
                    // A route can change during decoding/upload. Do not enable a kernel prepared
                    // for the previous rate; the next refresh prepares the new rate from the original IR.
                    if (isCurrent() && transport.probeStatus()?.sampleRate == status.sampleRate) {
                        completedKernelRevision = request.revision
                        if (loaded) {
                            FileLogger.i(
                                "Service",
                                "Kernel loaded: ${request.name} targetRate=${status.sampleRate} generation=$generation",
                            )
                        }
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    FileLogger.e("Service", "Kernel preparation/upload failed: ${request.name}", e)
                }
            }
    }

    private var bootMasterEnabled: Boolean = false
    private val masterEnabled: Boolean
        get() = stateProvider?.invoke()?.masterEnable ?: lastUiState?.masterEnable ?: bootMasterEnabled

    fun setStateProvider(provider: () -> EffectState) {
        stateProvider = provider
    }

    override fun onCreate() {
        super.onCreate()
        startForeground(NOTIFICATION_ID, buildNotification())
        FileLogger.i("Service", "Service created")
        lifecycleScope.launch {
            ensureConfigLoaded()
            launch {
                repository.getStringSetPreference(ViperRepository.PREF_EXCLUDED_APPS).collect {
                    excludedApps = it
                    reconcileSessions()
                }
            }
            launch {
                repository.getStringSetPreference(ViperRepository.PREF_INCLUDED_APPS).collect {
                    includedApps = it
                    reconcileSessions()
                }
            }
            launch {
                repository.getAppFilterMode().collect {
                    appFilterMode = it
                    reconcileSessions()
                }
            }
            startAudioOutputMonitor()
            // The control protocol has no rate-change callback. Poll only while an enabled
            // convolver has a live effect, including when the UI/status dialog is closed.
            while (isActive) {
                delay(500)
                refreshConvolverKernel()
            }
        }
    }

    private var configLoaded = false

    private suspend fun ensureConfigLoaded() {
        if (configLoaded) return
        useAidlTypeUuid = repository.aidlMode
        effectRegistry.aidlTypeUuid = useAidlTypeUuid
        transport =
            if (useAidlTypeUuid) {
                AidlTransport()
            } else {
                HidlTransport(
                    { effectRegistry.liveEffects() },
                    activeEffect = { effectRegistry.activeEffect() },
                )
            }.also { installBulkSideChannels(it) }
        globalMode = repository.getBooleanPreference(ViperRepository.PREF_GLOBAL_MODE).first()
        bootMasterEnabled = repository.getBooleanPreference(ViperRepository.PREF_MASTER_ENABLE).first()
        configLoaded = true
    }

    override fun onBind(intent: Intent): IBinder {
        super.onBind(intent)
        return binder
    }

    private fun initGlobalEffect() {
        effectRegistry.ensureGlobal()
    }

    private fun installBulkSideChannels(t: ViperTransport) {
        t.bulkSideChannels = { ddc, kernel, force ->
            if (ddc.isNotEmpty()) applyDdcDevice(ddc, force)
            if (kernel.isNotEmpty()) applyConvolverKernel(kernel, force)
        }
    }

    private fun applyState(
        state: EffectState,
        masterOn: Boolean,
    ) {
        requestKernel(state.convolver.kernelFile, masterOn && state.convolver.enable)
        if (!masterOn) {
            stopSessionMonitor()
            releaseAllSessions()
            effectRegistry.releaseGlobal()
            return
        }
        val generation = effectRegistry.generation
        if (globalMode) {
            if (effectRegistry.globalEffect() == null) initGlobalEffect()
        } else {
            if (sessionMonitor == null) startSessionMonitor()
        }
        effectRegistry.liveEffects().forEach { it.enabled = true }
        transport.pushFullState(state, forceBulk = effectRegistry.generation != generation)
    }

    private var currentServiceDeviceId: String = ""

    private fun startAudioOutputMonitor() {
        val detector = AudioOutputDetector(this)
        audioOutputDetector = detector
        lifecycleScope.launch {
            detector.activeDevice.collect { device ->
                if (device.id != currentServiceDeviceId) {
                    FileLogger.i(
                        "Service",
                        "Device changed: $currentServiceDeviceId -> ${device.id} (${device.name})",
                    )
                    currentServiceDeviceId = device.id
                    lastUiState = null
                    reapplyForDevice(device)
                }
            }
        }
    }

    private suspend fun reapplyForDevice(device: AudioDevice) {
        val saved = repository.getDeviceSettings(device)
        val state: EffectState =
            if (saved != null) {
                FileLogger.i("Service", "Loading device settings from DB for ${device.id}")
                val baseState = loadEffectStateFromPrefs(repository)
                val json = JSONObject(saved.settingsJson)
                deserializeEffectPrefs(json, baseState).also {
                    repository.updateDeviceLastConnected(device.id)
                }
            } else {
                FileLogger.i("Service", "No DB entry for ${device.id}, using DataStore defaults")
                val s = loadEffectStateFromPrefs(repository)
                val json = serializeEffectPrefs(s)
                repository.insertDeviceSettingsIfAbsent(
                    DeviceSettings(
                        deviceId = device.id,
                        deviceName = device.name,
                        isHeadphone = device.isHeadphone,
                        settingsJson = json.toString(),
                    ),
                )
                s
            }
        lastUiState = state
        applyState(state, masterEnabled)
    }

    private suspend fun currentDeviceState(): EffectState {
        stateProvider?.invoke()?.let { state ->
            if (state.activeDeviceId == currentServiceDeviceId) return state
        }
        lastUiState?.let { return it }
        val device = audioOutputDetector?.activeDevice?.value ?: AudioDevice.DEFAULT_SPEAKER
        val baseState = loadEffectStateFromPrefs(repository)
        val saved = repository.getDeviceSettings(device) ?: return baseState
        return deserializeEffectPrefs(JSONObject(saved.settingsJson), baseState)
    }

    private suspend fun dispatchFullStateToEffect() {
        if (!masterEnabled) return
        val state = currentDeviceState()
        lastUiState = state
        requestKernel(state.convolver.kernelFile, state.convolver.enable)
        transport.pushFullState(state, forceBulk = true)
    }

    override fun onStartCommand(
        intent: Intent?,
        flags: Int,
        startId: Int,
    ): Int {
        super.onStartCommand(intent, flags, startId)

        when (intent?.action) {
            ACTION_START -> {
                FileLogger.i("Service", "Service started")
            }

            ACTION_STOP -> {
                requestKernel("", false)
                stopSessionMonitor()
                releaseAllSessions()
                effectRegistry.releaseGlobal()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }

            ACTION_TOGGLE_MASTER -> {
                val next = intent.getBooleanExtra(EXTRA_MASTER_ENABLED, false)
                lifecycleScope.launch {
                    ensureConfigLoaded()
                    bootMasterEnabled = next
                    val state = currentDeviceState()
                    stateProvider = null
                    lastUiState = state
                    applyState(state, next)
                }
            }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        requestKernel("", false)
        kernelUploadJob?.cancel()
        stopSessionMonitor()
        audioOutputDetector?.stop()
        audioOutputDetector = null
        effectRegistry.releaseGlobal()
        releaseAllSessions()
        FileLogger.i("Service", "Service destroyed")
        super.onDestroy()
    }

    private fun startSessionMonitor() {
        stopSessionMonitor()
        val monitor =
            AudioSessionMonitor(
                context = this,
                onSessionOpen = { sessionId, pkg -> openSession(sessionId, pkg) },
                onSessionClose = { sessionId -> closeSession(sessionId) },
            )
        monitor.start()
        sessionMonitor = monitor
    }

    private fun stopSessionMonitor() {
        sessionMonitor?.stop()
        sessionMonitor = null
    }

    private fun isAppAllowed(packageName: String): Boolean =
        when (appFilterMode) {
            ViperRepository.FILTER_MODE_INCLUDE -> packageName in includedApps
            else -> packageName !in excludedApps
        }

    private fun reconcileSessions() {
        if (!masterEnabled || globalMode) return

        val openSessions = effectRegistry.getOpenSessions()
        for ((sessionId, pkg) in openSessions) {
            if (!isAppAllowed(pkg)) {
                FileLogger.i(
                    "Service",
                    "Reconcile: Closing disallowed session $sessionId ($pkg) [mode=$appFilterMode]",
                )
                closeSession(sessionId)
            }
        }

        val activePlayback = sessionMonitor?.getActiveSessions() ?: emptyMap()
        for ((sessionId, pkg) in activePlayback) {
            if (isAppAllowed(pkg) && !effectRegistry.isSessionOpen(sessionId)) {
                FileLogger.i(
                    "Service",
                    "Reconcile: Opening newly allowed session $sessionId ($pkg) [mode=$appFilterMode]",
                )
                openSession(sessionId, pkg)
            }
        }
    }

    private fun openSession(
        sessionId: Int,
        packageName: String,
    ) {
        if (!masterEnabled) {
            FileLogger.d(
                "Service",
                "Master off: skipping per-app session $sessionId ($packageName)",
            )
            return
        }
        if (globalMode) {
            FileLogger.d(
                "Service",
                "Global mode: skipping per-app session $sessionId ($packageName)",
            )
            return
        }
        if (!isAppAllowed(packageName)) {
            FileLogger.i(
                "Service",
                "App filtered out ($appFilterMode): skipping session $sessionId ($packageName)",
            )
            return
        }
        if (effectRegistry.isSessionOpen(sessionId)) {
            FileLogger.w("Service", "Session $sessionId already open")
            return
        }

        effectRegistry.openSession(sessionId, packageName) ?: return

        lifecycleScope.launch {
            dispatchFullStateToEffect()
            FileLogger.i("Service", "Applied full state to session $sessionId")
        }
    }

    private fun closeSession(sessionId: Int) {
        effectRegistry.closeSession(sessionId)
    }

    private fun releaseAllSessions() {
        effectRegistry.releaseAll()
    }

    fun setParam(
        param: Int,
        value: ParamValue,
    ) {
        if (param == ViperParams.PARAM_CONVOLVER_ENABLE && value is ParamValue.Bool) {
            lifecycleScope.launch { requestKernel(kernelRequest.name, value.v) }
            return
        }
        transport.set(param, value)
    }

    fun dispatchFullState(state: EffectState) {
        lastUiState = state
        applyState(state, masterEnabled)
    }

    fun parseVdc(file: File): Pair<List<FloatArray>, List<FloatArray>>? {
        try {
            var coeffs44100: FloatArray? = null
            var coeffs48000: FloatArray? = null
            for (line in file.readLines()) {
                val trimmed = line.trim()
                when {
                    trimmed.startsWith("SR_44100:") -> {
                        coeffs44100 =
                            trimmed
                                .removePrefix("SR_44100:")
                                .split(",")
                                .map { it.trim().toFloat() }
                                .toFloatArray()
                    }

                    trimmed.startsWith("SR_48000:") -> {
                        coeffs48000 =
                            trimmed
                                .removePrefix("SR_48000:")
                                .split(",")
                                .map { it.trim().toFloat() }
                                .toFloatArray()
                    }
                }
            }

            val a = coeffs44100
            val b = coeffs48000
            if (a == null || b == null || a.isEmpty() || a.size != b.size || a.size % 5 != 0) {
                FileLogger.w(
                    "Service",
                    "DDC coefficient parse failure: ${file.name} 44100=${a?.size} 48000=${b?.size}",
                )
                return null
            }
            val sec44 = a.toList().chunked(5).map { it.toFloatArray() }
            val sec48 = b.toList().chunked(5).map { it.toFloatArray() }
            return sec44 to sec48
        } catch (e: Exception) {
            FileLogger.e("Service", "Failed to parse DDC: ${file.name}", e)
            return null
        }
    }

    fun applyConvolverKernel(
        fileName: String,
        force: Boolean = false,
    ) {
        lifecycleScope.launch {
            requestKernel(fileName, fileName.isNotEmpty() && kernelRequest.enabled, force)
            refreshConvolverKernel()
        }
    }

    fun applyDdcDevice(
        name: String,
        force: Boolean = false,
    ) {
        if (!transport.shouldStream(BulkKind.DDC, name, force)) return
        val sendFloats: (Int, FloatArray) -> Unit =
            { p, v -> transport.set(p, ParamValue.Floats(v)) }
        if (name.isEmpty()) {
            sendFloats(ViperParams.PARAM_DDC_COEFFICIENTS, FloatArray(0))
            return
        }
        val file = File(File(getExternalFilesDir(null), "DDC"), "$name.vdc")
        if (!file.exists()) {
            FileLogger.w("Service", "DDC file missing: $name")
            return
        }
        val parsed = parseVdc(file) ?: return
        val sec44100 = parsed.first
        val sec48000 = parsed.second
        val floatsPerRate = sec44100.size * 5
        val coeffs = FloatArray(floatsPerRate * 2)
        var i = 0
        for (s in sec44100) for (v in s) coeffs[i++] = v
        for (s in sec48000) for (v in s) coeffs[i++] = v
        sendFloats(ViperParams.PARAM_DDC_COEFFICIENTS, coeffs)
        transport.markStreamed(BulkKind.DDC, name)
    }

    fun probeDriverStatus(): DriverStatus? = transport.probeStatus()

    /** Called off the main thread by the expanded convolver panel. No stale idle/default rate. */
    fun getConvolverRuntimeInfo(): ConvolverRuntimeInfo {
        if (!::transport.isInitialized || effectRegistry.liveEffects().isEmpty()) return ConvolverRuntimeInfo()
        val generation = effectRegistry.generation
        val status = transport.probeStatus() ?: return ConvolverRuntimeInfo()
        if (generation != effectRegistry.generation || status.sampleRate !in 8_000..384_000) return ConvolverRuntimeInfo()
        val loaded =
            kernelLoader.loadedKernel?.takeIf {
                kernelRequest.enabled && it.fileName == kernelRequest.name && it.generation == generation &&
                    it.targetRate == status.sampleRate && it.kernelId == status.kernelId
            }
        return ConvolverRuntimeInfo(status.sampleRate, loaded)
    }

    fun setGlobalMode(enabled: Boolean) {
        globalMode = enabled
        if (!masterEnabled) {
            applyState(EffectState(), false)
            return
        }
        if (enabled) {
            stopSessionMonitor()
            releaseAllSessions()
        } else {
            effectRegistry.releaseGlobal()
        }
        lifecycleScope.launch {
            applyState(currentDeviceState(), true)
        }
    }

    private fun buildNotification(): Notification {
        val launchIntent = packageManager.getLaunchIntentForPackage(packageName)
        val pendingIntent =
            launchIntent?.let {
                PendingIntent.getActivity(
                    this,
                    0,
                    it,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )
            }

        return NotificationCompat
            .Builder(this, SERVICE_CHANNEL_ID)
            .setContentTitle(getString(R.string.notification_title))
            .setContentText(getString(R.string.notification_text))
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setOngoing(true)
            .setContentIntent(pendingIntent)
            .build()
    }
}
