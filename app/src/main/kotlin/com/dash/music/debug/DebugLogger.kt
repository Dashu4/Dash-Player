package com.dash.music.debug

import android.content.Context
import android.content.Intent
import android.os.Build
import com.dash.music.BuildConfig
import com.dash.music.DashPlayerApp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Lightweight in-memory debug ring buffer + report builder for Dash Player. */
object DebugLogger {
    private const val MAX_LINES = 80
    private val logs = ArrayDeque<String>(MAX_LINES)
    private val timeFmt = SimpleDateFormat("HH:mm:ss", Locale.US)

    @Synchronized
    fun log(tag: String, message: String) {
        val stamp = timeFmt.format(Date())
        if (logs.size >= MAX_LINES) logs.removeFirst()
        logs.addLast("[$stamp] $tag: $message")
    }

    @Synchronized
    fun getRecentLogs(): String = if (logs.isEmpty()) "(no events recorded yet)" else logs.joinToString("\n")

    fun buildReport(context: Context, localCount: Int, otgCount: Int, playlistCount: Int): String {
        val app = context.applicationContext as DashPlayerApp
        val lab = app.audioLabController.state.value
        val dac = app.dacManager.connectedDac.value

        return buildString {
            appendLine("=== Dash Player Debug Report ===")
            appendLine("App: ${BuildConfig.APPLICATION_ID} v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
            appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL}")
            appendLine("Android: ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
            appendLine("Library: $localCount local, $otgCount OTG, $playlistCount playlists")
            appendLine("OTG Folders: ${app.preferences.otgTreeUris.value.size}")
            appendLine("USB DAC: ${dac?.let { "${it.name} (${it.typeLabel}, rates=${it.sampleRatesHz})" } ?: "None"}")
            appendLine("Audio FX: enabled=${lab.enabled}, eqPreset=${lab.presetName}, supported=${lab.isSupported}")
            appendLine("Effects: 3DSims=${lab.sims3dEnabled}, Mixer=${lab.soundMixerEnabled}, Reverb=${lab.reverbEnabled}, 8D=${lab.audio8dEnabled}, Atmos=${lab.dolbyAtmosEnabled}, Mono=${lab.monoAudioEnabled}")
            appendLine("Capabilities: atmosDecoder=${lab.hasAtmosDecoder}, androidSpatializer=${lab.hasAndroidSpatializer}")
            appendLine("Playback: speed=${lab.playbackSpeed}x, preservePitch=${lab.preservePitch}, pitch=${lab.pitchSemitones}st, fade=${lab.enableFade}")
            appendLine("Lyrics: enabled=${app.preferences.lyricsEnabled.value}, online=${app.preferences.onlineLyricsEnabled.value}")
            appendLine("Android Auto: MediaLibraryService (<uses name=\"media\" /> only, no CarAppService)")
            appendLine()
            appendLine("--- Recent Events ---")
            appendLine(getRecentLogs())
        }
    }

    fun shareReport(context: Context, report: String) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "Dash Player Debug Report")
            putExtra(Intent.EXTRA_TEXT, report)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val chooser = Intent.createChooser(intent, "Send Debug Report").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
    }
}
