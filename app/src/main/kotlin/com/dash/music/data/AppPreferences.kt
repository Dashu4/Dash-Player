package com.dash.music.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

class AppPreferences(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _lyricsEnabled = MutableStateFlow(prefs.getBoolean(KEY_LYRICS_ENABLED, true))
    val lyricsEnabled: StateFlow<Boolean> = _lyricsEnabled.asStateFlow()

    private val _onlineLyricsEnabled = MutableStateFlow(prefs.getBoolean(KEY_ONLINE_LYRICS, true))
    val onlineLyricsEnabled: StateFlow<Boolean> = _onlineLyricsEnabled.asStateFlow()

    private val _audioLabEnabled = MutableStateFlow(prefs.getBoolean(KEY_AUDIO_LAB_ENABLED, false))
    val audioLabEnabled: StateFlow<Boolean> = _audioLabEnabled.asStateFlow()

    private val _bassBoost = MutableStateFlow(prefs.getInt(KEY_BASS_BOOST, 0))
    val bassBoost: StateFlow<Int> = _bassBoost.asStateFlow()

    private val _virtualizer = MutableStateFlow(prefs.getInt(KEY_VIRTUALIZER, 0))
    val virtualizer: StateFlow<Int> = _virtualizer.asStateFlow()

    private val _loudnessMb = MutableStateFlow(prefs.getInt(KEY_LOUDNESS_MB, 0))
    val loudnessMb: StateFlow<Int> = _loudnessMb.asStateFlow()

    private val _eqPreset = MutableStateFlow(prefs.getString(KEY_EQ_PRESET, "Flat") ?: "Flat")
    val eqPreset: StateFlow<String> = _eqPreset.asStateFlow()

    fun hasSavedDolbyAtmos(): Boolean = prefs.contains(KEY_DOLBY_ATMOS)
    fun getDolbyAtmos(defaultVal: Boolean): Boolean = prefs.getBoolean(KEY_DOLBY_ATMOS, defaultVal)
    fun setDolbyAtmos(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_DOLBY_ATMOS, enabled).apply()
    }

    fun getSurroundWidth(): Float = prefs.getFloat(KEY_SURROUND_WIDTH, 0.70f)
    fun setSurroundWidth(width: Float) {
        prefs.edit().putFloat(KEY_SURROUND_WIDTH, width.coerceIn(0f, 1f)).apply()
    }

    fun getMegaBassEnabled(): Boolean = prefs.getBoolean(KEY_MEGA_BASS_ENABLED, false)
    fun setMegaBassEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_MEGA_BASS_ENABLED, enabled).apply()
    }

    fun getMegaBassMode(): String = prefs.getString(KEY_MEGA_BASS_MODE, "Deep") ?: "Deep"
    fun setMegaBassMode(mode: String) {
        prefs.edit().putString(KEY_MEGA_BASS_MODE, mode).apply()
    }

    fun getMegaBassLevel(): Int = prefs.getInt(KEY_MEGA_BASS_LEVEL, 50)
    fun setMegaBassLevel(level: Int) {
        prefs.edit().putInt(KEY_MEGA_BASS_LEVEL, level.coerceIn(0, 100)).apply()
    }

    fun getCleanSubRumble(): Boolean = prefs.getBoolean(KEY_CLEAN_SUB_RUMBLE, true)
    fun setCleanSubRumble(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_CLEAN_SUB_RUMBLE, enabled).apply()
    }

    fun getPreampDb(): Float = prefs.getFloat(KEY_PREAMP_DB, 0f)
    fun setPreampDb(db: Float) {
        prefs.edit().putFloat(KEY_PREAMP_DB, db.coerceIn(-12f, 6f)).apply()
    }

    fun getCarModeEnabled(): Boolean = prefs.getBoolean(KEY_CAR_MODE, false)
    fun setCarModeEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_CAR_MODE, enabled).apply()
    }

    fun getCrossfeedEnabled(): Boolean = prefs.getBoolean(KEY_CROSSFEED, false)
    fun setCrossfeedEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_CROSSFEED, enabled).apply()
    }

    fun getLastSongId(): String? = prefs.getString(KEY_LAST_SONG_ID, null)
    fun getLastPositionMs(): Long = prefs.getLong(KEY_LAST_POSITION_MS, 0L)
    fun savePlaybackState(songId: String, positionMs: Long) {
        prefs.edit()
            .putString(KEY_LAST_SONG_ID, songId)
            .putLong(KEY_LAST_POSITION_MS, positionMs.coerceAtLeast(0L))
            .apply()
    }

    private val _otgTreeUris = MutableStateFlow(prefs.getStringSet(KEY_OTG_URIS, emptySet())?.toSet() ?: emptySet())
    val otgTreeUris: StateFlow<Set<String>> = _otgTreeUris.asStateFlow()

    private val _scanAllMusic = MutableStateFlow(prefs.getBoolean(KEY_SCAN_ALL_MUSIC, true))
    val scanAllMusic: StateFlow<Boolean> = _scanAllMusic.asStateFlow()

    private val _includeMp4Audio = MutableStateFlow(prefs.getBoolean(KEY_INCLUDE_MP4_AUDIO, false))
    val includeMp4Audio: StateFlow<Boolean> = _includeMp4Audio.asStateFlow()

    private val _customMusicFolders = MutableStateFlow(prefs.getStringSet(KEY_CUSTOM_FOLDERS, emptySet())?.toSet() ?: emptySet())
    val customMusicFolders: StateFlow<Set<String>> = _customMusicFolders.asStateFlow()

    private val _githubToken = MutableStateFlow(prefs.getString(KEY_GITHUB_TOKEN, "") ?: "")
    val githubToken: StateFlow<String> = _githubToken.asStateFlow()

    fun setScanAllMusic(all: Boolean) {
        prefs.edit().putBoolean(KEY_SCAN_ALL_MUSIC, all).apply()
        _scanAllMusic.value = all
    }

    fun setIncludeMp4Audio(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_INCLUDE_MP4_AUDIO, enabled).apply()
        _includeMp4Audio.value = enabled
    }

    fun addCustomMusicFolder(uriString: String) {
        val updated = (_customMusicFolders.value + uriString)
        prefs.edit().putStringSet(KEY_CUSTOM_FOLDERS, updated).apply()
        _customMusicFolders.value = updated
    }

    fun removeCustomMusicFolder(uriString: String) {
        val updated = (_customMusicFolders.value - uriString)
        prefs.edit().putStringSet(KEY_CUSTOM_FOLDERS, updated).apply()
        _customMusicFolders.value = updated
    }

    fun setGithubToken(token: String) {
        prefs.edit().putString(KEY_GITHUB_TOKEN, token.trim()).apply()
        _githubToken.value = token.trim()
    }

    private val _playlists = MutableStateFlow(loadPlaylistsFromPrefs())
    val playlists: StateFlow<List<Playlist>> = _playlists.asStateFlow()

    private fun loadPlaylistsFromPrefs(): List<Playlist> {
        val raw = prefs.getString(KEY_PLAYLISTS, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val idsArr = obj.optJSONArray("songIds") ?: JSONArray()
                    val ids = buildList {
                        for (j in 0 until idsArr.length()) {
                            add(idsArr.getString(j))
                        }
                    }
                    add(
                        Playlist(
                            id = obj.getString("id"),
                            name = obj.getString("name"),
                            songIds = ids
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun savePlaylistsToPrefs(list: List<Playlist>) {
        val arr = JSONArray()
        for (p in list) {
            val obj = JSONObject()
            obj.put("id", p.id)
            obj.put("name", p.name)
            val ids = JSONArray()
            p.songIds.forEach { ids.put(it) }
            obj.put("songIds", ids)
            arr.put(obj)
        }
        prefs.edit().putString(KEY_PLAYLISTS, arr.toString()).apply()
        _playlists.value = list
    }

    fun createPlaylist(name: String): Playlist {
        val clean = name.trim().ifEmpty { "My Playlist" }
        val newPlaylist = Playlist(
            id = UUID.randomUUID().toString(),
            name = clean,
            songIds = emptyList()
        )
        savePlaylistsToPrefs(_playlists.value + newPlaylist)
        return newPlaylist
    }

    fun deletePlaylist(playlistId: String) {
        savePlaylistsToPrefs(_playlists.value.filterNot { it.id == playlistId })
    }

    fun addSongToPlaylist(playlistId: String, songId: String) {
        val updated = _playlists.value.map { p ->
            if (p.id == playlistId && songId !in p.songIds) {
                p.copy(songIds = p.songIds + songId)
            } else p
        }
        savePlaylistsToPrefs(updated)
    }

    fun removeSongFromPlaylist(playlistId: String, songId: String) {
        val updated = _playlists.value.map { p ->
            if (p.id == playlistId) {
                p.copy(songIds = p.songIds.filterNot { it == songId })
            } else p
        }
        savePlaylistsToPrefs(updated)
    }

    fun setLyricsEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_LYRICS_ENABLED, enabled).apply()
        _lyricsEnabled.value = enabled
    }

    fun setOnlineLyricsEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_ONLINE_LYRICS, enabled).apply()
        _onlineLyricsEnabled.value = enabled
    }

    fun setAudioLabEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AUDIO_LAB_ENABLED, enabled).apply()
        _audioLabEnabled.value = enabled
    }

    fun setBassBoost(strength: Int) {
        val clamped = strength.coerceIn(0, 1000)
        prefs.edit().putInt(KEY_BASS_BOOST, clamped).apply()
        _bassBoost.value = clamped
    }

    fun setVirtualizer(strength: Int) {
        val clamped = strength.coerceIn(0, 1000)
        prefs.edit().putInt(KEY_VIRTUALIZER, clamped).apply()
        _virtualizer.value = clamped
    }

    fun setLoudnessMb(gainMb: Int) {
        val clamped = gainMb.coerceIn(0, 1500)
        prefs.edit().putInt(KEY_LOUDNESS_MB, clamped).apply()
        _loudnessMb.value = clamped
    }

    fun setEqPreset(presetName: String) {
        prefs.edit().putString(KEY_EQ_PRESET, presetName).apply()
        _eqPreset.value = presetName
    }

    fun getBandLevel(bandIndex: Int): Int =
        prefs.getInt("${KEY_EQ_BAND_PREFIX}$bandIndex", 0)

    fun setBandLevel(bandIndex: Int, levelMb: Int) {
        prefs.edit().putInt("${KEY_EQ_BAND_PREFIX}$bandIndex", levelMb).apply()
    }

    fun addOtgTreeUri(uriString: String) {
        val updated = (_otgTreeUris.value + uriString)
        prefs.edit().putStringSet(KEY_OTG_URIS, updated).apply()
        _otgTreeUris.value = updated
    }

    fun removeOtgTreeUri(uriString: String) {
        val updated = (_otgTreeUris.value - uriString)
        prefs.edit().putStringSet(KEY_OTG_URIS, updated).apply()
        _otgTreeUris.value = updated
    }

    companion object {
        private const val PREFS_NAME = "dash_player_prefs"
        private const val KEY_LYRICS_ENABLED = "lyrics_enabled"
        private const val KEY_ONLINE_LYRICS = "online_lyrics_enabled"
        private const val KEY_AUDIO_LAB_ENABLED = "audio_lab_enabled"
        private const val KEY_BASS_BOOST = "bass_boost"
        private const val KEY_VIRTUALIZER = "virtualizer"
        private const val KEY_LOUDNESS_MB = "loudness_mb"
        private const val KEY_EQ_PRESET = "eq_preset"
        private const val KEY_EQ_BAND_PREFIX = "eq_band_"
        private const val KEY_DOLBY_ATMOS = "dolby_atmos_enabled"
        private const val KEY_SURROUND_WIDTH = "surround_width"
        private const val KEY_MEGA_BASS_ENABLED = "mega_bass_enabled"
        private const val KEY_MEGA_BASS_MODE = "mega_bass_mode"
        private const val KEY_MEGA_BASS_LEVEL = "mega_bass_level"
        private const val KEY_CLEAN_SUB_RUMBLE = "clean_sub_rumble"
        private const val KEY_PREAMP_DB = "preamp_db"
        private const val KEY_CAR_MODE = "car_mode_enabled"
        private const val KEY_CROSSFEED = "bs2b_crossfeed_enabled"
        private const val KEY_LAST_SONG_ID = "last_song_id"
        private const val KEY_LAST_POSITION_MS = "last_position_ms"
        private const val KEY_OTG_URIS = "otg_tree_uris"
        private const val KEY_SCAN_ALL_MUSIC = "scan_all_music"
        private const val KEY_INCLUDE_MP4_AUDIO = "include_mp4_audio"
        private const val KEY_CUSTOM_FOLDERS = "custom_music_folders"
        private const val KEY_GITHUB_TOKEN = "github_token"
        private const val KEY_PLAYLISTS = "playlists_json"
    }
}
