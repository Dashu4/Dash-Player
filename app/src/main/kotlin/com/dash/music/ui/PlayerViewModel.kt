package com.dash.music.ui

import android.app.Application
import android.content.ComponentName
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.dash.music.DashPlayerApp
import com.dash.music.data.Album
import com.dash.music.data.Artist
import com.dash.music.data.AudioLabState
import com.dash.music.data.DacInfo
import com.dash.music.data.LyricsData
import com.dash.music.data.OtgFolder
import com.dash.music.data.Playlist
import com.dash.music.data.Song
import com.dash.music.debug.DebugLogger
import com.dash.music.service.OfflineMusicService
import com.dash.music.service.OfflineMusicService.Companion.toMediaItem
import com.dash.music.updater.GitHubUpdater
import com.dash.music.updater.UpdateStatus
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.guava.await
import kotlinx.coroutines.launch

data class MainUiState(
    val localSongs: List<Song> = emptyList(),
    val otgSongs: List<Song> = emptyList(),
    val otgFolders: List<OtgFolder> = emptyList(),
    val scanAllMusic: Boolean = true,
    val includeMp4Audio: Boolean = false,
    val customFolders: List<OtgFolder> = emptyList(),
    val detectedVolumes: List<String> = emptyList(),
    val githubToken: String = "",
    val updateStatus: UpdateStatus = UpdateStatus.Idle,
    val albums: List<Album> = emptyList(),
    val artists: List<Artist> = emptyList(),
    val playlists: List<Playlist> = emptyList(),
    val searchQuery: String = "",
    val isScanning: Boolean = false,
    val currentSong: Song? = null,
    val liveBitrateKbps: Int = 0,
    val visualizerBars: List<Float> = List(24) { 0.08f },
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val shuffleEnabled: Boolean = false,
    val repeatMode: Int = Player.REPEAT_MODE_OFF,
    val lyricsEnabled: Boolean = true,
    val onlineLyricsEnabled: Boolean = true,
    val showLyricsPanel: Boolean = false,
    val currentLyrics: LyricsData? = null,
    val audioLab: AudioLabState = AudioLabState(),
    val connectedDac: DacInfo? = null
)

class PlayerViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as DashPlayerApp
    private val _state = MutableStateFlow(
        MainUiState(
            lyricsEnabled = app.preferences.lyricsEnabled.value,
            onlineLyricsEnabled = app.preferences.onlineLyricsEnabled.value,
            audioLab = app.audioLabController.state.value,
            connectedDac = app.dacManager.connectedDac.value,
            playlists = app.preferences.playlists.value,
            scanAllMusic = app.preferences.scanAllMusic.value,
            includeMp4Audio = app.preferences.includeMp4Audio.value,
            githubToken = app.preferences.githubToken.value
        )
    )
    val state: StateFlow<MainUiState> = _state.asStateFlow()

    private var controller: MediaController? = null

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            _state.update { it.copy(isPlaying = isPlaying) }
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            val all = _state.value.localSongs + _state.value.otgSongs
            val song = all.firstOrNull { it.id == mediaItem?.mediaId }
            _state.update {
                it.copy(
                    currentSong = song,
                    liveBitrateKbps = song?.bitrateKbps ?: 0,
                    currentLyrics = null
                )
            }
            if (song != null && _state.value.lyricsEnabled) {
                loadLyricsFor(song)
            }
        }

        override fun onTracksChanged(tracks: androidx.media3.common.Tracks) {
            for (group in tracks.groups) {
                if (group.type == androidx.media3.common.C.TRACK_TYPE_AUDIO && group.isSelected) {
                    for (i in 0 until group.length) {
                        val fmt = group.getTrackFormat(i)
                        if (fmt.bitrate > 0) {
                            _state.update { it.copy(liveBitrateKbps = fmt.bitrate / 1000) }
                            return
                        }
                    }
                }
            }
        }

        override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
            _state.update { it.copy(shuffleEnabled = shuffleModeEnabled) }
        }

        override fun onRepeatModeChanged(repeatMode: Int) {
            _state.update { it.copy(repeatMode = repeatMode) }
        }
    }

    init {
        connectController()
        refreshLibrary()
        observeStorageEvents()
        observeLyricsSetting()
        observeAudioLabAndDac()
        startPositionTicker()
    }

    val eqPresets: List<String> get() = app.audioLabController.presets.keys.toList()

    private fun observeAudioLabAndDac() {
        viewModelScope.launch {
            app.audioLabController.state.collect { lab ->
                _state.update { it.copy(audioLab = lab) }
            }
        }
        viewModelScope.launch {
            app.dacManager.connectedDac.collect { dac ->
                _state.update { it.copy(connectedDac = dac) }
            }
        }
        viewModelScope.launch {
            app.preferences.playlists.collect { list ->
                _state.update { it.copy(playlists = list) }
            }
        }
    }

    private fun connectController() {
        viewModelScope.launch {
            try {
                val token = SessionToken(
                    app,
                    ComponentName(app, OfflineMusicService::class.java)
                )
                val ctrl = MediaController.Builder(app, token).buildAsync().await()
                ctrl.addListener(playerListener)
                controller = ctrl
                syncCurrentFromController(ctrl)
            } catch (_: Exception) {
            }
        }
    }

    private fun observeStorageEvents() {
        viewModelScope.launch {
            app.storageEvents.collect {
                refreshLibrary()
            }
        }
    }

    private fun observeLyricsSetting() {
        viewModelScope.launch {
            app.preferences.lyricsEnabled.collect { enabled ->
                _state.update {
                    it.copy(
                        lyricsEnabled = enabled,
                        showLyricsPanel = if (!enabled) false else it.showLyricsPanel,
                        currentLyrics = if (!enabled) null else it.currentLyrics
                    )
                }
                if (enabled) {
                    _state.value.currentSong?.let { loadLyricsFor(it) }
                }
            }
        }
        viewModelScope.launch {
            app.preferences.onlineLyricsEnabled.collect { allowOnline ->
                _state.update { it.copy(onlineLyricsEnabled = allowOnline) }
                if (allowOnline && _state.value.lyricsEnabled) {
                    _state.value.currentSong?.let { loadLyricsFor(it) }
                }
            }
        }
    }

    private fun startPositionTicker() {
        viewModelScope.launch {
            var tick = 0
            while (true) {
                val ctrl = controller
                if (ctrl != null && ctrl.isPlaying) {
                    val bars = app.audioLabController.dspProcessor.visualizerBars.toList()
                    tick++
                    _state.update {
                        it.copy(
                            visualizerBars = bars,
                            positionMs = if (tick % 8 == 0) ctrl.currentPosition.coerceAtLeast(0L) else it.positionMs,
                            durationMs = if (tick % 8 == 0) ctrl.duration.coerceAtLeast(0L) else it.durationMs
                        )
                    }
                    if (tick % 40 == 0) {
                        val pos = ctrl.currentPosition.coerceAtLeast(0L)
                        _state.value.currentSong?.let { s ->
                            app.preferences.savePlaybackState(s.id, pos)
                        }
                    }
                    delay(50L) // ~20fps smooth visualizer updates
                } else {
                    if (_state.value.visualizerBars.any { it > 0.1f }) {
                        _state.update { it.copy(visualizerBars = List(24) { 0.08f }) }
                    }
                    delay(250L)
                }
            }
        }
    }

    fun refreshLibrary() {
        viewModelScope.launch {
            _state.update { it.copy(isScanning = true) }
            val scanAll = app.preferences.scanAllMusic.value
            val includeMp4 = app.preferences.includeMp4Audio.value
            val customFolders = mutableListOf<OtgFolder>()
            val local = if (scanAll) {
                app.mediaStoreRepository.loadLocalSongs(includeMp4)
            } else {
                val customSongs = mutableListOf<Song>()
                for (treeUri in app.preferences.customMusicFolders.value) {
                    val (folder, songs) = app.otgStorageManager.scanOtgFolder(treeUri, includeMp4)
                    customFolders.add(folder)
                    customSongs.addAll(songs.map { it.copy(isOtg = false) })
                }
                customSongs
            }
            val detected = app.otgStorageManager.detectRemovableVolumes()
            val folders = mutableListOf<OtgFolder>()
            val otgSongs = mutableListOf<Song>()

            for (treeUri in app.preferences.otgTreeUris.value) {
                val (folder, songs) = app.otgStorageManager.scanOtgFolder(treeUri, includeMp4)
                folders.add(folder)
                otgSongs.addAll(songs)
            }

            val combined = local + otgSongs
            val albums = combined.groupBy { it.album }.entries
                .sortedBy { it.key.lowercase() }
                .map { (name, tracks) ->
                    Album(
                        id = tracks.first().albumId,
                        name = name,
                        artist = tracks.first().artist,
                        artworkUri = tracks.firstNotNullOfOrNull { it.artworkUri },
                        songCount = tracks.size
                    )
                }

            val artists = combined.groupBy { it.artist }.entries
                .sortedBy { it.key.lowercase() }
                .map { (name, tracks) ->
                    Artist(
                        name = name,
                        songCount = tracks.size,
                        albumCount = tracks.map { it.album }.distinct().size
                    )
                }

            _state.update {
                it.copy(
                    localSongs = local,
                    otgSongs = otgSongs,
                    otgFolders = folders,
                    scanAllMusic = scanAll,
                    customFolders = customFolders,
                    detectedVolumes = detected,
                    albums = albums,
                    artists = artists,
                    isScanning = false
                )
            }
            controller?.let { syncCurrentFromController(it) }
            if (_state.value.currentSong == null) {
                val lastId = app.preferences.getLastSongId()
                val lastSong = combined.firstOrNull { it.id == lastId }
                if (lastSong != null) {
                    _state.update {
                        it.copy(
                            currentSong = lastSong,
                            positionMs = app.preferences.getLastPositionMs(),
                            durationMs = lastSong.durationMs
                        )
                    }
                }
            }
            DebugLogger.log("Library", "Scanned ${local.size} local, ${otgSongs.size} OTG songs")
        }
    }

    fun createPlaylist(name: String) {
        val created = app.preferences.createPlaylist(name)
        DebugLogger.log("Playlist", "Created '${created.name}'")
    }

    fun deletePlaylist(playlistId: String) {
        app.preferences.deletePlaylist(playlistId)
        DebugLogger.log("Playlist", "Deleted playlist $playlistId")
    }

    fun addSongToPlaylist(playlistId: String, songId: String) {
        app.preferences.addSongToPlaylist(playlistId, songId)
        DebugLogger.log("Playlist", "Added song to playlist")
    }

    fun removeSongFromPlaylist(playlistId: String, songId: String) {
        app.preferences.removeSongFromPlaylist(playlistId, songId)
    }

    fun sendDebugReport() {
        val s = _state.value
        val report = DebugLogger.buildReport(
            context = app,
            localCount = s.localSongs.size,
            otgCount = s.otgSongs.size,
            playlistCount = s.playlists.size
        )
        DebugLogger.shareReport(app, report)
    }

    fun addOtgFolder(treeUri: Uri) {
        try {
            app.contentResolver.takePersistableUriPermission(
                treeUri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        } catch (_: SecurityException) {
        }
        app.preferences.addOtgTreeUri(treeUri.toString())
        refreshLibrary()
    }

    fun removeOtgFolder(treeUriString: String) {
        app.preferences.removeOtgTreeUri(treeUriString)
        refreshLibrary()
    }

    fun setScanAllMusic(scanAll: Boolean) {
        app.preferences.setScanAllMusic(scanAll)
        refreshLibrary()
    }

    fun setIncludeMp4Audio(enabled: Boolean) {
        app.preferences.setIncludeMp4Audio(enabled)
        _state.update { it.copy(includeMp4Audio = enabled) }
        refreshLibrary()
    }

    fun addCustomMusicFolder(treeUri: Uri) {
        try {
            app.contentResolver.takePersistableUriPermission(
                treeUri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        } catch (_: SecurityException) {
        }
        app.preferences.addCustomMusicFolder(treeUri.toString())
        app.preferences.setScanAllMusic(false)
        refreshLibrary()
    }

    fun removeCustomMusicFolder(treeUriString: String) {
        app.preferences.removeCustomMusicFolder(treeUriString)
        refreshLibrary()
    }

    fun setGithubToken(token: String) {
        app.preferences.setGithubToken(token)
        _state.update { it.copy(githubToken = token.trim()) }
    }

    fun checkAndUpdateApp() {
        viewModelScope.launch {
            GitHubUpdater.checkAndDownloadLatest(
                context = app,
                githubToken = _state.value.githubToken,
                onStatus = { status ->
                    _state.update { it.copy(updateStatus = status) }
                }
            )
        }
    }

    fun playSong(song: Song, queue: List<Song>) {
        val ctrl = controller ?: return
        val index = queue.indexOfFirst { it.id == song.id }.coerceAtLeast(0)
        ctrl.setMediaItems(queue.map { it.toMediaItem() }, index, 0L)
        ctrl.prepare()
        ctrl.play()
        _state.update { it.copy(currentSong = song, isPlaying = true, currentLyrics = null) }
        if (_state.value.lyricsEnabled) {
            loadLyricsFor(song)
        }
    }

    fun playExternalUri(uri: Uri) {
        val name = uri.lastPathSegment?.substringAfterLast('/') ?: "Audio Track"
        val song = Song(
            id = "ext:${uri.hashCode()}",
            title = name,
            artist = "External / OTG",
            album = "Opened File",
            albumId = 0L,
            durationMs = 0L,
            uri = uri,
            artworkUri = null,
            isOtg = true
        )
        playSong(song, listOf(song))
    }

    fun togglePlayPause() {
        val ctrl = controller ?: return
        if (ctrl.mediaItemCount == 0) {
            val all = _state.value.localSongs + _state.value.otgSongs
            val target = _state.value.currentSong ?: all.firstOrNull() ?: return
            val idx = all.indexOfFirst { it.id == target.id }.coerceAtLeast(0)
            val resumePos = _state.value.positionMs.coerceAtLeast(0L)
            ctrl.setMediaItems(all.map { it.toMediaItem() }, idx, resumePos)
            ctrl.prepare()
            ctrl.play()
            return
        }
        if (ctrl.isPlaying) {
            ctrl.pause()
            _state.value.currentSong?.let { app.preferences.savePlaybackState(it.id, ctrl.currentPosition) }
        } else {
            ctrl.play()
        }
    }

    fun skipNext() {
        controller?.seekToNextMediaItem()
    }

    fun skipPrevious() {
        controller?.seekToPreviousMediaItem()
    }

    fun seekTo(positionMs: Long) {
        controller?.seekTo(positionMs)
        _state.update { it.copy(positionMs = positionMs) }
        _state.value.currentSong?.let { app.preferences.savePlaybackState(it.id, positionMs) }
    }

    fun toggleQuickAudioFx() {
        val next = !_state.value.audioLab.enabled
        app.audioLabController.setEnabled(next)
        if (next && !_state.value.audioLab.megaBassEnabled) {
            app.audioLabController.setMegaBassEnabled(true)
        }
    }

    private fun syncCurrentFromController(ctrl: MediaController) {
        val all = _state.value.localSongs + _state.value.otgSongs
        val currentId = ctrl.currentMediaItem?.mediaId
        val song = all.firstOrNull { it.id == currentId } ?: _state.value.currentSong
        _state.update {
            it.copy(
                currentSong = song,
                isPlaying = ctrl.isPlaying,
                positionMs = ctrl.currentPosition.coerceAtLeast(0L),
                durationMs = ctrl.duration.coerceAtLeast(song?.durationMs ?: 0L),
                shuffleEnabled = ctrl.shuffleModeEnabled,
                repeatMode = ctrl.repeatMode,
                liveBitrateKbps = song?.bitrateKbps ?: it.liveBitrateKbps
            )
        }
    }

    fun toggleShuffle() {
        val ctrl = controller ?: return
        ctrl.shuffleModeEnabled = !ctrl.shuffleModeEnabled
    }

    fun cycleRepeat() {
        val ctrl = controller ?: return
        ctrl.repeatMode = when (ctrl.repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
    }

    fun setSearchQuery(query: String) {
        _state.update { it.copy(searchQuery = query) }
    }

    /** Master enable/disable option for lyrics (from Settings or Player). */
    fun setLyricsEnabled(enabled: Boolean) {
        app.preferences.setLyricsEnabled(enabled)
        if (!enabled) app.lyricsRepository.clearCache()
    }

    /** Toggle online lyrics fetching (LRCLIB). */
    fun setOnlineLyricsEnabled(enabled: Boolean) {
        app.preferences.setOnlineLyricsEnabled(enabled)
    }

    // Audio Lab controls
    val audioLabController get() = app.audioLabController
    fun setAudioLabEnabled(enabled: Boolean) = app.audioLabController.setEnabled(enabled)
    fun setEqPreset(preset: String) = app.audioLabController.applyPreset(preset)
    fun setEqBandLevel(bandIndex: Int, levelMb: Int) = app.audioLabController.setBandLevel(bandIndex, levelMb)
    fun setBassBoost(strength: Int) = app.audioLabController.setBassBoost(strength)
    fun setVirtualizer(strength: Int) = app.audioLabController.setVirtualizer(strength)
    fun setLoudnessGain(gainMb: Int) = app.audioLabController.setLoudnessGain(gainMb)
    fun refreshDac() = app.dacManager.refresh()

    /** Quick option button inside the Now Playing screen to show/hide lyrics. */
    fun toggleLyricsPanel() {
        if (!_state.value.lyricsEnabled) {
            setLyricsEnabled(true)
            _state.update { it.copy(showLyricsPanel = true) }
            _state.value.currentSong?.let { loadLyricsFor(it) }
            return
        }
        val next = !_state.value.showLyricsPanel
        _state.update { it.copy(showLyricsPanel = next) }
        if (next && _state.value.currentLyrics == null) {
            _state.value.currentSong?.let { loadLyricsFor(it) }
        }
    }

    private fun loadLyricsFor(song: Song) {
        viewModelScope.launch {
            val loaded = app.lyricsRepository.loadLyrics(
                song = song,
                enabled = _state.value.lyricsEnabled,
                allowOnline = _state.value.onlineLyricsEnabled
            )
            if (_state.value.currentSong?.id == song.id) {
                _state.update { it.copy(currentLyrics = loaded) }
            }
        }
    }

    override fun onCleared() {
        controller?.removeListener(playerListener)
        controller?.release()
        controller = null
        super.onCleared()
    }
}
