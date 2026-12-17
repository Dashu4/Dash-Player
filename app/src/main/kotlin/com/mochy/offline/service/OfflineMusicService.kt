package com.mochy.offline.service

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.session.LibraryResult
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaSession
import androidx.media3.session.SessionResult
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.SettableFuture
import com.mochy.offline.MainActivity
import com.mochy.offline.MochyOfflineApp
import com.mochy.offline.data.Song
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.guava.future
import kotlinx.coroutines.launch

/**
 * Pure MediaLibraryService for Android Auto (<uses name="media" />).
 * No CarAppService / template / minCarApiLevel 8 required, so the app icon
 * shows reliably in the Android Auto launcher across Android 6.0+ devices.
 */
@OptIn(UnstableApi::class)
class OfflineMusicService : MediaLibraryService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var player: ExoPlayer
    private var mediaLibrarySession: MediaLibrarySession? = null

    @Volatile
    private var cachedSongs: List<Song> = emptyList()

    override fun onCreate() {
        super.onCreate()

        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()

        val app = application as MochyOfflineApp

        val renderersFactory = object : DefaultRenderersFactory(this) {
            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean
            ): AudioSink = DefaultAudioSink.Builder(context)
                .setEnableFloatOutput(enableFloatOutput)
                .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                .setAudioProcessors(arrayOf(app.audioLabController.dspProcessor))
                .build()
        }

        player = ExoPlayer.Builder(this, renderersFactory)
            .setAudioAttributes(audioAttributes, true)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .build()

        // Audio-only playback: disable video track rendering even for .mp4 video files
        player.trackSelectionParameters = player.trackSelectionParameters
            .buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, true)
            .build()

        // Attach Audio Lab DSP effects & playback parameter hook directly to ExoPlayer
        app.audioLabController.attachToSession(player.audioSessionId)
        app.audioLabController.onPlaybackParamsChanged = { speed, pitch ->
            serviceScope.launch(Dispatchers.Main.immediate) {
                player.playbackParameters = PlaybackParameters(speed, pitch)
            }
        }
        player.addListener(object : Player.Listener {
            override fun onAudioSessionIdChanged(audioSessionId: Int) {
                app.audioLabController.attachToSession(audioSessionId)
            }
        })

        val sessionActivity = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        mediaLibrarySession = MediaLibrarySession.Builder(this, player, LibraryCallback())
            .setSessionActivity(sessionActivity)
            .build()

        refreshCatalog()
    }

    private fun refreshCatalog() {
        val app = application as MochyOfflineApp
        serviceScope.launch(Dispatchers.IO) {
            val includeMp4 = app.preferences.includeMp4Audio.value
            val local = app.mediaStoreRepository.loadLocalSongs(includeMp4)
            val otgSongs = mutableListOf<Song>()
            for (treeUri in app.preferences.otgTreeUris.value) {
                otgSongs.addAll(app.otgStorageManager.scanOtgFolder(treeUri, includeMp4).second)
            }
            cachedSongs = local + otgSongs
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaLibrarySession? =
        mediaLibrarySession

    override fun onDestroy() {
        mediaLibrarySession?.run {
            (application as MochyOfflineApp).audioLabController.release()
            player.release()
            release()
            mediaLibrarySession = null
        }
        serviceScope.cancel()
        super.onDestroy()
    }

    private inner class LibraryCallback : MediaLibrarySession.Callback {

        override fun onGetLibraryRoot(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            params: LibraryParams?
        ): ListenableFuture<LibraryResult<MediaItem>> {
            val rootItem = MediaItem.Builder()
                .setMediaId(ROOT_ID)
                .setMediaMetadata(
                    MediaMetadata.Builder()
                        .setTitle("Dash Player")
                        .setIsBrowsable(true)
                        .setIsPlayable(false)
                        .setMediaType(MediaMetadata.MEDIA_TYPE_FOLDER_MIXED)
                        .build()
                )
                .build()
            return SettableFuture.create<LibraryResult<MediaItem>>().apply {
                set(LibraryResult.ofItem(rootItem, params))
            }
        }

        override fun onGetChildren(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            parentId: String,
            page: Int,
            pageSize: Int,
            params: LibraryParams?
        ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> =
            serviceScope.future(Dispatchers.IO) {
                if (cachedSongs.isEmpty()) {
                    val app = application as MochyOfflineApp
                    val includeMp4 = app.preferences.includeMp4Audio.value
                    val local = app.mediaStoreRepository.loadLocalSongs(includeMp4)
                    val otgSongs = app.preferences.otgTreeUris.value.flatMap {
                        app.otgStorageManager.scanOtgFolder(it, includeMp4).second
                    }
                    cachedSongs = local + otgSongs
                }

                val children = when {
                    parentId == ROOT_ID -> listOf(
                        browsableFolder(ALL_SONGS_ID, "All Songs", MediaMetadata.MEDIA_TYPE_FOLDER_MIXED),
                        browsableFolder(PLAYLISTS_ID, "Playlists", MediaMetadata.MEDIA_TYPE_FOLDER_PLAYLISTS),
                        browsableFolder(ALBUMS_ID, "Albums", MediaMetadata.MEDIA_TYPE_FOLDER_ALBUMS),
                        browsableFolder(ARTISTS_ID, "Artists", MediaMetadata.MEDIA_TYPE_FOLDER_ARTISTS),
                        browsableFolder(OTG_ID, "OTG Drives", MediaMetadata.MEDIA_TYPE_FOLDER_MIXED)
                    )
                    parentId == ALL_SONGS_ID -> cachedSongs.map { it.toMediaItem() }
                    parentId == PLAYLISTS_ID -> {
                        val app = application as MochyOfflineApp
                        app.preferences.playlists.value.map { playlist ->
                            browsableFolder("$PLAYLIST_PREFIX${playlist.id}", playlist.name, MediaMetadata.MEDIA_TYPE_PLAYLIST)
                        }
                    }
                    parentId.startsWith(PLAYLIST_PREFIX) -> {
                        val app = application as MochyOfflineApp
                        val pid = parentId.removePrefix(PLAYLIST_PREFIX)
                        val playlist = app.preferences.playlists.value.firstOrNull { it.id == pid }
                        val byId = cachedSongs.associateBy { it.id }
                        playlist?.songIds?.mapNotNull { byId[it]?.toMediaItem() } ?: emptyList()
                    }
                    parentId == OTG_ID -> cachedSongs.filter { it.isOtg }.map { it.toMediaItem() }
                    parentId == ALBUMS_ID -> cachedSongs
                        .groupBy { it.album }
                        .keys.sorted()
                        .map { album ->
                            browsableFolder("$ALBUM_PREFIX$album", album, MediaMetadata.MEDIA_TYPE_ALBUM)
                        }
                    parentId == ARTISTS_ID -> cachedSongs
                        .groupBy { it.artist }
                        .keys.sorted()
                        .map { artist ->
                            browsableFolder("$ARTIST_PREFIX$artist", artist, MediaMetadata.MEDIA_TYPE_ARTIST)
                        }
                    parentId.startsWith(ALBUM_PREFIX) -> {
                        val album = parentId.removePrefix(ALBUM_PREFIX)
                        cachedSongs.filter { it.album == album }.map { it.toMediaItem() }
                    }
                    parentId.startsWith(ARTIST_PREFIX) -> {
                        val artist = parentId.removePrefix(ARTIST_PREFIX)
                        cachedSongs.filter { it.artist == artist }.map { it.toMediaItem() }
                    }
                    else -> emptyList()
                }

                val safePageSize = if (pageSize <= 0) children.size.coerceAtLeast(1) else pageSize
                val from = (page * safePageSize).coerceAtMost(children.size)
                val to = (from + safePageSize).coerceAtMost(children.size)
                LibraryResult.ofItemList(ImmutableList.copyOf(children.subList(from, to)), params)
            }

        override fun onGetItem(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            mediaId: String
        ): ListenableFuture<LibraryResult<MediaItem>> =
            serviceScope.future(Dispatchers.IO) {
                val item = cachedSongs.firstOrNull { it.id == mediaId }?.toMediaItem()
                if (item != null) {
                    LibraryResult.ofItem(item, null)
                } else {
                    LibraryResult.ofError(SessionResult.RESULT_ERROR_BAD_VALUE)
                }
            }

        override fun onSearch(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            query: String,
            params: LibraryParams?
        ): ListenableFuture<LibraryResult<Void>> {
            val q = query.trim().lowercase()
            val count = cachedSongs.count {
                it.title.lowercase().contains(q) ||
                    it.artist.lowercase().contains(q) ||
                    it.album.lowercase().contains(q)
            }
            session.notifySearchResultChanged(browser, query, count, params)
            return SettableFuture.create<LibraryResult<Void>>().apply {
                set(LibraryResult.ofVoid(params))
            }
        }

        override fun onGetSearchResult(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            query: String,
            page: Int,
            pageSize: Int,
            params: LibraryParams?
        ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> =
            serviceScope.future(Dispatchers.IO) {
                val q = query.trim().lowercase()
                val matches = cachedSongs.filter {
                    it.title.lowercase().contains(q) ||
                        it.artist.lowercase().contains(q) ||
                        it.album.lowercase().contains(q)
                }.map { it.toMediaItem() }
                LibraryResult.ofItemList(ImmutableList.copyOf(matches), params)
            }

        override fun onAddMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: MutableList<MediaItem>
        ): ListenableFuture<MutableList<MediaItem>> =
            serviceScope.future(Dispatchers.IO) {
                mediaItems.map { item ->
                    if (item.localConfiguration != null) {
                        item
                    } else {
                        cachedSongs.firstOrNull { it.id == item.mediaId }?.toMediaItem() ?: item
                    }
                }.toMutableList()
            }

        override fun onSetMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: MutableList<MediaItem>,
            startIndex: Int,
            startPositionMs: Long
        ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> =
            serviceScope.future(Dispatchers.IO) {
                val resolved = mediaItems.map { item ->
                    if (item.localConfiguration != null) item
                    else cachedSongs.firstOrNull { it.id == item.mediaId }?.toMediaItem() ?: item
                }
                MediaSession.MediaItemsWithStartPosition(resolved, startIndex, startPositionMs)
            }
    }

    private fun browsableFolder(id: String, title: String, mediaType: Int): MediaItem =
        MediaItem.Builder()
            .setMediaId(id)
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(title)
                    .setIsBrowsable(true)
                    .setIsPlayable(false)
                    .setMediaType(mediaType)
                    .build()
            )
            .build()

    companion object {
        const val ROOT_ID = "mochy_root"
        const val ALL_SONGS_ID = "mochy_all_songs"
        const val PLAYLISTS_ID = "dash_playlists"
        const val ALBUMS_ID = "mochy_albums"
        const val ARTISTS_ID = "mochy_artists"
        const val OTG_ID = "mochy_otg"
        private const val PLAYLIST_PREFIX = "playlist:"
        private const val ALBUM_PREFIX = "album:"
        private const val ARTIST_PREFIX = "artist:"

        fun Song.toMediaItem(): MediaItem =
            MediaItem.Builder()
                .setMediaId(id)
                .setUri(uri)
                .setMediaMetadata(
                    MediaMetadata.Builder()
                        .setTitle(title)
                        .setArtist(artist)
                        .setAlbumTitle(album)
                        .setArtworkUri(artworkUri)
                        .setIsBrowsable(false)
                        .setIsPlayable(true)
                        .setMediaType(MediaMetadata.MEDIA_TYPE_MUSIC)
                        .build()
                )
                .build()
    }
}
