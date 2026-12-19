package com.example.service

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.audio.TeeAudioProcessor
import com.example.core.config.AppConfig
import com.example.core.prefs.UserPreferences
import com.example.data.model.EqualizerBandUi
import com.example.data.model.EqualizerPresets
import com.example.data.model.EqualizerUiState
import com.example.data.model.Track
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.log10
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tanh

/**
 * Procesador DSP real de 10 bandas (Biquad Peaking EQ en doble precisión sobre PCM 16-bit)
 * integrado directamente en el pipeline de audio de ExoPlayer (`DefaultAudioSink`).
 *
 * Ventajas frente a android.media.audiofx.Equalizer:
 * - Garantiza exactamente 10 bandas (31 Hz a 16 kHz) consistentes en todos los dispositivos Android.
 * - Transiciones suaves (gain ramping) sin clics ni saltos bruscos al cambiar presets o sliders.
 * - Evita conflictos con efectos DSP del sistema o del fabricante.
 * - Funciona de forma consistente en todos los archivos de audio locales decodificados a PCM.
 */
@OptIn(UnstableApi::class)
class MusaEqualizerAudioProcessor : BaseAudioProcessor() {

    private data class TargetSnapshot(
        val enabled: Boolean,
        val gainsDb: FloatArray
    )

    private class BiquadBandState(maxChannels: Int) {
        var b0 = 1.0
        var b1 = 0.0
        var b2 = 0.0
        var a1 = 0.0
        var a2 = 0.0
        var z1 = DoubleArray(maxChannels)
        var z2 = DoubleArray(maxChannels)

        fun ensureChannels(channels: Int) {
            if (z1.size != channels) {
                z1 = DoubleArray(channels)
                z2 = DoubleArray(channels)
            }
        }

        fun resetState() {
            z1.fill(0.0)
            z2.fill(0.0)
        }

        fun updatePeaking(centerFreqHz: Double, sampleRateHz: Double, gainDb: Double) {
            if (abs(gainDb) < 0.01) {
                b0 = 1.0
                b1 = 0.0
                b2 = 0.0
                a1 = 0.0
                a2 = 0.0
                return
            }
            val safeFreq = min(centerFreqHz, sampleRateHz * 0.45).coerceAtLeast(20.0)
            val q = 1.4142135623730951 // Ancho de banda de ~1 octava entre centros 31..16000 Hz
            val a = 10.0.pow(gainDb / 40.0)
            val w0 = 2.0 * PI * safeFreq / sampleRateHz
            val cosW0 = cos(w0)
            val alpha = sin(w0) / (2.0 * q)

            val rawB0 = 1.0 + alpha * a
            val rawB1 = -2.0 * cosW0
            val rawB2 = 1.0 - alpha * a
            val rawA0 = 1.0 + alpha / a
            val rawA1 = -2.0 * cosW0
            val rawA2 = 1.0 - alpha / a

            val invA0 = 1.0 / rawA0
            b0 = rawB0 * invA0
            b1 = rawB1 * invA0
            b2 = rawB2 * invA0
            a1 = rawA1 * invA0
            a2 = rawA2 * invA0
        }
    }

    @Volatile
    private var targetSnapshot = TargetSnapshot(
        enabled = false,
        gainsDb = FloatArray(EqualizerPresets.BAND_COUNT)
    )

    @Volatile
    var isPcmFlowActive: Boolean = false
        private set

    @Volatile
    var configuredSampleRateHz: Int = 44100
        private set

    private var channelCount: Int = 2
    private var sampleRateHz: Int = 44100

    private val currentGainsDb = FloatArray(EqualizerPresets.BAND_COUNT)
    private val lastCoeffGainsDb = FloatArray(EqualizerPresets.BAND_COUNT) { Float.NaN }
    private val bandFilters = Array(EqualizerPresets.BAND_COUNT) { BiquadBandState(2) }
    private var wasBypassed = true

    fun updateSettings(enabled: Boolean, gainsDb: List<Float>) {
        val next = FloatArray(EqualizerPresets.BAND_COUNT) { idx ->
            (gainsDb.getOrNull(idx) ?: 0f).coerceIn(
                EqualizerPresets.MIN_GAIN_DB,
                EqualizerPresets.MAX_GAIN_DB
            )
        }
        targetSnapshot = TargetSnapshot(enabled = enabled, gainsDb = next)
    }

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT) {
            throw AudioProcessor.UnhandledAudioFormatException(inputAudioFormat)
        }
        sampleRateHz = inputAudioFormat.sampleRate.coerceAtLeast(8000)
        channelCount = inputAudioFormat.channelCount.coerceAtLeast(1)
        configuredSampleRateHz = sampleRateHz
        bandFilters.forEach {
            it.ensureChannels(channelCount)
            it.resetState()
        }
        lastCoeffGainsDb.fill(Float.NaN)
        return inputAudioFormat
    }

    override fun isActive(): Boolean {
        // Mantener activo cuando el formato PCM 16-bit está configurado permite activar/desactivar
        // el ecualizador al vuelo sin reinicializar AudioTrack ni cortar la reproducción.
        return inputAudioFormat != AudioProcessor.AudioFormat.NOT_SET
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return

        isPcmFlowActive = true
        val snapshot = targetSnapshot
        val targetGains = snapshot.gainsDb
        val enabled = snapshot.enabled

        val outputBuffer = replaceOutputBuffer(remaining)
        inputBuffer.order(ByteOrder.LITTLE_ENDIAN)
        outputBuffer.order(ByteOrder.LITTLE_ENDIAN)

        val allTargetZero = !enabled || targetGains.all { abs(it) < 0.01f }
        val allCurrentZero = currentGainsDb.all { abs(it) < 0.01f }

        if (allTargetZero && allCurrentZero) {
            if (!wasBypassed) {
                bandFilters.forEach { it.resetState() }
                wasBypassed = true
            }
            outputBuffer.put(inputBuffer)
            outputBuffer.flip()
            return
        }

        wasBypassed = false
        val bytesPerFrame = 2 * channelCount
        val totalFrames = remaining / bytesPerFrame
        var framesRemaining = totalFrames
        val blockFrames = 64

        while (framesRemaining > 0) {
            val chunk = min(framesRemaining, blockFrames)
            rampGainsAndUpdateCoeffs(enabled, targetGains)

            for (f in 0 until chunk) {
                for (ch in 0 until channelCount) {
                    var x = inputBuffer.getShort().toDouble() / 32768.0
                    for (b in 0 until EqualizerPresets.BAND_COUNT) {
                        if (abs(currentGainsDb[b]) < 0.01f) continue
                        val bf = bandFilters[b]
                        val y = bf.b0 * x + bf.z1[ch]
                        bf.z1[ch] = bf.b1 * x - bf.a1 * y + bf.z2[ch]
                        bf.z2[ch] = bf.b2 * x - bf.a2 * y
                        x = y
                    }
                    // Protección suave contra saturación digital sin alterar señales dentro de rango lineal
                    val limited = when {
                        x > 0.92 -> 0.92 + 0.08 * tanh((x - 0.92) / 0.08)
                        x < -0.92 -> -0.92 + 0.08 * tanh((x + 0.92) / 0.08)
                        else -> x
                    }
                    val outSample = (limited * 32767.0).roundToInt().coerceIn(-32768, 32767).toShort()
                    outputBuffer.putShort(outSample)
                }
            }
            framesRemaining -= chunk
        }

        // Copiar bytes residuales si los hubiera
        while (inputBuffer.hasRemaining()) {
            outputBuffer.put(inputBuffer.get())
        }
        outputBuffer.flip()
    }

    private fun rampGainsAndUpdateCoeffs(enabled: Boolean, targetGains: FloatArray) {
        val sr = sampleRateHz.toDouble()
        for (b in 0 until EqualizerPresets.BAND_COUNT) {
            val target = if (enabled) targetGains[b] else 0f
            val diff = target - currentGainsDb[b]
            if (abs(diff) <= 0.45f) {
                currentGainsDb[b] = target
            } else {
                currentGainsDb[b] += diff.coerceIn(-0.45f, 0.45f)
            }

            if (lastCoeffGainsDb[b].isNaN() || abs(currentGainsDb[b] - lastCoeffGainsDb[b]) > 0.015f) {
                lastCoeffGainsDb[b] = currentGainsDb[b]
                bandFilters[b].updatePeaking(
                    centerFreqHz = EqualizerPresets.CENTER_FREQUENCIES_HZ[b].toDouble(),
                    sampleRateHz = sr,
                    gainDb = currentGainsDb[b].toDouble()
                )
            }
        }
    }

    override fun onFlush() {
        bandFilters.forEach { it.resetState() }
        lastCoeffGainsDb.fill(Float.NaN)
    }

    override fun onReset() {
        isPcmFlowActive = false
        wasBypassed = true
        currentGainsDb.fill(0f)
        lastCoeffGainsDb.fill(Float.NaN)
        bandFilters.forEach { it.resetState() }
    }
}

/**
 * Analizador real de espectro PCM por FFT (Cooley-Tukey Radix-2 con ventana Hann)
 * sobre las muestras procesadas después del ecualizador. Sin permiso de micrófono.
 */
@OptIn(UnstableApi::class)
class MusaSpectrumBufferSink : TeeAudioProcessor.AudioBufferSink {

    companion object {
        private const val FFT_SIZE = 1024
        private const val IDLE_EQ_LEVEL = 0.08f
        private const val IDLE_VIS_LEVEL = 0.14f
    }

    private val _spectrumBars = MutableStateFlow(List(AppConfig.VISUALIZER_BAR_COUNT) { IDLE_VIS_LEVEL })
    val spectrumBars: StateFlow<List<Float>> = _spectrumBars.asStateFlow()

    private val _equalizerSpectrumBars = MutableStateFlow(List(EqualizerPresets.BAND_COUNT) { IDLE_EQ_LEVEL })
    val equalizerSpectrumBars: StateFlow<List<Float>> = _equalizerSpectrumBars.asStateFlow()

    private val _isPcmActive = MutableStateFlow(false)
    val isPcmActive: StateFlow<Boolean> = _isPcmActive.asStateFlow()

    private var sampleRateHz: Int = 44100
    private var channelCount: Int = 2
    private var lastEmitMs: Long = 0L

    private val monoRing = FloatArray(FFT_SIZE)
    private var ringWritePos = 0
    private var ringFilled = 0

    private val fftReal = DoubleArray(FFT_SIZE)
    private val fftImag = DoubleArray(FFT_SIZE)
    private val hannWindow = DoubleArray(FFT_SIZE) { i ->
        0.5 * (1.0 - cos(2.0 * PI * i / (FFT_SIZE - 1)))
    }
    private val smoothed10 = FloatArray(EqualizerPresets.BAND_COUNT) { IDLE_EQ_LEVEL }

    override fun flush(sampleRateHz: Int, channelCount: Int, encoding: @C.PcmEncoding Int) {
        this.sampleRateHz = sampleRateHz.coerceAtLeast(8000)
        this.channelCount = channelCount.coerceAtLeast(1)
        ringWritePos = 0
        ringFilled = 0
    }

    override fun handleBuffer(buffer: ByteBuffer) {
        val dup = buffer.duplicate().order(ByteOrder.LITTLE_ENDIAN)
        val bytesPerFrame = 2 * channelCount
        val frameCount = dup.remaining() / bytesPerFrame
        if (frameCount <= 0) return

        val basePos = dup.position()
        for (f in 0 until frameCount) {
            var monoSum = 0f
            val frameOffset = basePos + f * bytesPerFrame
            for (ch in 0 until channelCount) {
                monoSum += dup.getShort(frameOffset + ch * 2) / 32768f
            }
            monoRing[ringWritePos] = monoSum / channelCount
            ringWritePos = (ringWritePos + 1) % FFT_SIZE
            if (ringFilled < FFT_SIZE) ringFilled++
        }

        val now = System.currentTimeMillis()
        if (now - lastEmitMs < 40L) return
        lastEmitMs = now

        _isPcmActive.value = true

        // Construir bloque ordenado cronológicamente con ventana Hann
        val available = ringFilled
        val oldestStart = if (available < FFT_SIZE) 0 else ringWritePos
        for (i in 0 until FFT_SIZE) {
            val sample = if (i < available) {
                monoRing[(oldestStart + i) % FFT_SIZE].toDouble()
            } else {
                0.0
            }
            fftReal[i] = sample * hannWindow[i]
            fftImag[i] = 0.0
        }

        computeRadix2Fft(fftReal, fftImag)

        val nyquistBins = FFT_SIZE / 2
        val binHz = sampleRateHz.toDouble() / FFT_SIZE
        val scale = FFT_SIZE * 0.25

        val eqBars = List(EqualizerPresets.BAND_COUNT) { bandIdx ->
            val center = EqualizerPresets.CENTER_FREQUENCIES_HZ[bandIdx].toDouble()
            val lowFreq = center / sqrt(2.0)
            val highFreq = center * sqrt(2.0)
            var binLow = (lowFreq / binHz).toInt().coerceIn(1, nyquistBins - 1)
            var binHigh = (highFreq / binHz).toInt().coerceIn(1, nyquistBins - 1)
            if (binHigh < binLow) {
                val nearest = (center / binHz).roundToInt().coerceIn(1, nyquistBins - 1)
                binLow = nearest
                binHigh = nearest
            }

            var peakMag = 0.0
            var energySum = 0.0
            var count = 0
            for (k in binLow..binHigh) {
                val mag = hypot(fftReal[k], fftImag[k]) / scale
                if (mag > peakMag) peakMag = mag
                energySum += mag * mag
                count++
            }
            val rmsMag = sqrt(energySum / count.coerceAtLeast(1))
            val combined = peakMag * 0.65 + rmsMag * 0.35
            val normalized = (log10(1.0 + combined * 20.0) / log10(21.0)).toFloat()
            val target = (IDLE_EQ_LEVEL + normalized * 0.92f).coerceIn(IDLE_EQ_LEVEL, 1.0f)
            smoothed10[bandIdx] = smoothed10[bandIdx] * 0.38f + target * 0.62f
            smoothed10[bandIdx]
        }

        _equalizerSpectrumBars.value = eqBars

        // Proyección simétrica y suavizada para el visualizador de onda lavanda (26 barras)
        val visCount = AppConfig.VISUALIZER_BAR_COUNT
        val half = (visCount - 1).coerceAtLeast(1) / 2f
        val visBars = List(visCount) { idx ->
            val t = idx.toFloat() / (visCount - 1).coerceAtLeast(1)
            val pos = t * (eqBars.size - 1)
            val lo = pos.toInt().coerceIn(0, eqBars.lastIndex)
            val hi = (lo + 1).coerceIn(0, eqBars.lastIndex)
            val frac = pos - lo
            val interpolated = eqBars[lo] * (1f - frac) + eqBars[hi] * frac
            val distFromCenter = abs(idx - half) / half.coerceAtLeast(1f)
            val centerBoost = 1.0f - (distFromCenter * 0.28f)
            (IDLE_VIS_LEVEL + (interpolated - IDLE_EQ_LEVEL) * 0.96f * centerBoost)
                .coerceIn(IDLE_VIS_LEVEL, 1.0f)
        }
        _spectrumBars.value = visBars
    }

    fun resetIdle() {
        _isPcmActive.value = false
        for (i in smoothed10.indices) {
            smoothed10[i] = IDLE_EQ_LEVEL
        }
        _equalizerSpectrumBars.value = List(EqualizerPresets.BAND_COUNT) { IDLE_EQ_LEVEL }
        _spectrumBars.value = List(AppConfig.VISUALIZER_BAR_COUNT) { IDLE_VIS_LEVEL }
    }

    private fun computeRadix2Fft(real: DoubleArray, imag: DoubleArray) {
        val n = real.size
        var j = 0
        for (i in 1 until n) {
            var bit = n shr 1
            while ((j and bit) != 0) {
                j = j xor bit
                bit = bit shr 1
            }
            j = j xor bit
            if (i < j) {
                val tr = real[i]
                real[i] = real[j]
                real[j] = tr
                val ti = imag[i]
                imag[i] = imag[j]
                imag[j] = ti
            }
        }

        var len = 2
        while (len <= n) {
            val half = len / 2
            val angle = -2.0 * PI / len
            val wLenR = cos(angle)
            val wLenI = sin(angle)
            var i = 0
            while (i < n) {
                var wR = 1.0
                var wI = 0.0
                for (k in 0 until half) {
                    val evenIdx = i + k
                    val oddIdx = evenIdx + half
                    val uR = real[evenIdx]
                    val uI = imag[evenIdx]
                    val vR = real[oddIdx] * wR - imag[oddIdx] * wI
                    val vI = real[oddIdx] * wI + imag[oddIdx] * wR
                    real[evenIdx] = uR + vR
                    imag[evenIdx] = uI + vI
                    real[oddIdx] = uR - vR
                    imag[oddIdx] = uI - vI

                    val nextWR = wR * wLenR - wI * wLenI
                    wI = wR * wLenI + wI * wLenR
                    wR = nextWR
                }
                i += len
            }
            len = len shl 1
        }
    }
}

/**
 * Coordinador central del ecualizador DSP de 10 bandas conectado a MusaEqualizerAudioProcessor.
 */
@OptIn(UnstableApi::class)
class MusaAudioEffectsManager(
    private val equalizerProcessor: MusaEqualizerAudioProcessor,
    private val spectrumSink: MusaSpectrumBufferSink
) {
    private val _state = MutableStateFlow(EqualizerUiState())
    val state: StateFlow<EqualizerUiState> = _state.asStateFlow()

    private var lastPrefs: UserPreferences = UserPreferences()
    private var currentTrack: Track? = null
    private var isPlayingNow: Boolean = false
    private var hasPlaybackError: Boolean = false

    fun applyPreferences(prefs: UserPreferences) {
        lastPrefs = prefs
        val gains = resolveEffectiveGains(prefs)
        equalizerProcessor.updateSettings(
            enabled = prefs.equalizerEnabled,
            gainsDb = gains
        )
        publishState()
    }

    fun updatePlaybackStatus(track: Track?, isPlaying: Boolean, hasError: Boolean) {
        currentTrack = track
        isPlayingNow = isPlaying
        hasPlaybackError = hasError
        publishState()
    }

    private fun resolveEffectiveGains(prefs: UserPreferences): List<Float> {
        val preset = EqualizerPresets.findById(prefs.equalizerPresetId)
        return when {
            prefs.equalizerPresetId == EqualizerPresets.PRESET_CUSTOM ->
                EqualizerPresets.normalizeGains(
                    if (prefs.equalizerBandLevelsDb.size == EqualizerPresets.BAND_COUNT) {
                        prefs.equalizerBandLevelsDb
                    } else {
                        prefs.customEqualizerBandLevelsDb
                    }
                )
            preset != null -> preset.gainsDb
            else -> EqualizerPresets.normalizeGains(prefs.equalizerBandLevelsDb)
        }
    }

    private fun publishState() {
        val gains = resolveEffectiveGains(lastPrefs)
        val pcmActive = equalizerProcessor.isPcmFlowActive || spectrumSink.isPcmActive.value
        val statusMsg = when {
            hasPlaybackError ->
                "No se detectó flujo PCM activo debido a un error en el archivo de audio."
            isPlayingNow && !pcmActive ->
                "Esperando búfer PCM del motor de audio para aplicar DSP en vivo."
            else -> null
        }

        val bands = EqualizerPresets.CENTER_FREQUENCIES_HZ.mapIndexed { idx, freq ->
            EqualizerBandUi(
                index = idx,
                centerFreqHz = freq,
                label = EqualizerPresets.formatFreqLabel(freq),
                shortLabel = EqualizerPresets.formatFreqShortLabel(freq),
                gainDb = gains.getOrElse(idx) { 0f }
            )
        }

        _state.value = EqualizerUiState(
            isSupported = true,
            isEnabled = lastPrefs.equalizerEnabled,
            selectedPresetId = lastPrefs.equalizerPresetId,
            presets = EqualizerPresets.ALL,
            bands = bands,
            customSavedGainsDb = EqualizerPresets.normalizeGains(lastPrefs.customEqualizerBandLevelsDb),
            hasCustomSaved = lastPrefs.hasCustomEqualizerSaved,
            isPcmActive = pcmActive,
            sampleRateHz = equalizerProcessor.configuredSampleRateHz,
            dspStatusMessage = statusMsg
        )
    }

    fun release() {
        equalizerProcessor.reset()
    }
}
