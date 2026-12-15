package com.example

import android.app.Application
import com.example.core.prefs.UserPreferencesRepository
import com.example.data.database.MusaDatabase
import com.example.data.downloads.DownloadManagerRepository
import com.example.data.local.LocalMusicScanner
import com.example.data.remote.OnlineMusicRepository
import com.example.data.repository.MusaRepository
import com.example.service.MusaAudioEffectsManager
import com.example.service.MusaEqualizerAudioProcessor
import com.example.service.MusaSpectrumBufferSink
import com.example.service.PlaybackController
import com.example.service.radio.FmRadioController

class MusaApplication : Application() {

    val database: MusaDatabase by lazy { MusaDatabase.getInstance(this) }
    val preferencesRepository: UserPreferencesRepository by lazy { UserPreferencesRepository(this) }
    val localScanner: LocalMusicScanner by lazy { LocalMusicScanner(this) }
    val onlineMusicRepository: OnlineMusicRepository by lazy { OnlineMusicRepository() }
    val downloadManagerRepository: DownloadManagerRepository by lazy {
        DownloadManagerRepository(this, database.musaDao())
    }
    val repository: MusaRepository by lazy {
        MusaRepository(
            dao = database.musaDao(),
            localScanner = localScanner,
            onlineRepo = onlineMusicRepository,
            downloadRepo = downloadManagerRepository,
            preferencesRepo = preferencesRepository
        )
    }

    val equalizerProcessor: MusaEqualizerAudioProcessor by lazy { MusaEqualizerAudioProcessor() }
    val spectrumSink: MusaSpectrumBufferSink by lazy { MusaSpectrumBufferSink() }
    val audioEffectsManager: MusaAudioEffectsManager by lazy {
        MusaAudioEffectsManager(
            equalizerProcessor = equalizerProcessor,
            spectrumSink = spectrumSink
        )
    }

    val fmRadioController: FmRadioController by lazy {
        FmRadioController(
            context = this,
            repository = repository
        )
    }

    val playbackController: PlaybackController by lazy {
        PlaybackController(
            context = this,
            repository = repository,
            preferencesRepository = preferencesRepository,
            spectrumSink = spectrumSink,
            audioEffectsManager = audioEffectsManager
        )
    }
}
