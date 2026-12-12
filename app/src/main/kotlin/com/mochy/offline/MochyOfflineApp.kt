package com.mochy.offline

import android.app.Application
import com.mochy.offline.audiolab.AudioLabController
import com.mochy.offline.audiolab.DacManager
import com.mochy.offline.data.AppPreferences
import com.mochy.offline.data.MediaStoreRepository
import com.mochy.offline.lyrics.LyricsRepository
import com.mochy.offline.otg.OtgStorageManager
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

class MochyOfflineApp : Application() {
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
