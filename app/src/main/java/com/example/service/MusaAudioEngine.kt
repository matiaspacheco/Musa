package com.example.service

import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import android.media.audiofx.LoudnessEnhancer
import android.media.audiofx.Virtualizer
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.audio.TeeAudioProcessor
import com.example.core.config.AppConfig
import com.example.core.prefs.UserPreferences
import com.example.data.model.EqualizerBandUi
import com.example.data.model.EqualizerUiState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Analizador de espectro PCM en tiempo real sin necesidad de permiso de micrófono.
 */
@OptIn(UnstableApi::class)
class MusaSpectrumBufferSink : TeeAudioProcessor.AudioBufferSink {

    private val _spectrumBars = MutableStateFlow(List(AppConfig.VISUALIZER_BAR_COUNT) { 0.14f })
    val spectrumBars: StateFlow<List<Float>> = _spectrumBars.asStateFlow()

    private var sampleRateHz: Int = 44100
    private var channelCount: Int = 2
    private var lastEmitMs: Long = 0L
    private val smoothed = FloatArray(AppConfig.VISUALIZER_BAR_COUNT) { 0.14f }

    override fun flush(sampleRateHz: Int, channelCount: Int, encoding: @C.PcmEncoding Int) {
        this.sampleRateHz = sampleRateHz.coerceAtLeast(8000)
        this.channelCount = channelCount.coerceAtLeast(1)
    }

    override fun handleBuffer(buffer: ByteBuffer) {
        val now = System.currentTimeMillis()
        if (now - lastEmitMs < 40L) return
        lastEmitMs = now

        val dup = buffer.duplicate().order(ByteOrder.LITTLE_ENDIAN)
        val totalShorts = dup.remaining() / 2
        if (totalShorts < AppConfig.VISUALIZER_BAR_COUNT * channelCount) return

        val step = maxOf(1, totalShorts / 256)
        val samples = FloatArray(256)
        var count = 0
        var idx = 0
        while (idx < totalShorts && count < samples.size) {
            val bytePos = dup.position() + idx * 2
            if (bytePos + 1 >= dup.limit()) break
            val sample = dup.getShort(bytePos) / 32768f
            samples[count++] = sample
            idx += step
        }
        if (count < AppConfig.VISUALIZER_BAR_COUNT) return

        val barCount = AppConfig.VISUALIZER_BAR_COUNT
        val bandSize = maxOf(1, count / barCount)
        val output = List(barCount) { band ->
            val start = band * bandSize
            val end = min(count, start + bandSize)
            var sumSq = 0f
            var diffSum = 0f
            var prev = samples[start]
            for (i in start until end) {
                val v = samples[i]
                sumSq += v * v
                diffSum += abs(v - prev)
                prev = v
            }
            val n = (end - start).coerceAtLeast(1)
            val rms = sqrt(sumSq / n)
            val hfAccent = (diffSum / n) * (0.4f + band * 0.12f)
            val centerBoost = 1.0f - (abs(band - barCount / 2f) / (barCount / 2f)) * 0.25f
            val target = ((rms * 2.9f + hfAccent * 0.85f) * centerBoost + 0.12f).coerceIn(0.12f, 1.0f)
            smoothed[band] = smoothed[band] * 0.45f + target * 0.55f
            smoothed[band]
        }
        _spectrumBars.value = output
    }

    fun resetIdle() {
        for (i in smoothed.indices) {
            smoothed[i] = 0.14f
        }
        _spectrumBars.value = List(AppConfig.VISUALIZER_BAR_COUNT) { 0.14f }
    }
}

/**
 * Gestor real de Equalizer, BassBoost, Virtualizer y LoudnessEnhancer conectado a ExoPlayer.
 */
class MusaAudioEffectsManager {
    private var equalizer: Equalizer? = null
    private var bassBoost: BassBoost? = null
    private var virtualizer: Virtualizer? = null
    private var loudnessEnhancer: LoudnessEnhancer? = null
    private var currentSessionId: Int = 0

    private val _state = MutableStateFlow(EqualizerUiState())
    val state: StateFlow<EqualizerUiState> = _state.asStateFlow()

    fun attachToSession(audioSessionId: Int, prefs: UserPreferences) {
        if (audioSessionId <= 0 || audioSessionId == currentSessionId) {
            applyPreferences(prefs)
            return
        }
        release()
        currentSessionId = audioSessionId

        equalizer = runCatching {
            Equalizer(0, audioSessionId)
        }.getOrNull()

        bassBoost = runCatching {
            BassBoost(0, audioSessionId)
        }.getOrNull()

        virtualizer = runCatching {
            Virtualizer(0, audioSessionId)
        }.getOrNull()

        loudnessEnhancer = runCatching {
            LoudnessEnhancer(audioSessionId)
        }.getOrNull()

        applyPreferences(prefs)
        publishState()
    }

    fun applyPreferences(prefs: UserPreferences) {
        equalizer?.let { eq ->
            runCatching {
                eq.enabled = prefs.equalizerEnabled
                val bands = eq.numberOfBands.toInt()
                val range = eq.bandLevelRange
                if (prefs.equalizerPresetIndex in 0 until eq.numberOfPresets.toInt()) {
                    eq.usePreset(prefs.equalizerPresetIndex.toShort())
                } else if (prefs.equalizerBandLevels.size == bands) {
                    for (b in 0 until bands) {
                        val level = prefs.equalizerBandLevels[b].coerceIn(range[0].toInt(), range[1].toInt())
                        eq.setBandLevel(b.toShort(), level.toShort())
                    }
                }
            }
        }
        bassBoost?.let { bb ->
            runCatching {
                bb.enabled = prefs.equalizerEnabled && prefs.bassBoostStrength > 0
                if (bb.strengthSupported) {
                    bb.setStrength(prefs.bassBoostStrength.coerceIn(0, 1000).toShort())
                }
            }
        }
        virtualizer?.let { virt ->
            runCatching {
                virt.enabled = prefs.equalizerEnabled && prefs.virtualizerStrength > 0
                if (virt.strengthSupported) {
                    virt.setStrength(prefs.virtualizerStrength.coerceIn(0, 1000).toShort())
                }
            }
        }
        loudnessEnhancer?.let { le ->
            runCatching {
                le.enabled = prefs.loudnessEnabled
                le.setTargetGain(if (prefs.loudnessEnabled) 600 else 0)
            }
        }
        publishState()
    }

    fun setBandLevel(bandIndex: Int, levelMb: Int) {
        equalizer?.let { eq ->
            runCatching {
                val range = eq.bandLevelRange
                val clamped = levelMb.coerceIn(range[0].toInt(), range[1].toInt())
                eq.setBandLevel(bandIndex.toShort(), clamped.toShort())
            }
        }
        publishState()
    }

    fun selectPreset(presetIndex: Int) {
        equalizer?.let { eq ->
            runCatching {
                if (presetIndex in 0 until eq.numberOfPresets.toInt()) {
                    eq.usePreset(presetIndex.toShort())
                }
            }
        }
        publishState()
    }

    private fun publishState() {
        val eq = equalizer
        if (eq == null) {
            _state.value = EqualizerUiState(
                isSupported = false,
                audioSessionId = currentSessionId
            )
            return
        }

        val bands = runCatching {
            val count = eq.numberOfBands.toInt()
            val range = eq.bandLevelRange
            List(count) { idx ->
                EqualizerBandUi(
                    index = idx,
                    centerFreqHz = eq.getCenterFreq(idx.toShort()) / 1000,
                    levelMb = eq.getBandLevel(idx.toShort()).toInt(),
                    minLevelMb = range[0].toInt(),
                    maxLevelMb = range[1].toInt()
                )
            }
        }.getOrDefault(emptyList())

        val presets = runCatching {
            List(eq.numberOfPresets.toInt()) { idx -> eq.getPresetName(idx.toShort()) }
        }.getOrDefault(emptyList())

        val currentPreset = runCatching { eq.currentPreset.toInt() }.getOrDefault(-1)

        _state.value = EqualizerUiState(
            isSupported = bands.isNotEmpty(),
            isEnabled = runCatching { eq.enabled }.getOrDefault(false),
            audioSessionId = currentSessionId,
            presets = presets,
            selectedPresetIndex = currentPreset,
            bands = bands,
            bassBoostSupported = bassBoost?.strengthSupported == true,
            bassBoostStrength = runCatching { bassBoost?.roundedStrength?.toInt() ?: 0 }.getOrDefault(0),
            virtualizerSupported = virtualizer?.strengthSupported == true,
            virtualizerStrength = runCatching { virtualizer?.roundedStrength?.toInt() ?: 0 }.getOrDefault(0),
            loudnessSupported = loudnessEnhancer != null,
            loudnessEnabled = runCatching { loudnessEnhancer?.enabled ?: false }.getOrDefault(false)
        )
    }

    fun release() {
        runCatching { equalizer?.release() }
        runCatching { bassBoost?.release() }
        runCatching { virtualizer?.release() }
        runCatching { loudnessEnhancer?.release() }
        equalizer = null
        bassBoost = null
        virtualizer = null
        loudnessEnhancer = null
        currentSessionId = 0
    }
}
