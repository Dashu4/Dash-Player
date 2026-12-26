package com.dash.music.otg

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Environment
import android.os.storage.StorageManager
import androidx.documentfile.provider.DocumentFile
import com.dash.music.data.OtgFolder
import com.dash.music.data.Song
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

class OtgStorageManager(private val context: Context) {

    fun getFolderDisplayName(treeUri: Uri): String {
        val doc = DocumentFile.fromTreeUri(context, treeUri)
        return doc?.name?.takeIf { it.isNotBlank() }
            ?: treeUri.lastPathSegment?.substringAfterLast(':')?.substringAfterLast('/')
            ?: "USB / OTG Drive"
    }

    /** Detects mounted removable storage volumes (SD cards / USB OTG drives) on API 23+. */
    fun detectRemovableVolumes(): List<String> {
        val paths = mutableListOf<String>()
        try {
            val sm = context.getSystemService(Context.STORAGE_SERVICE) as? StorageManager
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.N && sm != null) {
                for (vol in sm.storageVolumes) {
                    if (vol.isRemovable && vol.state == Environment.MEDIA_MOUNTED) {
                        val desc = vol.getDescription(context) ?: "Removable Drive"
                        paths.add(desc)
                    }
                }
            } else {
                // Android 6.0 (API 23) fallback using external files dirs
                val dirs = context.getExternalFilesDirs(null)
                for (i in 1 until dirs.size) {
                    val dir = dirs[i] ?: continue
                    if (Environment.getExternalStorageState(dir) == Environment.MEDIA_MOUNTED) {
                        paths.add("External Drive ${i}")
                    }
                }
            }
        } catch (_: Exception) {
        }
        return paths
    }

    /** Recursively scans a user-picked SAF OTG/USB folder for audio files. */
    suspend fun scanOtgFolder(treeUriString: String, includeMp4: Boolean = false): Pair<OtgFolder, List<Song>> = withContext(Dispatchers.IO) {
        val treeUri = Uri.parse(treeUriString)
        val root = DocumentFile.fromTreeUri(context, treeUri)
        val displayName = getFolderDisplayName(treeUri)
        if (root == null || !root.exists()) {
            return@withContext OtgFolder(treeUriString, displayName, 0) to emptyList()
        }

        val audioFiles = ArrayList<DocumentFile>()
        collectAudioFiles(root, audioFiles, depth = 0, maxDepth = 5, includeMp4 = includeMp4)

        val retriever = MediaMetadataRetriever()
        val songs = ArrayList<Song>(audioFiles.size)

        try {
            for (file in audioFiles) {
                val fileUri = file.uri
                val fallbackTitle = file.name?.substringBeforeLast('.') ?: "Unknown Track"
                var title = fallbackTitle
                var artist = "USB OTG"
                var album = displayName
                var durationMs = 0L
                var bitrateKbps = 0
                val fileType = file.name?.substringAfterLast('.', "")?.uppercase()?.takeIf { it.length in 2..5 } ?: "AUDIO"

                try {
                    retriever.setDataSource(context, fileUri)
                    retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)
                        ?.takeIf { it.isNotBlank() }?.let { title = it }
                    retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)
                        ?.takeIf { it.isNotBlank() }?.let { artist = it }
                    retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM)
                        ?.takeIf { it.isNotBlank() }?.let { album = it }
                    retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                        ?.toLongOrNull()?.let { durationMs = it }
                    retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITRATE)
                        ?.toIntOrNull()?.let { if (it > 0) bitrateKbps = it / 1000 }
                } catch (_: Exception) {
                    // Fallback to filename when a codec/header isn't supported by MediaMetadataRetriever
                }

                val stableId = "otg:${fileUri.toString().hashCode()}:${file.name}"
                songs.add(
                    Song(
                        id = stableId,
                        title = title,
                        artist = artist,
                        album = album,
                        albumId = 0L,
                        durationMs = durationMs,
                        uri = fileUri,
                        artworkUri = null,
                        filePath = file.name,
                        isOtg = true,
                        otgTreeUri = treeUriString,
                        fileType = fileType,
                        bitrateKbps = bitrateKbps
                    )
                )
            }
        } finally {
            try {
                retriever.release()
            } catch (_: Exception) {
            }
        }

        songs.sortBy { it.title.lowercase() }
        OtgFolder(treeUriString, displayName, songs.size) to songs
    }

    /** Looks for a matching sidecar .lrc file next to the audio file inside an OTG SAF folder. */
    suspend fun readSidecarLyrics(treeUriString: String, audioFileName: String?): String? =
        withContext(Dispatchers.IO) {
            if (audioFileName.isNullOrBlank()) return@withContext null
            val lrcName = audioFileName.substringBeforeLast('.') + ".lrc"
            val root = DocumentFile.fromTreeUri(context, Uri.parse(treeUriString)) ?: return@withContext null
            findFileByName(root, lrcName, depth = 0, maxDepth = 5)?.let { doc ->
                try {
                    context.contentResolver.openInputStream(doc.uri)?.bufferedReader()?.use { it.readText() }
                } catch (_: Exception) {
                    null
                }
            }
        }

    private fun collectAudioFiles(
        dir: DocumentFile,
        out: MutableList<DocumentFile>,
        depth: Int,
        maxDepth: Int,
        includeMp4: Boolean
    ) {
        if (depth > maxDepth) return
        val children = try {
            dir.listFiles()
        } catch (_: Exception) {
            return
        }
        for (child in children) {
            val name = child.name ?: continue
            if (name.startsWith(".")) continue
            if (child.isDirectory) {
                collectAudioFiles(child, out, depth + 1, maxDepth, includeMp4)
            } else if (child.isFile && isSupportedAudio(name, includeMp4)) {
                out.add(child)
            }
        }
    }

    private fun findFileByName(
        dir: DocumentFile,
        targetName: String,
        depth: Int,
        maxDepth: Int
    ): DocumentFile? {
        if (depth > maxDepth) return null
        val children = try {
            dir.listFiles()
        } catch (_: Exception) {
            return null
        }
        for (child in children) {
            val name = child.name ?: continue
            if (child.isFile && name.equals(targetName, ignoreCase = true)) {
                return child
            }
            if (child.isDirectory && !name.startsWith(".")) {
                findFileByName(child, targetName, depth + 1, maxDepth)?.let { return it }
            }
        }
        return null
    }

    private fun isSupportedAudio(fileName: String, includeMp4: Boolean): Boolean {
        val ext = File(fileName).extension.lowercase()
        if (ext == "mp4") return includeMp4
        return ext in SUPPORTED_EXTENSIONS
    }

    companion object {
        private val SUPPORTED_EXTENSIONS = setOf(
            "mp3", "flac", "m4a", "aac", "ogg", "opus", "wav", "wma", "alac", "aiff", "aif"
        )
    }
}
