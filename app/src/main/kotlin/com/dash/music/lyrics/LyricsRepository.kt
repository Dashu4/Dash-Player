package com.dash.music.lyrics

import android.content.Context
import com.dash.music.data.LyricsData
import com.dash.music.data.Song
import com.dash.music.debug.DebugLogger
import com.dash.music.otg.OtgStorageManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Hybrid lyrics loader with smart title/artist cleaning and LRCLIB search fallback:
 * 1. Local sidecar `.lrc` file next to the song
 * 2. OTG / custom folder sidecar `.lrc` file
 * 3. Disk cache of previously fetched online lyrics (`cacheDir/lyrics`)
 * 4. Optional LRCLIB online fetch: tries `/api/get` exact match, then `/api/search` fuzzy match!
 */
class LyricsRepository(
    context: Context,
    private val otgStorageManager: OtgStorageManager
) {
    private val diskCacheDir = File(context.cacheDir, "lyrics").apply { mkdirs() }
    private val memCache = object : LinkedHashMap<String, LyricsData>(32, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, LyricsData>?): Boolean =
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
            memCache[cacheKey]?.let { return it }
        }

        val result = withContext(Dispatchers.IO) {
            // 1. Local sidecar .lrc file
            if (!song.isOtg && !song.filePath.isNullOrBlank()) {
                val audioFile = File(song.filePath)
                val parent = audioFile.parentFile
                if (parent != null) {
                    val base = audioFile.nameWithoutExtension
                    val candidates = listOf(
                        File(parent, "$base.lrc"),
                        File(parent, "$base.LRC")
                    )
                    for (lrcFile in candidates) {
                        if (lrcFile.exists() && lrcFile.canRead()) {
                            val raw = runCatching { lrcFile.readText(Charsets.UTF_8) }.getOrNull()
                            if (!raw.isNullOrBlank()) {
                                LyricsParser.parse(raw, "Local .lrc")?.let { return@withContext it }
                            }
                        }
                    }
                }
            }

            // 2. OTG / SAF sidecar .lrc file inside picked folder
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

            // 4. Optional online fetch from LRCLIB (exact /api/get -> fuzzy /api/search fallback)
            if (allowOnline) {
                val fetched = fetchFromLrcLib(song)
                if (!fetched.isNullOrBlank()) {
                    runCatching { diskFile.writeText(fetched, Charsets.UTF_8) }
                    LyricsParser.parse(fetched, "Online (LRCLIB)")?.let { return@withContext it }
                } else {
                    DebugLogger.log("Lyrics", "No LRCLIB match for '${song.title}' by '${song.artist}'")
                }
            }

            null
        }

        // Only cache non-null hits so toggling lyrics on/off or retrying always works!
        if (result != null) {
            synchronized(memCache) {
                memCache[cacheKey] = result
            }
        }
        return result
    }

    private fun cleanTitle(raw: String): String {
        return raw
            .replace(Regex("""^\s*\d{1,3}[\s.\-_]+"""), "") // strip leading track number "01 - "
            .replace(Regex("""\s*[\[(](official|video|audio|lyrics?|hd|hq|4k|320\s*kbps|feat\.?|ft\.?|remix|remaster(ed)?).*?[])]""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""\s+-\s+(official|remaster|single|radio edit).*""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""\s+"""), " ")
            .trim()
    }

    private fun primaryArtist(raw: String): String {
        if (raw.startsWith("Unknown", ignoreCase = true) || raw == "USB OTG" || raw == "External / OTG") return ""
        return raw
            .split(",", "&", " feat.", " ft.", " x ", " X ", ";", "/")
            .firstOrNull()
            ?.trim()
            .orEmpty()
    }

    private fun fetchFromLrcLib(song: Song): String? {
        if (song.title.isBlank() || song.title == "Unknown Track") return null
        val cleanedTitle = cleanTitle(song.title).ifEmpty { song.title }
        val artist = primaryArtist(song.artist)
        val durationSec = (song.durationMs / 1000L).takeIf { it > 0 }

        // Attempt 1: Exact /api/get
        val getQuery = buildString {
            append("track_name=").append(URLEncoder.encode(cleanedTitle, "UTF-8"))
            if (artist.isNotEmpty()) append("&artist_name=").append(URLEncoder.encode(artist, "UTF-8"))
            if (durationSec != null) append("&duration=").append(durationSec)
        }
        extractLyricsFromObject(httpGet("https://lrclib.net/api/get?$getQuery"))?.let { return it }

        // Attempt 2: Fuzzy /api/search with cleaned title + primary artist
        val searchTerm = if (artist.isNotEmpty()) "$artist $cleanedTitle" else cleanedTitle
        searchLrcLib(searchTerm)?.let { return it }

        // Attempt 3: Title-only fuzzy /api/search if artist tags were noisy
        if (artist.isNotEmpty()) {
            searchLrcLib(cleanedTitle)?.let { return it }
        }

        return null
    }

    private fun searchLrcLib(queryText: String): String? {
        val body = httpGet("https://lrclib.net/api/search?q=${URLEncoder.encode(queryText, "UTF-8")}") ?: return null
        return try {
            val arr = JSONArray(body)
            if (arr.length() == 0) return null
            // Prefer syncedLyrics first, then plainLyrics
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                val synced = obj.optString("syncedLyrics")
                if (synced.isNotBlank() && synced != "null") return synced
            }
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                val plain = obj.optString("plainLyrics")
                if (plain.isNotBlank() && plain != "null") return plain
            }
            null
        } catch (_: Exception) {
            null
        }
    }

    private fun extractLyricsFromObject(body: String?): String? {
        if (body.isNullOrBlank()) return null
        return try {
            val json = JSONObject(body)
            json.optString("syncedLyrics").takeIf { it.isNotBlank() && it != "null" }
                ?: json.optString("plainLyrics").takeIf { it.isNotBlank() && it != "null" }
        } catch (_: Exception) {
            null
        }
    }

    private fun httpGet(urlStr: String): String? {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 7000
                readTimeout = 7000
                setRequestProperty("User-Agent", "DashPlayer/1.2 (Android)")
            }
            if (conn.responseCode != HttpURLConnection.HTTP_OK) return null
            conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } catch (_: Exception) {
            null
        } finally {
            conn?.disconnect()
        }
    }

    private fun cacheKeyForTrack(song: Song): String {
        val raw = "${primaryArtist(song.artist).lowercase()}_${cleanTitle(song.title).lowercase()}"
        return raw.replace(Regex("[^a-z0-9]+"), "_").trim('_').take(80).ifEmpty { song.id.hashCode().toString() }
    }

    fun clearCache() {
        synchronized(memCache) {
            memCache.clear()
        }
        runCatching { diskCacheDir.listFiles()?.forEach { it.delete() } }
    }
}
