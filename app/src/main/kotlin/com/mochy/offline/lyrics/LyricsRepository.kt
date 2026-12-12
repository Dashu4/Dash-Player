package com.mochy.offline.lyrics

import android.content.Context
import com.mochy.offline.data.LyricsData
import com.mochy.offline.data.Song
import com.mochy.offline.otg.OtgStorageManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Hybrid lyrics loader:
 * 1. Local sidecar `.lrc` file next to the song
 * 2. OTG sidecar `.lrc` file inside the picked SAF folder
 * 3. Disk cache of previously fetched online lyrics (`cacheDir/lyrics`)
 * 4. Optional internet fetch from LRCLIB (free, no API key) when `allowOnline == true`
 */
class LyricsRepository(
    context: Context,
    private val otgStorageManager: OtgStorageManager
) {
    private val diskCacheDir = File(context.cacheDir, "lyrics").apply { mkdirs() }
    private val memCache = object : LinkedHashMap<String, LyricsData?>(32, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, LyricsData?>?): Boolean =
            size > 32
    }

    suspend fun loadLyrics(
        song: Song,
        enabled: Boolean,
        allowOnline: Boolean
    ): LyricsData? {
        if (!enabled) return null
        val cacheKey = "${song.id}:$allowOnline"
        synchronized(memCache) {
            if (memCache.containsKey(cacheKey)) return memCache[cacheKey]
        }

        val result = withContext(Dispatchers.IO) {
            // 1. Local sidecar .lrc file
            if (!song.isOtg && !song.filePath.isNullOrBlank()) {
                val audioFile = File(song.filePath)
                val lrcFile = File(audioFile.parentFile, audioFile.nameWithoutExtension + ".lrc")
                if (lrcFile.exists() && lrcFile.canRead()) {
                    val raw = runCatching { lrcFile.readText(Charsets.UTF_8) }.getOrNull()
                    if (!raw.isNullOrBlank()) {
                        LyricsParser.parse(raw, "Local .lrc")?.let { return@withContext it }
                    }
                }
            }

            // 2. OTG sidecar .lrc file inside picked SAF folder
            if (song.isOtg && !song.otgTreeUri.isNullOrBlank()) {
                val raw = otgStorageManager.readSidecarLyrics(song.otgTreeUri, song.filePath)
                if (!raw.isNullOrBlank()) {
                    LyricsParser.parse(raw, "OTG .lrc")?.let { return@withContext it }
                }
            }

            // 3. Previously fetched disk cache
            val diskFile = File(diskCacheDir, "${cacheKeyForTrack(song)}.lrc")
            if (diskFile.exists()) {
                val cached = runCatching { diskFile.readText(Charsets.UTF_8) }.getOrNull()
                if (!cached.isNullOrBlank()) {
                    LyricsParser.parse(cached, "Cached Lyrics")?.let { return@withContext it }
                }
            }

            // 4. Optional online fetch from LRCLIB
            if (allowOnline) {
                val fetched = fetchFromLrcLib(song)
                if (!fetched.isNullOrBlank()) {
                    runCatching { diskFile.writeText(fetched, Charsets.UTF_8) }
                    LyricsParser.parse(fetched, "Online (LRCLIB)")?.let { return@withContext it }
                }
            }

            null
        }

        synchronized(memCache) {
            memCache[cacheKey] = result
        }
        return result
    }

    private fun fetchFromLrcLib(song: Song): String? {
        if (song.title.isBlank() || song.title == "Unknown Track") return null
        val artist = if (song.artist.startsWith("Unknown") || song.artist == "USB OTG") "" else song.artist
        val album = if (song.album.startsWith("Unknown")) "" else song.album
        val durationSec = (song.durationMs / 1000L).takeIf { it > 0 }

        val query = buildString {
            append("track_name=").append(URLEncoder.encode(song.title, "UTF-8"))
            if (artist.isNotEmpty()) {
                append("&artist_name=").append(URLEncoder.encode(artist, "UTF-8"))
            }
            if (album.isNotEmpty()) {
                append("&album_name=").append(URLEncoder.encode(album, "UTF-8"))
            }
            if (durationSec != null) {
                append("&duration=").append(durationSec)
            }
        }

        var conn: HttpURLConnection? = null
        return try {
            conn = (URL("https://lrclib.net/api/get?$query").openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 6000
                readTimeout = 6000
                setRequestProperty("User-Agent", "DashPlayer/1.0 (Android)")
            }
            if (conn.responseCode != HttpURLConnection.HTTP_OK) return null
            val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            val json = JSONObject(body)
            json.optString("syncedLyrics").takeIf { it.isNotBlank() && it != "null" }
                ?: json.optString("plainLyrics").takeIf { it.isNotBlank() && it != "null" }
        } catch (_: Exception) {
            null
        } finally {
            conn?.disconnect()
        }
    }

    private fun cacheKeyForTrack(song: Song): String {
        val raw = "${song.artist.lowercase()}_${song.title.lowercase()}"
        return raw.replace(Regex("[^a-z0-9]+"), "_").trim('_').take(80).ifEmpty { song.id.hashCode().toString() }
    }

    fun clearCache() {
        synchronized(memCache) {
            memCache.clear()
        }
        runCatching { diskCacheDir.listFiles()?.forEach { it.delete() } }
    }
}
