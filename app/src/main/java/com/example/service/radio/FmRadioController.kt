package com.example.service.radio

import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.core.content.ContextCompat
import com.example.data.model.FmBandRegion
import com.example.data.model.FmHardwareAvailability
import com.example.data.model.FmRadioDiagnosticReport
import com.example.data.model.FmRadioUiState
import com.example.data.model.RadioKind
import com.example.data.model.RadioStation
import com.example.data.repository.MusaRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed class FmDriverEvent {
    data class Tuned(
        val frequencyKhz: Int,
        val stationName: String? = null,
        val programText: String? = null,
        val signalQualityPercent: Int? = null,
        val isStereo: Boolean = false
    ) : FmDriverEvent()

    data class ScanStationFound(val station: RadioStation) : FmDriverEvent()
    data class ScanFinished(val stationsFound: Int) : FmDriverEvent()
    data class Error(val message: String, val availabilityOverride: FmHardwareAvailability? = null) : FmDriverEvent()
}

interface FmTunerDriver {
    fun probeHardware(context: Context): FmRadioDiagnosticReport
    fun openAndPowerOn(
        context: Context,
        region: FmBandRegion,
        initialFreqKhz: Int,
        onEvent: (FmDriverEvent) -> Unit
    ): Result<Unit>
    fun tune(frequencyKhz: Int): Result<Unit>
    fun step(up: Boolean): Result<Unit>
    fun scan(up: Boolean): Result<Unit>
    fun cancelScan(): Result<Unit>
    fun setMuted(muted: Boolean): Result<Unit>
    fun close()
}

/**
 * Implementación real contra las APIs nativas de Android Broadcast Radio (android.hardware.radio.RadioManager / RadioTuner).
 * En Android estándar, RadioManager y ACCESS_BROADCAST_RADIO son @SystemApi / signature|privileged, por lo que esta clase
 * inspecciona honestamente la disponibilidad real del dispositivo sin simular ni falsificar señal FM.
 */
class AndroidBroadcastRadioDriver : FmTunerDriver {

    private var activeTuner: Any? = null
    private var activeModuleId: Int = -1
    private var activeFmDescriptor: Any? = null

    override fun probeHardware(context: Context): FmRadioDiagnosticReport {
        val isEmulator = Build.FINGERPRINT.contains("generic", ignoreCase = true) ||
            Build.FINGERPRINT.contains("unknown", ignoreCase = true) ||
            Build.MODEL.contains("Emulator", ignoreCase = true) ||
            Build.MODEL.contains("Android SDK built for", ignoreCase = true) ||
            Build.HARDWARE.contains("ranchu", ignoreCase = true) ||
            Build.HARDWARE.contains("goldfish", ignoreCase = true)

        val hasFeature = runCatching {
            context.packageManager.hasSystemFeature(FEATURE_BROADCAST_RADIO) ||
                context.packageManager.hasSystemFeature(FEATURE_LEGACY_FM)
        }.getOrDefault(false)

        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        val wiredConnected = runCatching {
            audioManager?.getDevices(AudioManager.GET_DEVICES_ALL)?.any { dev ->
                dev.type == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
                    dev.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
                    dev.type == AudioDeviceInfo.TYPE_USB_HEADSET
            } ?: false
        }.getOrDefault(false)

        val radioService = runCatching { context.getSystemService(RADIO_SERVICE_NAME) }.getOrNull()
        val radioManagerClass = runCatching { Class.forName(CLASS_RADIO_MANAGER) }.getOrNull()
        val hasPermission = ContextCompat.checkSelfPermission(
            context,
            PERMISSION_ACCESS_BROADCAST_RADIO
        ) == PackageManager.PERMISSION_GRANTED

        var modulesCount = 0
        var bandsSummary = "Ninguna banda FM detectada"
        var listModulesError: String? = null

        if (radioService != null && radioManagerClass != null && hasPermission) {
            runCatching {
                val modules = ArrayList<Any>()
                val listModulesMethod = radioManagerClass.getMethod("listModules", MutableList::class.java)
                listModulesMethod.invoke(radioService, modules)
                modulesCount = modules.size
                val bandStrings = mutableListOf<String>()
                for (module in modules) {
                    val getBands = module.javaClass.getMethod("getBands")
                    val bands = getBands.invoke(module) as? Array<*> ?: continue
                    for (band in bands) {
                        if (band == null) continue
                        if (band.javaClass.name.contains("FmBandDescriptor")) {
                            val lower = band.javaClass.getMethod("getLowerLimit").invoke(band) as? Int ?: 0
                            val upper = band.javaClass.getMethod("getUpperLimit").invoke(band) as? Int ?: 0
                            val spacing = band.javaClass.getMethod("getSpacing").invoke(band) as? Int ?: 0
                            bandStrings += "${lower / 1000f}–${upper / 1000f} MHz (paso ${spacing} kHz)"
                            if (activeFmDescriptor == null) {
                                activeFmDescriptor = band
                                activeModuleId = module.javaClass.getMethod("getId").invoke(module) as? Int ?: 0
                            }
                        }
                    }
                }
                if (bandStrings.isNotEmpty()) {
                    bandsSummary = bandStrings.joinToString("; ")
                }
            }.onFailure { err ->
                listModulesError = err.cause?.message ?: err.message
            }
        }

        val availability: FmHardwareAvailability
        val detail: String

        when {
            radioService == null && !hasFeature -> {
                availability = FmHardwareAvailability.NO_HARDWARE_OR_FEATURE
                detail = if (isEmulator) {
                    "Entorno emulador/virtual sin chip FM ni servicio android.hardware.broadcastradio."
                } else {
                    "El dispositivo no expone android.hardware.broadcastradio ni el servicio de sistema 'broadcastradio' (sin HAL FM público o sin chip FM activo)."
                }
            }
            !hasPermission -> {
                availability = FmHardwareAvailability.PERMISSION_RESTRICTED
                detail = "Android protege ACCESS_BROADCAST_RADIO como permiso signature|privileged del sistema; una app instalada por el usuario no recibe autorización del HAL RadioManager."
            }
            listModulesError != null -> {
                availability = FmHardwareAvailability.RUNTIME_TUNER_UNAVAILABLE
                detail = "Error al consultar módulos FM de RadioManager: $listModulesError"
            }
            modulesCount == 0 -> {
                availability = FmHardwareAvailability.NO_HARDWARE_OR_FEATURE
                detail = "El servicio broadcastradio está presente pero reportó 0 módulos sintonizadores FM."
            }
            !wiredConnected -> {
                availability = FmHardwareAvailability.NO_ANTENNA_HEADSET
                detail = "Módulo FM detectado ($bandsSummary), pero se requieren auriculares con cable conectados como antena FM."
            }
            else -> {
                availability = FmHardwareAvailability.AVAILABLE_READY
                detail = "Hardware FM listo ($bandsSummary). Antena por cable detectada."
            }
        }

        return FmRadioDiagnosticReport(
            availability = availability,
            hasBroadcastRadioFeature = hasFeature,
            hasRadioSystemService = radioService != null,
            hasBroadcastRadioPermission = hasPermission,
            detectedModulesCount = modulesCount,
            supportedBandsSummary = bandsSummary,
            isWiredAntennaConnected = wiredConnected,
            isEmulatorEnvironment = isEmulator,
            technicalDetail = detail
        )
    }

    override fun openAndPowerOn(
        context: Context,
        region: FmBandRegion,
        initialFreqKhz: Int,
        onEvent: (FmDriverEvent) -> Unit
    ): Result<Unit> {
        val report = probeHardware(context)
        if (!report.canTuneHardware) {
            return Result.failure(IllegalStateException(report.technicalDetail))
        }
        return runCatching {
            val radioService = context.getSystemService(RADIO_SERVICE_NAME)
                ?: throw IllegalStateException("Servicio broadcastradio no disponible")
            val radioManagerClass = Class.forName(CLASS_RADIO_MANAGER)
            val descriptor = activeFmDescriptor
                ?: throw IllegalStateException("No hay descriptor FmBandDescriptor compatible")
            val bandConfigClass = Class.forName(CLASS_FM_BAND_CONFIG)
            val builderClass = Class.forName(CLASS_FM_BAND_CONFIG_BUILDER)
            val builder = builderClass.getConstructor(descriptor.javaClass).newInstance(descriptor)
            runCatching { builderClass.getMethod("setStereo", Boolean::class.javaPrimitiveType).invoke(builder, true) }
            val fmConfig = builderClass.getMethod("build").invoke(builder)

            val callbackClass = Class.forName(CLASS_RADIO_TUNER_CALLBACK)
            val bandConfigSuperClass = Class.forName(CLASS_BAND_CONFIG)
            val openTuner = radioManagerClass.getMethod(
                "openTuner",
                Int::class.javaPrimitiveType,
                bandConfigSuperClass,
                Boolean::class.javaPrimitiveType,
                callbackClass,
                Handler::class.java
            )
            // RadioTuner.Callback es una clase abstracta @SystemApi en framework.jar; si no puede instanciarse directamente,
            // fallamos de manera explícita y honesta sin simular sintonía.
            val tuner = openTuner.invoke(
                radioService,
                activeModuleId,
                fmConfig,
                true,
                null,
                Handler(Looper.getMainLooper())
            ) ?: throw IllegalStateException(
                "RadioManager.openTuner devolvió null: el sistema requiere privilegios OEM/RadioTuner.Callback del framework."
            )
            activeTuner = tuner
            tune(initialFreqKhz).getOrThrow()
            onEvent(FmDriverEvent.Tuned(frequencyKhz = initialFreqKhz))
        }
    }

    override fun tune(frequencyKhz: Int): Result<Unit> {
        val tuner = activeTuner ?: return Result.failure(IllegalStateException("Sintonizador FM apagado"))
        return runCatching {
            val method = tuner.javaClass.getMethod(
                "tune",
                Int::class.javaPrimitiveType,
                Int::class.javaPrimitiveType
            )
            val status = method.invoke(tuner, frequencyKhz, 0) as? Int ?: 0
            if (status != 0) throw IllegalStateException("RadioTuner.tune devolvió error $status")
        }
    }

    override fun step(up: Boolean): Result<Unit> {
        val tuner = activeTuner ?: return Result.failure(IllegalStateException("Sintonizador FM apagado"))
        return runCatching {
            val dir = if (up) DIRECTION_UP else DIRECTION_DOWN
            val method = tuner.javaClass.getMethod(
                "step",
                Int::class.javaPrimitiveType,
                Boolean::class.javaPrimitiveType
            )
            val status = method.invoke(tuner, dir, true) as? Int ?: 0
            if (status != 0) throw IllegalStateException("RadioTuner.step devolvió error $status")
        }
    }

    override fun scan(up: Boolean): Result<Unit> {
        val tuner = activeTuner ?: return Result.failure(IllegalStateException("Sintonizador FM apagado"))
        return runCatching {
            val dir = if (up) DIRECTION_UP else DIRECTION_DOWN
            val method = tuner.javaClass.getMethod(
                "scan",
                Int::class.javaPrimitiveType,
                Boolean::class.javaPrimitiveType
            )
            val status = method.invoke(tuner, dir, true) as? Int ?: 0
            if (status != 0) throw IllegalStateException("RadioTuner.scan devolvió error $status")
        }
    }

    override fun cancelScan(): Result<Unit> {
        val tuner = activeTuner ?: return Result.success(Unit)
        return runCatching {
            val method = tuner.javaClass.getMethod("cancel")
            method.invoke(tuner)
        }.map { }
    }

    override fun setMuted(muted: Boolean): Result<Unit> {
        val tuner = activeTuner ?: return Result.failure(IllegalStateException("Sintonizador FM apagado"))
        return runCatching {
            val method = tuner.javaClass.getMethod("setMute", Boolean::class.javaPrimitiveType)
            val status = method.invoke(tuner, muted) as? Int ?: 0
            if (status != 0) throw IllegalStateException("RadioTuner.setMute devolvió error $status")
        }
    }

    override fun close() {
        runCatching {
            activeTuner?.let { tuner ->
                tuner.javaClass.getMethod("close").invoke(tuner)
            }
        }
        activeTuner = null
    }

    companion object {
        private const val FEATURE_BROADCAST_RADIO = "android.hardware.broadcastradio"
        private const val FEATURE_LEGACY_FM = "android.hardware.fm"
        private const val RADIO_SERVICE_NAME = "broadcastradio"
        private const val PERMISSION_ACCESS_BROADCAST_RADIO = "android.permission.ACCESS_BROADCAST_RADIO"
        private const val CLASS_RADIO_MANAGER = "android.hardware.radio.RadioManager"
        private const val CLASS_BAND_CONFIG = "android.hardware.radio.RadioManager\$BandConfig"
        private const val CLASS_FM_BAND_CONFIG = "android.hardware.radio.RadioManager\$FmBandConfig"
        private const val CLASS_FM_BAND_CONFIG_BUILDER = "android.hardware.radio.RadioManager\$FmBandConfig\$Builder"
        private const val CLASS_RADIO_TUNER_CALLBACK = "android.hardware.radio.RadioTuner\$Callback"
        private const val DIRECTION_UP = 0
        private const val DIRECTION_DOWN = 1
    }
}

class FmRadioController(
    private val context: Context,
    private val repository: MusaRepository,
    private val driver: FmTunerDriver = AndroidBroadcastRadioDriver()
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _uiState = MutableStateFlow(FmRadioUiState())
    val uiState: StateFlow<FmRadioUiState> = _uiState.asStateFlow()

    init {
        refreshDiagnostics()
    }

    fun refreshDiagnostics() {
        val report = driver.probeHardware(context)
        _uiState.update { state ->
            state.copy(
                diagnostic = report,
                isPoweredOn = if (!report.canTuneHardware) false else state.isPoweredOn,
                isScanning = if (!report.canTuneHardware) false else state.isScanning,
                statusMessage = if (!report.canTuneHardware) report.technicalDetail else state.statusMessage
            )
        }
    }

    fun setBandRegion(region: FmBandRegion) {
        val current = _uiState.value
        val clampedFreq = clampAndSnapFrequency(current.currentFrequencyKhz, region)
        _uiState.update {
            it.copy(
                selectedBand = region,
                currentFrequencyKhz = clampedFreq
            )
        }
        if (current.isPoweredOn) {
            tuneFrequency(clampedFreq)
        }
    }

    fun togglePower() {
        val current = _uiState.value
        if (current.isPoweredOn) {
            driver.close()
            _uiState.update {
                it.copy(
                    isPoweredOn = false,
                    isScanning = false,
                    stationName = null,
                    programText = null,
                    signalQualityPercent = null,
                    isStereo = false,
                    statusMessage = "Radio FM apagada"
                )
            }
            return
        }

        refreshDiagnostics()
        val res = driver.openAndPowerOn(
            context = context,
            region = current.selectedBand,
            initialFreqKhz = current.currentFrequencyKhz
        ) { event ->
            handleDriverEvent(event)
        }
        res.onSuccess {
            _uiState.update {
                it.copy(
                    isPoweredOn = true,
                    statusMessage = "Sintonizador FM activo en ${it.selectedBand.formatMhz(it.currentFrequencyKhz)} MHz"
                )
            }
        }.onFailure { err ->
            _uiState.update {
                it.copy(
                    isPoweredOn = false,
                    isScanning = false,
                    statusMessage = err.message ?: "Hardware FM no disponible en este dispositivo"
                )
            }
        }
    }

    fun tuneFrequency(freqKhz: Int) {
        val current = _uiState.value
        val snapped = clampAndSnapFrequency(freqKhz, current.selectedBand)
        if (!current.isPoweredOn) {
            _uiState.update {
                it.copy(
                    currentFrequencyKhz = snapped,
                    statusMessage = if (current.diagnostic.canTuneHardware) {
                        "Frecuencia seleccionada: ${current.selectedBand.formatMhz(snapped)} MHz (Enciende la radio FM)"
                    } else {
                        current.diagnostic.technicalDetail
                    }
                )
            }
            return
        }
        driver.tune(snapped).onSuccess {
            _uiState.update {
                it.copy(
                    currentFrequencyKhz = snapped,
                    stationName = null,
                    programText = null,
                    statusMessage = "Sintonizado en ${it.selectedBand.formatMhz(snapped)} MHz"
                )
            }
        }.onFailure { err ->
            _uiState.update { it.copy(statusMessage = err.message ?: "No se pudo sintonizar") }
        }
    }

    fun stepFrequency(up: Boolean) {
        val current = _uiState.value
        val delta = if (up) current.selectedBand.defaultStepKhz else -current.selectedBand.defaultStepKhz
        val target = clampAndSnapFrequency(current.currentFrequencyKhz + delta, current.selectedBand)
        if (!current.isPoweredOn) {
            _uiState.update { it.copy(currentFrequencyKhz = target) }
            return
        }
        driver.step(up).onSuccess {
            _uiState.update {
                it.copy(
                    currentFrequencyKhz = target,
                    statusMessage = "Paso ${if (up) "siguiente" else "anterior"}: ${it.selectedBand.formatMhz(target)} MHz"
                )
            }
        }.onFailure { err ->
            _uiState.update { it.copy(statusMessage = err.message ?: "Error al cambiar frecuencia") }
        }
    }

    fun toggleScan(up: Boolean = true) {
        val current = _uiState.value
        if (current.isScanning) {
            driver.cancelScan()
            _uiState.update { it.copy(isScanning = false, statusMessage = "Escaneo FM detenido") }
            return
        }
        if (!current.isPoweredOn) {
            _uiState.update {
                it.copy(
                    statusMessage = if (current.diagnostic.canTuneHardware) {
                        "Enciende el sintonizador FM antes de escanear emisoras."
                    } else {
                        current.diagnostic.technicalDetail
                    }
                )
            }
            return
        }
        _uiState.update { it.copy(isScanning = true, statusMessage = "Buscando emisoras FM...") }
        driver.scan(up).onFailure { err ->
            _uiState.update {
                it.copy(
                    isScanning = false,
                    statusMessage = err.message ?: "Error al escanear banda FM"
                )
            }
        }
    }

    fun toggleMute() {
        val current = _uiState.value
        if (!current.isPoweredOn) return
        val nextMute = !current.isMuted
        driver.setMuted(nextMute).onSuccess {
            _uiState.update {
                it.copy(
                    isMuted = nextMute,
                    statusMessage = if (nextMute) "Radio FM silenciada" else "Audio FM activado"
                )
            }
        }.onFailure { err ->
            _uiState.update { it.copy(statusMessage = err.message ?: "No se pudo cambiar silencio") }
        }
    }

    fun tuneToSavedStation(station: RadioStation) {
        if (station.kind != RadioKind.FM || station.frequencyKhz <= 0) return
        val snapped = clampAndSnapFrequency(station.frequencyKhz, _uiState.value.selectedBand)
        _uiState.update {
            it.copy(
                currentFrequencyKhz = snapped,
                stationName = station.name
            )
        }
        if (_uiState.value.isPoweredOn) {
            tuneFrequency(snapped)
        } else if (_uiState.value.diagnostic.canTuneHardware) {
            togglePower()
        } else {
            _uiState.update { it.copy(statusMessage = it.diagnostic.technicalDetail) }
        }
    }

    fun saveCurrentAsFavorite(customName: String? = null) {
        val current = _uiState.value
        val nameToSave = customName?.takeIf { it.isNotBlank() }
            ?: current.stationName
            ?: "FM ${current.selectedBand.formatMhz(current.currentFrequencyKhz)} MHz"
        scope.launch {
            repository.saveFmRadioStation(
                frequencyKhz = current.currentFrequencyKhz,
                name = nameToSave,
                subtitle = "Banda ${current.selectedBand.label}",
                favorite = true
            )
            _uiState.update {
                it.copy(statusMessage = "Emisora $nameToSave guardada en favoritos FM")
            }
        }
    }

    fun clearStatusMessage() {
        _uiState.update { it.copy(statusMessage = null) }
    }

    fun release() {
        driver.close()
    }

    private fun handleDriverEvent(event: FmDriverEvent) {
        when (event) {
            is FmDriverEvent.Tuned -> {
                _uiState.update {
                    it.copy(
                        currentFrequencyKhz = event.frequencyKhz,
                        stationName = event.stationName ?: it.stationName,
                        programText = event.programText,
                        signalQualityPercent = event.signalQualityPercent,
                        isStereo = event.isStereo
                    )
                }
            }
            is FmDriverEvent.ScanStationFound -> {
                _uiState.update { state ->
                    val merged = (state.discoveredStations.filterNot { it.id == event.station.id } + event.station)
                        .sortedBy { it.frequencyKhz }
                    state.copy(
                        discoveredStations = merged,
                        currentFrequencyKhz = event.station.frequencyKhz,
                        stationName = event.station.name
                    )
                }
            }
            is FmDriverEvent.ScanFinished -> {
                _uiState.update {
                    it.copy(
                        isScanning = false,
                        statusMessage = if (event.stationsFound > 0) {
                            "Escaneo completado: ${event.stationsFound} emisora(s) FM encontradas"
                        } else {
                            "Escaneo finalizado sin emisoras con señal suficiente"
                        }
                    )
                }
            }
            is FmDriverEvent.Error -> {
                _uiState.update { state ->
                    state.copy(
                        isScanning = false,
                        isPoweredOn = if (event.availabilityOverride != null) false else state.isPoweredOn,
                        diagnostic = if (event.availabilityOverride != null) {
                            state.diagnostic.copy(
                                availability = event.availabilityOverride,
                                technicalDetail = event.message
                            )
                        } else {
                            state.diagnostic
                        },
                        statusMessage = event.message
                    )
                }
            }
        }
    }

    private fun clampAndSnapFrequency(freqKhz: Int, band: FmBandRegion): Int {
        val clamped = freqKhz.coerceIn(band.minFreqKhz, band.maxFreqKhz)
        val steps = Math.round((clamped - band.minFreqKhz).toFloat() / band.defaultStepKhz.toFloat())
        return (band.minFreqKhz + steps * band.defaultStepKhz).coerceIn(band.minFreqKhz, band.maxFreqKhz)
    }
}
