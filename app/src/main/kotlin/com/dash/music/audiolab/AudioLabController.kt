package com.dash.music.audiolab

import android.content.Context
import android.media.AudioManager
import android.media.MediaCodecList
import android.media.audiofx.BassBoost
import android.media.audiofx.LoudnessEnhancer
import android.media.audiofx.PresetReverb
import android.media.audiofx.Virtualizer
import android.os.Build
import com.dash.music.data.AppPreferences
import com.dash.music.data.AudioLabState
import com.dash.music.data.EqBand
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.pow

/**
 * Full Dash Player Audio FX / DSP controller (API 23+).
 * Combines hardware AudioEffects (Equalizer, BassBoost, Virtualizer, LoudnessEnhancer,
 * PresetReverb) with DashDspProcessor (Mono, Sound Mixer balance, 8D Audio, Normalization),
 * Dolby Atmos decoder / Android Spatializer detection, Playback Speed & Pitch, and Transitions.
 */
class AudioLabController(
    context: Context,
    private val preferences: AppPreferences
) {
    val dspProcessor = DashDspProcessor()

    private var bassBoost: BassBoost? = null
    @Suppress("DEPRECATION")
    private var virtualizer: Virtualizer? = null
    private var loudnessEnhancer: LoudnessEnhancer? = null
    private var presetReverb: PresetReverb? = null
    private var currentSessionId: Int = 0

    private val hasAtmosDecoder: Boolean = detectAtmosDecoder()
    private val hasAndroidSpatializer: Boolean = detectSpatializer(context)

    // 10-Band Custom Float Biquad EQ (replaces vendor 5-band system EQ)
    private fun load10Bands(): List<EqBand> {
        return DashDspProcessor.EQ_FREQS.mapIndexed { idx, freq ->
            val savedMb = preferences.getBandLevel(idx).coerceIn(-1200, 1200)
            dspProcessor.setEqBandDb(idx, savedMb / 100f)
            EqBand(
                index = idx,
                centerFreqHz = freq.toInt(),
                minLevelMb = -1200,
                maxLevelMb = 1200,
                levelMb = savedMb
            )
        }
    }

    // Default Dolby Atmos & Surround OFF on all devices; when toggled ON, unsupported phones run Software Binaural Surround
    private val initialDolbyAtmos: Boolean = preferences.getDolbyAtmos(false)
    private val initialMasterEnabled: Boolean =
        preferences.audioLabEnabled.value ||
            initialDolbyAtmos ||
            preferences.getMegaBassEnabled() ||
            preferences.getCarModeEnabled() ||
            preferences.getCrossfeedEnabled()

    private val _state = MutableStateFlow(
        AudioLabState(
            enabled = initialMasterEnabled,
            bassBoostStrength = preferences.bassBoost.value,
            virtualizerStrength = preferences.virtualizer.value,
            loudnessGainMb = preferences.loudnessMb.value,
            presetName = preferences.eqPreset.value,
            bands = load10Bands(),
            dolbyAtmosEnabled = initialDolbyAtmos,
            surroundWidth = preferences.getSurroundWidth(),
            hasAtmosDecoder = hasAtmosDecoder,
            hasAndroidSpatializer = hasAndroidSpatializer,
            preampDb = preferences.getPreampDb(),
            carModeEnabled = preferences.getCarModeEnabled(),
            crossfeedEnabled = preferences.getCrossfeedEnabled(),
            isFloatDspActive = true,
            megaBassEnabled = preferences.getMegaBassEnabled(),
            megaBassMode = preferences.getMegaBassMode(),
            megaBassLevel = preferences.getMegaBassLevel(),
            cleanSubRumble = preferences.getCleanSubRumble()
        )
    )
    val state: StateFlow<AudioLabState> = _state.asStateFlow()

    var onPlaybackParamsChanged: ((speed: Float, pitch: Float) -> Unit)? = null

    val presets: Map<String, IntArray> = linkedMapOf(
        "Flat" to intArrayOf(0, 0, 0, 0, 0, 0, 0, 0, 0, 0),
        "Harman" to intArrayOf(250, 350, 200, -100, -50, 0, 150, 250, 200, 100),
        "Clarity" to intArrayOf(-100, 0, 100, -150, 0, 150, 300, 400, 450, 350),
        "V-Shape" to intArrayOf(500, 400, 200, -100, -200, -150, 100, 300, 450, 500),
        "Bass Boost" to intArrayOf(650, 600, 450, 200, 50, 0, 0, 50, 100, 100),
        "Vocal" to intArrayOf(-200, -100, 0, 150, 350, 450, 400, 250, 100, 0),
        "Rock" to intArrayOf(450, 350, 200, -50, -150, 50, 250, 350, 450, 400),
        "Pop" to intArrayOf(150, 250, 350, 200, 0, 100, 250, 300, 250, 150),
        "Jazz" to intArrayOf(300, 200, 100, 150, -100, -50, 150, 250, 300, 250),
        "Classical" to intArrayOf(350, 250, 150, 0, -50, 0, 150, 250, 350, 400),
        "Electronic" to intArrayOf(550, 500, 300, 0, -150, 50, 200, 350, 450, 500)
    )

    val reverbPresetNames = listOf(
        "None",
        "Small Room",
        "Medium Room",
        "Large Room",
        "Medium Hall",
        "Large Hall",
        "Plate"
    )

    private fun detectAtmosDecoder(): Boolean = try {
        val list = MediaCodecList(MediaCodecList.REGULAR_CODECS)
        list.codecInfos.any { info ->
            !info.isEncoder && info.supportedTypes.any { type ->
                type.equals("audio/eac3-joc", ignoreCase = true) ||
                    type.equals("audio/ac4", ignoreCase = true)
            }
        }
    } catch (_: Exception) {
        false
    }

    private fun detectSpatializer(context: Context): Boolean = try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S_V2) {
            val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            am?.spatializer?.isAvailable == true
        } else {
            false
        }
    } catch (_: Exception) {
        false
    }

    @Synchronized
    fun attachToSession(audioSessionId: Int) {
        if (audioSessionId <= 0 || audioSessionId == currentSessionId) return
        release()
        currentSessionId = audioSessionId

        val masterOn = _state.value.enabled

        try {
            bassBoost = BassBoost(0, audioSessionId).apply {
                setStrength(_state.value.bassBoostStrength.toShort())
                enabled = masterOn
            }
        } catch (_: Exception) {
            bassBoost = null
        }

        try {
            @Suppress("DEPRECATION")
            virtualizer = Virtualizer(0, audioSessionId).apply {
                val effStrength = effectiveVirtualizerStrength()
                setStrength(effStrength.toShort())
                enabled = masterOn
            }
        } catch (_: Exception) {
            virtualizer = null
        }

        try {
            loudnessEnhancer = LoudnessEnhancer(audioSessionId).apply {
                setTargetGain(_state.value.loudnessGainMb)
                enabled = masterOn && _state.value.loudnessEnabled
            }
        } catch (_: Exception) {
            loudnessEnhancer = null
        }

        try {
            presetReverb = PresetReverb(0, audioSessionId).apply {
                preset = _state.value.reverbPreset.toShort()
                enabled = masterOn && (_state.value.reverbEnabled || _state.value.audio8dEnabled || _state.value.sims3dEnabled)
            }
        } catch (_: Exception) {
            presetReverb = null
        }

        syncDspProcessor()

        _state.value = _state.value.copy(
            isSupported = true,
            isFloatDspActive = dspProcessor.isFloatActive,
            hasAtmosDecoder = hasAtmosDecoder,
            hasAndroidSpatializer = hasAndroidSpatializer
        )
    }

    private fun effectiveVirtualizerStrength(): Int {
        val s = _state.value
        val base = s.virtualizerStrength
        val sims = if (s.sims3dEnabled) s.sims3dDepth else 0
        val spatial = if (s.spatialAudioEnabled) 850 else 0
        val atmos = if (s.dolbyAtmosEnabled) 950 else 0
        return maxOf(base, sims, spatial, atmos).coerceIn(0, 1000)
    }

    private fun syncHardwareFx() {
        val s = _state.value
        runCatching { bassBoost?.enabled = s.enabled }
        runCatching {
            @Suppress("DEPRECATION")
            virtualizer?.setStrength(effectiveVirtualizerStrength().toShort())
            virtualizer?.enabled = s.enabled && (s.virtualizerStrength > 0 || s.sims3dEnabled || s.spatialAudioEnabled || s.dolbyAtmosEnabled)
        }
        runCatching {
            loudnessEnhancer?.setTargetGain(s.loudnessGainMb)
            loudnessEnhancer?.enabled = s.enabled && (s.loudnessEnabled || s.loudnessGainMb > 0)
        }
        runCatching {
            val targetPreset = when {
                s.reverbEnabled && s.reverbPreset > 0 -> s.reverbPreset
                s.sims3dEnabled -> PresetReverb.PRESET_MEDIUMROOM.toInt()
                s.audio8dEnabled && s.audio8dReverbPct > 0 -> PresetReverb.PRESET_SMALLROOM.toInt()
                s.dolbyAtmosEnabled -> PresetReverb.PRESET_LARGEHALL.toInt()
                else -> PresetReverb.PRESET_NONE.toInt()
            }
            presetReverb?.preset = targetPreset.toShort()
            presetReverb?.enabled = s.enabled && targetPreset > 0
        }
        syncDspProcessor()
    }

    private fun syncDspProcessor() {
        val s = _state.value
        dspProcessor.masterEnabled = s.enabled
        dspProcessor.preampDb = s.preampDb
        dspProcessor.carModeEnabled = s.carModeEnabled
        dspProcessor.crossfeedEnabled = s.crossfeedEnabled
        dspProcessor.replayGainDb = s.replayGainDb
        dspProcessor.monoEnabled = s.monoAudioEnabled
        dspProcessor.soundMixerEnabled = s.soundMixerEnabled
        dspProcessor.stereoBalance = s.stereoBalance
        dspProcessor.audio8dEnabled = s.audio8dEnabled
        dspProcessor.audio8dSpeedHz = s.audio8dSpeedHz
        dspProcessor.audio8dDepth = s.audio8dDepth
        dspProcessor.normalizationEnabled = s.normalizationEnabled
        // Software Binaural Surround engages for Dolby Atmos & Surround or Spatial Audio
        dspProcessor.surroundEnabled = s.dolbyAtmosEnabled || s.spatialAudioEnabled
        dspProcessor.surroundWidth = s.surroundWidth
        // Mega Bass
        dspProcessor.megaBassEnabled = s.megaBassEnabled
        dspProcessor.megaBassLevel = s.megaBassLevel
        dspProcessor.megaBassMode = s.megaBassMode
        dspProcessor.cleanSubRumble = s.cleanSubRumble
        dspProcessor.markBassDirty()
    }

    private fun emitPlaybackParams() {
        val s = _state.value
        val pitchFactor = if (s.preservePitch) {
            2.0.pow(s.pitchSemitones / 12.0).toFloat()
        } else {
            s.playbackSpeed
        }
        onPlaybackParamsChanged?.invoke(s.playbackSpeed, pitchFactor)
    }

    fun setEnabled(enabled: Boolean) {
        preferences.setAudioLabEnabled(enabled)
        _state.value = _state.value.copy(enabled = enabled)
        syncHardwareFx()
    }

    fun setBandLevel(bandIndex: Int, levelMb: Int) {
        val currentBands = _state.value.bands
        val target = currentBands.firstOrNull { it.index == bandIndex } ?: return
        val clamped = levelMb.coerceIn(target.minLevelMb, target.maxLevelMb)
        preferences.setBandLevel(bandIndex, clamped)
        preferences.setEqPreset("Custom")
        dspProcessor.setEqBandDb(bandIndex, clamped / 100f)
        _state.value = _state.value.copy(
            presetName = "Custom",
            bands = currentBands.map { if (it.index == bandIndex) it.copy(levelMb = clamped) else it }
        )
    }

    fun applyPreset(name: String) {
        val gains = presets[name] ?: return
        preferences.setEqPreset(name)
        val updatedBands = _state.value.bands.mapIndexed { idx, band ->
            val raw = gains.getOrElse(idx) { 0 }
            val clamped = raw.coerceIn(band.minLevelMb, band.maxLevelMb)
            preferences.setBandLevel(band.index, clamped)
            dspProcessor.setEqBandDb(band.index, clamped / 100f)
            band.copy(levelMb = clamped)
        }
        _state.value = _state.value.copy(presetName = name, bands = updatedBands)
    }

    fun setPreampDb(db: Float) {
        val clamped = db.coerceIn(-12f, 6f)
        preferences.setPreampDb(clamped)
        _state.value = _state.value.copy(preampDb = clamped)
        syncDspProcessor()
    }

    fun setCarModeEnabled(enabled: Boolean) {
        preferences.setCarModeEnabled(enabled)
        _state.value = _state.value.copy(carModeEnabled = enabled, enabled = if (enabled) true else _state.value.enabled)
        syncDspProcessor()
    }

    fun setCrossfeedEnabled(enabled: Boolean) {
        preferences.setCrossfeedEnabled(enabled)
        _state.value = _state.value.copy(crossfeedEnabled = enabled, enabled = if (enabled) true else _state.value.enabled)
        syncDspProcessor()
    }

    fun setReplayGainDb(db: Float) {
        _state.value = _state.value.copy(replayGainDb = db.coerceIn(-12f, 12f))
        syncDspProcessor()
    }

    fun setBassBoost(strength: Int) {
        val clamped = strength.coerceIn(0, 1000)
        preferences.setBassBoost(clamped)
        runCatching { bassBoost?.setStrength(clamped.toShort()) }
        _state.value = _state.value.copy(bassBoostStrength = clamped)
    }

    fun setVirtualizer(strength: Int) {
        val clamped = strength.coerceIn(0, 1000)
        preferences.setVirtualizer(clamped)
        _state.value = _state.value.copy(virtualizerStrength = clamped)
        syncHardwareFx()
    }

    fun setLoudnessEnabled(enabled: Boolean) {
        _state.value = _state.value.copy(loudnessEnabled = enabled)
        syncHardwareFx()
    }

    fun setLoudnessGain(gainMb: Int) {
        val clamped = gainMb.coerceIn(0, 1500)
        preferences.setLoudnessMb(clamped)
        _state.value = _state.value.copy(loudnessGainMb = clamped, loudnessEnabled = clamped > 0)
        syncHardwareFx()
    }

    fun setNormalizationEnabled(enabled: Boolean) {
        _state.value = _state.value.copy(normalizationEnabled = enabled)
        syncDspProcessor()
    }

    // 3D Sims
    fun setSims3dEnabled(enabled: Boolean) {
        _state.value = _state.value.copy(sims3dEnabled = enabled, enabled = if (enabled) true else _state.value.enabled)
        syncHardwareFx()
    }

    fun setSims3dDepth(depth: Int) {
        _state.value = _state.value.copy(sims3dDepth = depth.coerceIn(0, 1000))
        syncHardwareFx()
    }

    // Sound Mixer
    fun setSoundMixerEnabled(enabled: Boolean) {
        _state.value = _state.value.copy(soundMixerEnabled = enabled, enabled = if (enabled) true else _state.value.enabled)
        syncDspProcessor()
    }

    fun setStereoBalance(balance: Float) {
        _state.value = _state.value.copy(stereoBalance = balance.coerceIn(-1f, 1f))
        syncDspProcessor()
    }

    // Reverb
    fun setReverbEnabled(enabled: Boolean) {
        _state.value = _state.value.copy(reverbEnabled = enabled, enabled = if (enabled) true else _state.value.enabled)
        syncHardwareFx()
    }

    fun setReverbPreset(preset: Int) {
        _state.value = _state.value.copy(reverbPreset = preset.coerceIn(0, 6))
        syncHardwareFx()
    }

    // 8D Audio
    fun setAudio8dEnabled(enabled: Boolean) {
        _state.value = _state.value.copy(audio8dEnabled = enabled, enabled = if (enabled) true else _state.value.enabled)
        syncHardwareFx()
    }

    fun apply8dPreset(preset: String) {
        val (speed, depth, reverb) = when (preset) {
            "Balanced" -> Triple(0.28f, 0.90f, 50)
            "Extreme" -> Triple(0.50f, 1.0f, 65)
            else -> Triple(0.15f, 0.85f, 40) // Chill
        }
        _state.value = _state.value.copy(
            audio8dPreset = preset,
            audio8dSpeedHz = speed,
            audio8dDepth = depth,
            audio8dReverbPct = reverb
        )
        syncHardwareFx()
    }

    fun setAudio8dSpeed(hz: Float) {
        _state.value = _state.value.copy(audio8dSpeedHz = hz.coerceIn(0.05f, 0.80f))
        syncDspProcessor()
    }

    fun setAudio8dDepth(depth: Float) {
        _state.value = _state.value.copy(audio8dDepth = depth.coerceIn(0f, 1f))
        syncDspProcessor()
    }

    fun setAudio8dReverb(pct: Int) {
        _state.value = _state.value.copy(audio8dReverbPct = pct.coerceIn(0, 100))
        syncHardwareFx()
    }

    // Spatial / Mono / Dolby Atmos
    fun setSpatialAudioEnabled(enabled: Boolean) {
        _state.value = _state.value.copy(spatialAudioEnabled = enabled, enabled = if (enabled) true else _state.value.enabled)
        syncHardwareFx()
    }

    fun setMonoAudioEnabled(enabled: Boolean) {
        _state.value = _state.value.copy(monoAudioEnabled = enabled, enabled = if (enabled) true else _state.value.enabled)
        syncDspProcessor()
    }

    fun setDolbyAtmosEnabled(enabled: Boolean) {
        preferences.setDolbyAtmos(enabled)
        _state.value = _state.value.copy(dolbyAtmosEnabled = enabled, enabled = if (enabled) true else _state.value.enabled)
        syncHardwareFx()
    }

    fun setSurroundWidth(width: Float) {
        val w = width.coerceIn(0f, 1f)
        preferences.setSurroundWidth(w)
        _state.value = _state.value.copy(surroundWidth = w)
        syncDspProcessor()
    }

    // Mega Bass controls
    fun setMegaBassEnabled(enabled: Boolean) {
        preferences.setMegaBassEnabled(enabled)
        _state.value = _state.value.copy(megaBassEnabled = enabled, enabled = if (enabled) true else _state.value.enabled)
        syncDspProcessor()
    }

    fun setMegaBassMode(mode: String) {
        preferences.setMegaBassMode(mode)
        _state.value = _state.value.copy(megaBassMode = mode)
        syncDspProcessor()
    }

    fun setMegaBassLevel(level: Int) {
        val clamped = level.coerceIn(0, 100)
        preferences.setMegaBassLevel(clamped)
        _state.value = _state.value.copy(megaBassLevel = clamped)
        syncDspProcessor()
    }

    fun setCleanSubRumble(enabled: Boolean) {
        preferences.setCleanSubRumble(enabled)
        _state.value = _state.value.copy(cleanSubRumble = enabled)
        syncDspProcessor()
    }

    // Playback Speed & Pitch
    fun setSpeedPreset(preset: String) {
        when (preset) {
            "Slowed" -> {
                _state.value = _state.value.copy(speedPreset = preset, playbackSpeed = 0.85f, preservePitch = false, pitchSemitones = 0)
            }
            "Slowed + Reverb" -> {
                _state.value = _state.value.copy(
                    speedPreset = preset,
                    playbackSpeed = 0.82f,
                    preservePitch = false,
                    pitchSemitones = 0,
                    reverbEnabled = true,
                    reverbPreset = PresetReverb.PRESET_LARGEHALL.toInt(),
                    enabled = true
                )
                syncHardwareFx()
            }
            else -> {
                _state.value = _state.value.copy(speedPreset = "Normal", playbackSpeed = 1.0f, preservePitch = true, pitchSemitones = 0)
            }
        }
        emitPlaybackParams()
    }

    fun setPlaybackSpeed(speed: Float) {
        _state.value = _state.value.copy(playbackSpeed = speed.coerceIn(0.5f, 2.0f), speedPreset = "Custom")
        emitPlaybackParams()
    }

    fun setPreservePitch(preserve: Boolean) {
        _state.value = _state.value.copy(preservePitch = preserve)
        emitPlaybackParams()
    }

    fun setPitchSemitones(semitones: Int) {
        _state.value = _state.value.copy(pitchSemitones = semitones.coerceIn(-12, 12))
        emitPlaybackParams()
    }

    fun resetSpeedAndPitch() = setSpeedPreset("Normal")

    // Exponential Volume
    fun setExponentialVolume(enabled: Boolean) {
        _state.value = _state.value.copy(exponentialVolume = enabled)
    }

    // Transitions
    fun setTransitionMode(mode: String) {
        _state.value = _state.value.copy(transitionMode = mode, enableFade = mode != "Off")
    }

    fun setEnableFade(enabled: Boolean) {
        _state.value = _state.value.copy(enableFade = enabled, transitionMode = if (enabled && _state.value.transitionMode == "Off") "Auto" else _state.value.transitionMode)
    }

    fun setBlendSkips(enabled: Boolean) {
        _state.value = _state.value.copy(blendSkips = enabled)
    }

    fun setFadeLength(sec: Float) {
        _state.value = _state.value.copy(fadeLengthSec = sec.coerceIn(0.5f, 10.0f))
    }

    @Synchronized
    fun release() {
        runCatching { bassBoost?.release() }
        runCatching { virtualizer?.release() }
        runCatching { loudnessEnhancer?.release() }
        runCatching { presetReverb?.release() }
        bassBoost = null
        virtualizer = null
        loudnessEnhancer = null
        presetReverb = null
        currentSessionId = 0
    }
}
