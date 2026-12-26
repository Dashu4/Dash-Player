package com.dash.music.data

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class MediaStoreRepository(private val context: Context) {

    suspend fun loadLocalSongs(includeMp4: Boolean = false): List<Song> = withContext(Dispatchers.IO) {
        val songs = ArrayList<Song>(256)
        songs.addAll(queryAudioCollection())
        if (includeMp4) {
            songs.addAll(queryMp4VideoAudioOnly())
        }
        songs.sortBy { it.title.lowercase() }
        songs
    }

    private fun queryAudioCollection(): List<Song> {
        val songs = ArrayList<Song>(256)
        val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        } else {
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        }

        val projection = buildList {
            add(MediaStore.Audio.Media._ID)
            add(MediaStore.Audio.Media.TITLE)
            add(MediaStore.Audio.Media.ARTIST)
            add(MediaStore.Audio.Media.ALBUM)
            add(MediaStore.Audio.Media.ALBUM_ID)
            add(MediaStore.Audio.Media.DURATION)
            add(MediaStore.Audio.Media.DISPLAY_NAME)
            add(MediaStore.Audio.Media.MIME_TYPE)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                add(MediaStore.Audio.Media.BITRATE)
            }
            @Suppress("DEPRECATION")
            add(MediaStore.Audio.Media.DATA)
        }.toTypedArray()

        val selection = "${MediaStore.Audio.Media.IS_MUSIC} != 0 AND ${MediaStore.Audio.Media.DURATION} > 1000"
        val sortOrder = "${MediaStore.Audio.Media.TITLE} COLLATE NOCASE ASC"

        try {
            context.contentResolver.query(collection, projection, selection, null, sortOrder)?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                val titleCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
                val artistCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
                val albumCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
                val albumIdCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)
                val durationCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
                val nameCol = cursor.getColumnIndex(MediaStore.Audio.Media.DISPLAY_NAME)
                val mimeCol = cursor.getColumnIndex(MediaStore.Audio.Media.MIME_TYPE)
                val bitrateCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    cursor.getColumnIndex(MediaStore.Audio.Media.BITRATE)
                } else -1
                @Suppress("DEPRECATION")
                val dataCol = cursor.getColumnIndex(MediaStore.Audio.Media.DATA)

                while (cursor.moveToNext()) {
                    val mediaId = cursor.getLong(idCol)
                    val title = cursor.getString(titleCol)?.takeIf { it.isNotBlank() } ?: "Unknown Track"
                    val rawArtist = cursor.getString(artistCol)
                    val artist = if (rawArtist.isNullOrBlank() || rawArtist == "<unknown>") "Unknown Artist" else rawArtist
                    val rawAlbum = cursor.getString(albumCol)
                    val album = if (rawAlbum.isNullOrBlank() || rawAlbum == "<unknown>") "Unknown Album" else rawAlbum
                    val albumId = cursor.getLong(albumIdCol)
                    val duration = cursor.getLong(durationCol)
                    val displayName = if (nameCol >= 0) cursor.getString(nameCol) else null
                    val mimeType = if (mimeCol >= 0) cursor.getString(mimeCol) else null
                    val bitrateBps = if (bitrateCol >= 0) cursor.getInt(bitrateCol) else 0
                    val filePath = if (dataCol >= 0) cursor.getString(dataCol) else null

                    val ext = resolveFileType(displayName ?: filePath, mimeType)

                    val contentUri = ContentUris.withAppendedId(
                        MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                        mediaId
                    )
                    val artUri = if (albumId > 0) {
                        ContentUris.withAppendedId(ALBUM_ART_URI, albumId)
                    } else null

                    songs.add(
                        Song(
                            id = "local:$mediaId",
                            title = title,
                            artist = artist,
                            album = album,
                            albumId = albumId,
                            durationMs = duration,
                            uri = contentUri,
                            artworkUri = artUri,
                            filePath = filePath,
                            isOtg = false,
                            fileType = ext,
                            bitrateKbps = if (bitrateBps > 0) bitrateBps / 1000 else 0
                        )
                    )
                }
            }
        } catch (_: SecurityException) {
            return emptyList()
        } catch (_: Exception) {
            return emptyList()
        }
        return songs
    }

    /** Queries `.mp4` video files so Dash Player can play ONLY their audio stream. */
    private fun queryMp4VideoAudioOnly(): List<Song> {
        val songs = ArrayList<Song>()
        val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        } else {
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        }

        val projection = buildList {
            add(MediaStore.Video.Media._ID)
            add(MediaStore.Video.Media.TITLE)
            add(MediaStore.Video.Media.ARTIST)
            add(MediaStore.Video.Media.ALBUM)
            add(MediaStore.Video.Media.DURATION)
            add(MediaStore.Video.Media.DISPLAY_NAME)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                add(MediaStore.Video.Media.BITRATE)
            }
            @Suppress("DEPRECATION")
            add(MediaStore.Video.Media.DATA)
        }.toTypedArray()

        val selection = "${MediaStore.Video.Media.MIME_TYPE} = ? AND ${MediaStore.Video.Media.DURATION} > 1000"
        val selectionArgs = arrayOf("video/mp4")

        try {
            context.contentResolver.query(collection, projection, selection, selectionArgs, null)?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
                val titleCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.TITLE)
                val artistCol = cursor.getColumnIndex(MediaStore.Video.Media.ARTIST)
                val albumCol = cursor.getColumnIndex(MediaStore.Video.Media.ALBUM)
                val durationCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DURATION)
                val nameCol = cursor.getColumnIndex(MediaStore.Video.Media.DISPLAY_NAME)
                val bitrateCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    cursor.getColumnIndex(MediaStore.Video.Media.BITRATE)
                } else -1
                @Suppress("DEPRECATION")
                val dataCol = cursor.getColumnIndex(MediaStore.Video.Media.DATA)

                while (cursor.moveToNext()) {
                    val mediaId = cursor.getLong(idCol)
                    val displayName = if (nameCol >= 0) cursor.getString(nameCol) else null
                    val title = cursor.getString(titleCol)?.takeIf { it.isNotBlank() }
                        ?: displayName?.substringBeforeLast('.')
                        ?: "MP4 Audio"
                    val rawArtist = if (artistCol >= 0) cursor.getString(artistCol) else null
                    val artist = if (rawArtist.isNullOrBlank() || rawArtist == "<unknown>") "MP4 Audio" else rawArtist
                    val rawAlbum = if (albumCol >= 0) cursor.getString(albumCol) else null
                    val album = if (rawAlbum.isNullOrBlank() || rawAlbum == "<unknown>") "MP4 Videos (Audio)" else rawAlbum
                    val duration = cursor.getLong(durationCol)
                    val bitrateBps = if (bitrateCol >= 0) cursor.getInt(bitrateCol) else 0
                    val filePath = if (dataCol >= 0) cursor.getString(dataCol) else null

                    val contentUri = ContentUris.withAppendedId(
                        MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                        mediaId
                    )

                    songs.add(
                        Song(
                            id = "mp4:$mediaId",
                            title = title,
                            artist = artist,
                            album = album,
                            albumId = 0L,
                            durationMs = duration,
                            uri = contentUri,
                            artworkUri = null,
                            filePath = filePath,
                            isOtg = false,
                            fileType = "MP4",
                            bitrateKbps = if (bitrateBps > 0) bitrateBps / 1000 else 0
                        )
                    )
                }
            }
        } catch (_: Exception) {
            return emptyList()
        }
        return songs
    }

    private fun resolveFileType(nameOrPath: String?, mimeType: String?): String {
        val ext = nameOrPath?.substringAfterLast('.', "")?.uppercase()?.takeIf { it.length in 2..5 }
        if (!ext.isNullOrBlank()) return ext
        return when {
            mimeType == null -> "AUDIO"
            mimeType.contains("flac", true) -> "FLAC"
            mimeType.contains("mpeg", true) -> "MP3"
            mimeType.contains("mp4", true) -> "M4A"
            mimeType.contains("ogg", true) -> "OGG"
            mimeType.contains("opus", true) -> "OPUS"
            mimeType.contains("wav", true) -> "WAV"
            else -> mimeType.substringAfter('/').uppercase().take(5)
        }
    }

    companion object {
        private val ALBUM_ART_URI: Uri = Uri.parse("content://media/external/audio/albumart")
    }
}
