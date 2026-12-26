package com.dash.music.data

import android.net.Uri
import androidx.compose.runtime.Immutable

@Immutable
data class Song(
    val id: String,
    val title: String,
    val artist: String,
    val album: String,
    val albumId: Long,
    val durationMs: Long,
    val uri: Uri,
    val artworkUri: Uri?,
    val filePath: String? = null,
    val isOtg: Boolean = false,
    val otgTreeUri: String? = null,
    val fileType: String = "",
    val bitrateKbps: Int = 0
)

@Immutable
data class Album(
    val id: Long,
    val name: String,
    val artist: String,
    val artworkUri: Uri?,
    val songCount: Int
)

@Immutable
data class Artist(
    val name: String,
    val songCount: Int,
    val albumCount: Int
)

@Immutable
data class Playlist(
    val id: String,
    val name: String,
    val songIds: List<String>
)

@Immutable
data class OtgFolder(
    val treeUri: String,
    val displayName: String,
    val songCount: Int = 0
)

@Immutable
data class LyricLine(
    val timeMs: Long,
    val text: String
)

@Immutable
data class LyricsData(
    val lines: List<LyricLine>,
    val isSynced: Boolean,
    val source: String
)

@Immutable
data class EqBand(
    val index: Int,
    val centerFreqHz: Int,
    val minLevelMb: Int,
    val maxLevelMb: Int,
    val levelMb: Int
)

@Immutable
data class AudioLabState(
    val enabled: Boolean = false,
    val bassBoostStrength: Int = 0,     // 0..1000
    val virtualizerStrength: Int = 0,   // 0..1000
    val loudnessEnabled: Boolean = false,
    val loudnessGainMb: Int = 0,        // 0..1500
    val normalizationEnabled: Boolean = false,
    val presetName: String = "Flat",
    val bands: List<EqBand> = emptyList(),
    val isSupported: Boolean = true,

    // 3D Sims
    val sims3dEnabled: Boolean = false,
    val sims3dDepth: Int = 650,         // 0..1000

    // Sound Mixer
    val soundMixerEnabled: Boolean = false,
    val stereoBalance: Float = 0f,      // -1f (Left) .. +1f (Right)

    // Reverb
    val reverbEnabled: Boolean = false,
    val reverbPreset: Int = 0,          // 0=None..6=Plate

    // 8D Audio
    val audio8dEnabled: Boolean = false,
    val audio8dPreset: String = "Chill",
    val audio8dSpeedHz: Float = 0.15f,  // 0.05..0.80 Hz
    val audio8dDepth: Float = 0.85f,    // 0..1
    val audio8dReverbPct: Int = 40,     // 0..100

    // Spatial / Mono / Dolby Atmos & Software Surround
    val spatialAudioEnabled: Boolean = false,
    val monoAudioEnabled: Boolean = false,
    val dolbyAtmosEnabled: Boolean = false,
    val surroundWidth: Float = 0.70f,   // 0..1 for Software Binaural Surround
    val hasAtmosDecoder: Boolean = false,
    val hasAndroidSpatializer: Boolean = false,

    // 10-Band Float Biquad EQ Preamp + Car Mode + BS2B Crossfeed + Float Pipeline
    val preampDb: Float = 0f,           // -12f..+6f dB
    val carModeEnabled: Boolean = false,
    val crossfeedEnabled: Boolean = false,
    val isFloatDspActive: Boolean = true,
    val replayGainDb: Float = 0f,

    // Mega Bass (Sony Clear Bass inspired dual-biquad DSP)
    val megaBassEnabled: Boolean = false,
    val megaBassMode: String = "Deep",  // Punch, Deep, Extreme
    val megaBassLevel: Int = 50,        // 0..100
    val cleanSubRumble: Boolean = true, // 28 Hz high-pass cut

    // Playback Speed & Pitch
    val speedPreset: String = "Normal",
    val playbackSpeed: Float = 1.0f,    // 0.5..2.0
    val preservePitch: Boolean = true,
    val pitchSemitones: Int = 0,        // -12..+12

    // Exponential Volume
    val exponentialVolume: Boolean = false,

    // Transition / Crossfade
    val transitionMode: String = "Off", // Off, Auto, Manual, CrossMix
    val enableFade: Boolean = false,
    val blendSkips: Boolean = false,
    val fadeLengthSec: Float = 2.0f     // 0.5..10.0
)

@Immutable
data class DacInfo(
    val name: String,
    val typeLabel: String,
    val sampleRatesHz: List<Int>,
    val channelCounts: List<Int>
)

