package com.dash.music

import android.app.Application
import com.dash.music.audiolab.AudioLabController
import com.dash.music.audiolab.DacManager
import com.dash.music.data.AppPreferences
import com.dash.music.data.MediaStoreRepository
import com.dash.music.lyrics.LyricsRepository
import com.dash.music.otg.OtgStorageManager
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

class DashPlayerApp : Application() {
    lateinit var preferences: AppPreferences
        private set
    lateinit var mediaStoreRepository: MediaStoreRepository
        private set
    lateinit var otgStorageManager: OtgStorageManager
        private set
    lateinit var lyricsRepository: LyricsRepository
        private set
    lateinit var audioLabController: AudioLabController
        private set
    lateinit var dacManager: DacManager
        private set

    private val _storageEvents = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val storageEvents: SharedFlow<Unit> = _storageEvents.asSharedFlow()

    override fun onCreate() {
        super.onCreate()
        preferences = AppPreferences(this)
        mediaStoreRepository = MediaStoreRepository(this)
        otgStorageManager = OtgStorageManager(this)
        lyricsRepository = LyricsRepository(this, otgStorageManager)
        audioLabController = AudioLabController(this, preferences)
        dacManager = DacManager(this)
    }

    fun notifyStorageChanged() {
        _storageEvents.tryEmit(Unit)
    }
}
