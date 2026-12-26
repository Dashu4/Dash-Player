package com.dash.music.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dash.music.audiolab.AudioLabController
import com.dash.music.data.AudioLabState
import com.dash.music.data.DacInfo
import kotlin.math.abs

@Composable
fun AudioLabScreen(
    audioLab: AudioLabState,
    connectedDac: DacInfo?,
    controller: AudioLabController,
    onRefreshDac: () -> Unit
) {
    val presets = controller.presets.keys.toList()
    val reverbNames = controller.reverbPresetNames

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Header
        Column {
            Text(
                text = "Audio FX",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = DashText
            )
            Text(
                text = "DSP • Surround • 3D Sims • 8D Audio • Transitions",
                style = MaterialTheme.typography.bodySmall,
                color = DashTextMuted
            )
        }

        // USB DAC Status Card
        FxCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (connectedDac != null) DashAccentSoft else DashSurfaceHigh),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (connectedDac != null) Icons.Rounded.Usb else Icons.Rounded.Headphones,
                        contentDescription = null,
                        tint = if (connectedDac != null) DashAccent else DashTextMuted
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = connectedDac?.name ?: "Built-in Audio Output",
                        color = DashText,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = if (connectedDac != null) {
                            val rates = connectedDac.sampleRatesHz
                                .takeIf { it.isNotEmpty() }
                                ?.joinToString(" / ") { "${it / 1000.0} kHz".replace(".0 ", " ") }
                                ?: "Auto sample rate"
                            "${connectedDac.typeLabel} • $rates"
                        } else {
                            "Plug in a USB DAC to see capabilities"
                        },
                        color = if (connectedDac != null) DashAccent else DashTextMuted,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                IconButton(onClick = onRefreshDac) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Refresh DAC", tint = DashTextMuted)
                }
            }
        }

        // Master Audio Lab Toggle
        FxCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Rounded.Equalizer,
                    contentDescription = null,
                    tint = if (audioLab.enabled) DashAccent else DashTextMuted
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("Master Audio FX", color = DashText, fontWeight = FontWeight.Bold)
                    Text(
                        if (audioLab.isFloatDspActive) "32-Bit Float DSP Active • 10-Band EQ, Car, BS2B & Surround"
                        else "DSP Ready • 10-Band EQ, Car Mode, BS2B & Surround",
                        color = DashTextMuted,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                DashSwitch(checked = audioLab.enabled, onCheckedChange = controller::setEnabled)
            }
        }

        // Car Audio Mode & BS2B Headphone Crossfeed
        FxCard {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("True Car Audio Mode", color = DashText, fontWeight = FontWeight.SemiBold)
                    Text("Road-noise bass punch & 250 Hz door-boom cut", color = DashTextMuted, style = MaterialTheme.typography.bodySmall)
                }
                DashSwitch(checked = audioLab.carModeEnabled, onCheckedChange = controller::setCarModeEnabled)
            }
            Spacer(modifier = Modifier.height(12.dp))
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Headphone Crossfeed (BS2B)", color = DashText, fontWeight = FontWeight.SemiBold)
                    Text("Natural studio-monitor stereo blend for IEMs", color = DashTextMuted, style = MaterialTheme.typography.bodySmall)
                }
                DashSwitch(checked = audioLab.crossfeedEnabled, onCheckedChange = controller::setCrossfeedEnabled)
            }
        }

        // 10-Band Float Biquad Equalizer & Preamp
        if (audioLab.bands.isNotEmpty()) {
            FxCard {
                Text("10-Band Float EQ (${audioLab.presetName})", color = DashText, fontWeight = FontWeight.SemiBold)
                Spacer(modifier = Modifier.height(8.dp))
                LabeledSlider(
                    label = "Preamp Gain",
                    valueText = "%+.1f dB".format(audioLab.preampDb),
                    value = audioLab.preampDb,
                    range = -12f..6f,
                    enabled = audioLab.enabled,
                    onValueChange = controller::setPreampDb
                )
                Spacer(modifier = Modifier.height(8.dp))
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    presets.forEach { preset ->
                        DashChip(
                            label = preset,
                            selected = audioLab.presetName == preset,
                            onClick = { controller.applyPreset(preset) }
                        )
                    }
                }
                Spacer(modifier = Modifier.height(14.dp))
                audioLab.bands.forEach { band ->
                    val freqLabel = if (band.centerFreqHz >= 1000) "${band.centerFreqHz / 1000} kHz" else "${band.centerFreqHz} Hz"
                    val db = band.levelMb / 100f
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = freqLabel,
                            color = DashTextMuted,
                            style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier.width(56.dp)
                        )
                        DashSlider(
                            value = band.levelMb.toFloat(),
                            range = band.minLevelMb.toFloat()..band.maxLevelMb.toFloat(),
                            enabled = audioLab.enabled,
                            onValueChange = { controller.setBandLevel(band.index, it.toInt()) },
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = "%+.1f dB".format(db),
                            color = DashText,
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.width(58.dp)
                        )
                    }
                }
            }
        }

        // 3D Sims
        FxCard {
            Room3DGraphic(active = audioLab.enabled && audioLab.sims3dEnabled)
            Spacer(modifier = Modifier.height(10.dp))
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("3D Sims", color = DashText, fontWeight = FontWeight.SemiBold)
                    Text("Virtual room acoustic stage simulation", color = DashTextMuted, style = MaterialTheme.typography.bodySmall)
                }
                DashSwitch(checked = audioLab.sims3dEnabled, onCheckedChange = controller::setSims3dEnabled)
            }
            if (audioLab.sims3dEnabled) {
                Spacer(modifier = Modifier.height(8.dp))
                LabeledSlider(
                    label = "Room Depth",
                    valueText = "${audioLab.sims3dDepth / 10}%",
                    value = audioLab.sims3dDepth.toFloat(),
                    range = 0f..1000f,
                    enabled = audioLab.enabled,
                    onValueChange = { controller.setSims3dDepth(it.toInt()) }
                )
            }
        }

        // Sound Mixer (Stereo L/R Balance)
        FxCard {
            StereoMeterGraphic(active = audioLab.enabled && audioLab.soundMixerEnabled, balance = audioLab.stereoBalance)
            Spacer(modifier = Modifier.height(10.dp))
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Sound Mixer", color = DashText, fontWeight = FontWeight.SemiBold)
                    Text("Left / Right stereo channel balance", color = DashTextMuted, style = MaterialTheme.typography.bodySmall)
                }
                DashSwitch(checked = audioLab.soundMixerEnabled, onCheckedChange = controller::setSoundMixerEnabled)
            }
            if (audioLab.soundMixerEnabled) {
                Spacer(modifier = Modifier.height(8.dp))
                val balLabel = when {
                    abs(audioLab.stereoBalance) < 0.05f -> "Center"
                    audioLab.stereoBalance < 0f -> "L ${(abs(audioLab.stereoBalance) * 100).toInt()}%"
                    else -> "R ${(audioLab.stereoBalance * 100).toInt()}%"
                }
                LabeledSlider(
                    label = "Balance",
                    valueText = balLabel,
                    value = audioLab.stereoBalance,
                    range = -1f..1f,
                    enabled = audioLab.enabled,
                    onValueChange = controller::setStereoBalance
                )
            }
        }

        // Reverb
        FxCard {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Reverb", color = DashText, fontWeight = FontWeight.SemiBold)
                    Text("Room & hall reflections", color = DashTextMuted, style = MaterialTheme.typography.bodySmall)
                }
                DashSwitch(checked = audioLab.reverbEnabled, onCheckedChange = controller::setReverbEnabled)
            }
            if (audioLab.reverbEnabled) {
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    reverbNames.forEachIndexed { idx, name ->
                        DashChip(
                            label = name,
                            selected = audioLab.reverbPreset == idx,
                            onClick = { controller.setReverbPreset(idx) }
                        )
                    }
                }
            }
        }

        // 8D Audio
        FxCard {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("8D Audio", color = DashText, fontWeight = FontWeight.SemiBold)
                    Text("Rotating spatial sound that moves", color = DashTextMuted, style = MaterialTheme.typography.bodySmall)
                }
                DashSwitch(checked = audioLab.audio8dEnabled, onCheckedChange = controller::setAudio8dEnabled)
            }
            Spacer(modifier = Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("Chill", "Balanced", "Extreme").forEach { mode ->
                    DashChip(
                        label = mode,
                        selected = audioLab.audio8dPreset == mode,
                        onClick = { controller.apply8dPreset(mode) }
                    )
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            LabeledSlider(
                label = "Rotation Speed",
                valueText = "%.2f Hz (~%.1fs/round)".format(audioLab.audio8dSpeedHz, 1f / audioLab.audio8dSpeedHz.coerceAtLeast(0.05f)),
                value = audioLab.audio8dSpeedHz,
                range = 0.05f..0.80f,
                enabled = audioLab.enabled && audioLab.audio8dEnabled,
                onValueChange = controller::setAudio8dSpeed
            )
            LabeledSlider(
                label = "Spatial Depth",
                valueText = "${(audioLab.audio8dDepth * 100).toInt()}%",
                value = audioLab.audio8dDepth,
                range = 0f..1f,
                enabled = audioLab.enabled && audioLab.audio8dEnabled,
                onValueChange = controller::setAudio8dDepth
            )
            LabeledSlider(
                label = "Room Reverb",
                valueText = "${audioLab.audio8dReverbPct}%",
                value = audioLab.audio8dReverbPct.toFloat(),
                range = 0f..100f,
                enabled = audioLab.enabled && audioLab.audio8dEnabled,
                onValueChange = { controller.setAudio8dReverb(it.toInt()) }
            )
        }

        // Loudness & Audio Normalization
        FxCard {
            WaveformGraphic(active = audioLab.enabled && (audioLab.loudnessEnabled || audioLab.normalizationEnabled))
            Spacer(modifier = Modifier.height(10.dp))
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Loudness", color = DashText, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                DashSwitch(checked = audioLab.loudnessEnabled, onCheckedChange = controller::setLoudnessEnabled)
            }
            LabeledSlider(
                label = "Loudness Gain",
                valueText = "+%.1f dB".format(audioLab.loudnessGainMb / 100f),
                value = audioLab.loudnessGainMb.toFloat(),
                range = 0f..1500f,
                enabled = audioLab.enabled,
                onValueChange = { controller.setLoudnessGain(it.toInt()) }
            )
            Spacer(modifier = Modifier.height(6.dp))
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Smart Dynamic Loudness", color = DashText, fontWeight = FontWeight.SemiBold)
                    Text("RMS envelope leveling + soft peak limiter", color = DashTextMuted, style = MaterialTheme.typography.bodySmall)
                }
                DashSwitch(checked = audioLab.normalizationEnabled, onCheckedChange = controller::setNormalizationEnabled)
            }
            Spacer(modifier = Modifier.height(6.dp))
            LabeledSlider(
                label = "Bass Boost",
                valueText = "${audioLab.bassBoostStrength / 10}%",
                value = audioLab.bassBoostStrength.toFloat(),
                range = 0f..1000f,
                enabled = audioLab.enabled,
                onValueChange = { controller.setBassBoost(it.toInt()) }
            )
            LabeledSlider(
                label = "Virtualizer",
                valueText = "${audioLab.virtualizerStrength / 10}%",
                value = audioLab.virtualizerStrength.toFloat(),
                range = 0f..1000f,
                enabled = audioLab.enabled,
                onValueChange = { controller.setVirtualizer(it.toInt()) }
            )
        }

        // Spatial Audio & Mono Audio
        FxCard {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Spatial Audio", color = DashText, fontWeight = FontWeight.SemiBold)
                    Text("Widens stereo field for headphones", color = DashTextMuted, style = MaterialTheme.typography.bodySmall)
                }
                DashSwitch(checked = audioLab.spatialAudioEnabled, onCheckedChange = controller::setSpatialAudioEnabled)
            }
            Spacer(modifier = Modifier.height(12.dp))
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Mono Audio", color = DashText, fontWeight = FontWeight.SemiBold)
                    Text("Combines left and right channels", color = DashTextMuted, style = MaterialTheme.typography.bodySmall)
                }
                DashSwitch(checked = audioLab.monoAudioEnabled, onCheckedChange = controller::setMonoAudioEnabled)
            }
        }

        // Mega Bass (Sony Clear Bass inspired dual-biquad DSP)
        FxCard {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Mega Bass", color = DashText, fontWeight = FontWeight.SemiBold)
                    Text("Dual-biquad 60 Hz / 110 Hz punchy bass with soft limiter", color = DashTextMuted, style = MaterialTheme.typography.bodySmall)
                }
                DashSwitch(checked = audioLab.megaBassEnabled, onCheckedChange = controller::setMegaBassEnabled)
            }
            Spacer(modifier = Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("Punch", "Deep", "Extreme").forEach { mode ->
                    DashChip(
                        label = mode,
                        selected = audioLab.megaBassMode == mode,
                        onClick = { controller.setMegaBassMode(mode) }
                    )
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            LabeledSlider(
                label = "Bass Strength",
                valueText = "${audioLab.megaBassLevel}%",
                value = audioLab.megaBassLevel.toFloat(),
                range = 0f..100f,
                enabled = audioLab.enabled && audioLab.megaBassEnabled,
                onValueChange = { controller.setMegaBassLevel(it.toInt()) }
            )
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Clean Sub-Rumble (28 Hz Cut)", color = DashTextMuted, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                DashSwitch(checked = audioLab.cleanSubRumble, onCheckedChange = controller::setCleanSubRumble)
            }
        }

        // Dolby Atmos & Surround
        FxCard {
            SurroundRingGraphic(active = audioLab.enabled && audioLab.dolbyAtmosEnabled)
            Spacer(modifier = Modifier.height(10.dp))
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Dolby Atmos & Surround", color = DashText, fontWeight = FontWeight.SemiBold)
                    Text(
                        if (audioLab.hasAtmosDecoder || audioLab.hasAndroidSpatializer) {
                            "Built-in Atmos / Spatializer detected • Default OFF"
                        } else {
                            "Turning ON enables Software Binaural Surround DSP"
                        },
                        color = DashTextMuted,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                DashSwitch(checked = audioLab.dolbyAtmosEnabled, onCheckedChange = controller::setDolbyAtmosEnabled)
            }
            Spacer(modifier = Modifier.height(10.dp))
            LabeledSlider(
                label = "Surround Width",
                valueText = "${(audioLab.surroundWidth * 100).toInt()}%",
                value = audioLab.surroundWidth,
                range = 0f..1f,
                enabled = audioLab.enabled && audioLab.dolbyAtmosEnabled,
                onValueChange = controller::setSurroundWidth
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                Column {
                    Text("ATMOS DECODER", color = DashTextMuted, fontSize = 11.sp)
                    Text(
                        if (audioLab.hasAtmosDecoder) "Yes" else "Software Fallback",
                        color = if (audioLab.hasAtmosDecoder) DashAccent else DashTextMuted,
                        fontWeight = FontWeight.Medium
                    )
                }
                Column {
                    Text("ANDROID SPATIALIZER", color = DashTextMuted, fontSize = 11.sp)
                    Text(
                        if (audioLab.hasAndroidSpatializer) "Available" else "Not available",
                        color = if (audioLab.hasAndroidSpatializer) DashAccent else DashTextMuted,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }

        // Playback Speed & Pitch
        FxCard {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Playback Speed", color = DashText, fontWeight = FontWeight.SemiBold)
                    Text(
                        if (audioLab.preservePitch) "Pitch stays where it is" else "Pitch follows speed",
                        color = DashTextMuted,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                IconButton(onClick = { controller.setPlaybackSpeed(audioLab.playbackSpeed - 0.05f) }) {
                    Icon(Icons.Rounded.Remove, contentDescription = "Slower", tint = DashText)
                }
                Text("%.2fx".format(audioLab.playbackSpeed), color = DashAccent, fontWeight = FontWeight.Bold)
                IconButton(onClick = { controller.setPlaybackSpeed(audioLab.playbackSpeed + 0.05f) }) {
                    Icon(Icons.Rounded.Add, contentDescription = "Faster", tint = DashText)
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("Normal", "Slowed", "Slowed + Reverb").forEach { mode ->
                    DashChip(
                        label = mode,
                        selected = audioLab.speedPreset == mode,
                        onClick = { controller.setSpeedPreset(mode) }
                    )
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            LabeledSlider(
                label = "Speed",
                valueText = "%.2fx".format(audioLab.playbackSpeed),
                value = audioLab.playbackSpeed,
                range = 0.5f..2.0f,
                enabled = true,
                onValueChange = controller::setPlaybackSpeed
            )
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Preserve Pitch", color = DashText, modifier = Modifier.weight(1f))
                DashSwitch(checked = audioLab.preservePitch, onCheckedChange = controller::setPreservePitch)
            }
            LabeledSlider(
                label = "Pitch",
                valueText = "${audioLab.pitchSemitones} semitones",
                value = audioLab.pitchSemitones.toFloat(),
                range = -12f..12f,
                enabled = audioLab.preservePitch,
                onValueChange = { controller.setPitchSemitones(it.toInt()) }
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = controller::resetSpeedAndPitch) {
                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp), tint = DashAccent)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Reset", color = DashAccent)
                }
            }
        }

        // Exponential Volume
        FxCard {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Exponential Volume", color = DashText, fontWeight = FontWeight.SemiBold)
                    Text("Smoother perceptual volume curve", color = DashTextMuted, style = MaterialTheme.typography.bodySmall)
                }
                DashSwitch(checked = audioLab.exponentialVolume, onCheckedChange = controller::setExponentialVolume)
            }
        }

        // Transitions / Crossfade
        FxCard {
            Text("Transition & Crossfade", color = DashText, fontWeight = FontWeight.SemiBold)
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf("Off", "Auto Crossfade", "Manual Crossfade", "CrossMix").forEach { mode ->
                    DashChip(
                        label = mode,
                        selected = audioLab.transitionMode == mode,
                        onClick = { controller.setTransitionMode(mode) }
                    )
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            CrossfadeCurveGraphic(active = audioLab.enableFade)
            Spacer(modifier = Modifier.height(10.dp))
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Enable Fade", color = DashText, modifier = Modifier.weight(1f))
                DashSwitch(checked = audioLab.enableFade, onCheckedChange = controller::setEnableFade)
            }
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Blend Skips", color = DashText, modifier = Modifier.weight(1f))
                DashSwitch(checked = audioLab.blendSkips, onCheckedChange = controller::setBlendSkips)
            }
            LabeledSlider(
                label = "Length",
                valueText = "%.1fs".format(audioLab.fadeLengthSec),
                value = audioLab.fadeLengthSec,
                range = 0.5f..10.0f,
                enabled = audioLab.enableFade,
                onValueChange = controller::setFadeLength
            )
        }

        Spacer(modifier = Modifier.height(16.dp))
    }
}

@Composable
private fun FxCard(content: @Composable () -> Unit) {
    Surface(
        color = DashSurface,
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            content()
        }
    }
}

@Composable
private fun DashChip(label: String, selected: Boolean, onClick: () -> Unit) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label, maxLines = 1) },
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = DashAccentSoft,
            selectedLabelColor = DashAccent,
            containerColor = DashSurfaceHigh,
            labelColor = DashTextMuted
        )
    )
}

@Composable
private fun DashSwitch(checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Switch(
        checked = checked,
        onCheckedChange = onCheckedChange,
        colors = SwitchDefaults.colors(
            checkedThumbColor = Color(0xFF1A0E04),
            checkedTrackColor = DashAccent,
            uncheckedThumbColor = DashTextMuted,
            uncheckedTrackColor = DashSurfaceHigh
        )
    )
}

/** Crisp slim horizontal slider fixing the chunky Material3 default vertical bar. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DashSlider(
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    enabled: Boolean,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    Slider(
        value = value.coerceIn(range.start, range.endInclusive),
        onValueChange = onValueChange,
        valueRange = range,
        enabled = enabled,
        modifier = modifier.height(30.dp),
        colors = SliderDefaults.colors(
            thumbColor = DashAccent,
            activeTrackColor = DashAccent,
            inactiveTrackColor = DashSurfaceHigh,
            disabledThumbColor = DashTextMuted.copy(alpha = 0.5f),
            disabledActiveTrackColor = DashAccent.copy(alpha = 0.3f),
            disabledInactiveTrackColor = DashSurfaceHigh
        ),
        thumb = {
            Box(
                modifier = Modifier
                    .size(16.dp)
                    .clip(CircleShape)
                    .background(if (enabled) DashAccent else DashTextMuted.copy(alpha = 0.5f))
            )
        },
        track = { sliderState ->
            val fraction = ((sliderState.value - sliderState.valueRange.start) /
                (sliderState.valueRange.endInclusive - sliderState.valueRange.start).coerceAtLeast(0.0001f))
                .coerceIn(0f, 1f)
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
            ) {
                drawLine(
                    color = DashSurfaceHigh,
                    start = Offset(0f, size.height / 2f),
                    end = Offset(size.width, size.height / 2f),
                    strokeWidth = size.height,
                    cap = StrokeCap.Round
                )
                drawLine(
                    color = if (enabled) DashAccent else DashAccent.copy(alpha = 0.35f),
                    start = Offset(0f, size.height / 2f),
                    end = Offset(size.width * fraction, size.height / 2f),
                    strokeWidth = size.height,
                    cap = StrokeCap.Round
                )
            }
        }
    )
}

@Composable
private fun LabeledSlider(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    enabled: Boolean,
    onValueChange: (Float) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, color = DashTextMuted, style = MaterialTheme.typography.bodySmall)
            Text(valueText, color = if (enabled) DashText else DashTextMuted, style = MaterialTheme.typography.labelSmall)
        }
        DashSlider(value = value, range = range, enabled = enabled, onValueChange = onValueChange, modifier = Modifier.fillMaxWidth())
    }
}

@Composable
private fun Room3DGraphic(active: Boolean) {
    val lineColor = if (active) DashAccent.copy(alpha = 0.8f) else DashTextMuted.copy(alpha = 0.35f)
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(92.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xFF0A0A0C))
    ) {
        val w = size.width
        val h = size.height
        val padX = w * 0.16f
        val padY = h * 0.18f
        val dx = w * 0.08f
        val dy = h * 0.14f
        // Front & back wireframe rectangles
        drawRect(lineColor, Offset(padX, padY + dy), Size(w - 2 * padX - dx, h - 2 * padY), style = Stroke(1.5f))
        drawRect(lineColor.copy(alpha = 0.55f), Offset(padX + dx, padY), Size(w - 2 * padX - dx, h - 2 * padY), style = Stroke(1.2f))
        // Connectors
        drawLine(lineColor, Offset(padX, padY + dy), Offset(padX + dx, padY), 1.2f)
        drawLine(lineColor, Offset(w - padX - dx, padY + dy), Offset(w - padX, padY), 1.2f)
        drawLine(lineColor, Offset(padX, h - padY + dy), Offset(padX + dx, h - padY), 1.2f)
        drawLine(lineColor, Offset(w - padX - dx, h - padY + dy), Offset(w - padX, h - padY), 1.2f)
        // Sound source nodes
        val dotColors = listOf(DashAccent, Color(0xFFFFD0A0), Color(0xFFFF7A45), DashAccentBright)
        dotColors.forEachIndexed { idx, c ->
            drawCircle(
                color = if (active) c else DashTextMuted.copy(alpha = 0.4f),
                radius = 5.dp.toPx(),
                center = Offset(w * (0.30f + idx * 0.13f), h * (0.45f + (idx % 2) * 0.14f))
            )
        }
    }
}

@Composable
private fun StereoMeterGraphic(active: Boolean, balance: Float) {
    val accent = if (active) DashAccent else DashTextMuted.copy(alpha = 0.35f)
    val lHeight = if (balance > 0f) (1f - balance * 0.7f) else 1f
    val rHeight = if (balance < 0f) (1f + balance * 0.7f) else 1f
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(64.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xFF0A0A0C))
    ) {
        val barW = 14.dp.toPx()
        val maxH = size.height * 0.68f
        val yBase = size.height * 0.84f
        drawRoundRect(
            color = accent,
            topLeft = Offset(size.width * 0.35f - barW / 2f, yBase - maxH * lHeight),
            size = Size(barW, maxH * lHeight),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(barW / 2f)
        )
        drawRoundRect(
            color = accent,
            topLeft = Offset(size.width * 0.65f - barW / 2f, yBase - maxH * rHeight),
            size = Size(barW, maxH * rHeight),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(barW / 2f)
        )
    }
}

@Composable
private fun WaveformGraphic(active: Boolean) {
    val color = if (active) DashAccent else DashTextMuted.copy(alpha = 0.35f)
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(54.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xFF0A0A0C))
    ) {
        val bars = 36
        val step = size.width / (bars + 2)
        for (i in 1..bars) {
            val amp = 0.25f + 0.6f * kotlin.math.sin(i * 0.45).let { abs(it).toFloat() }
            val halfH = size.height * 0.4f * amp
            val x = i * step
            drawLine(color, Offset(x, size.height / 2f - halfH), Offset(x, size.height / 2f + halfH), strokeWidth = 3f, cap = StrokeCap.Round)
        }
    }
}

@Composable
private fun SurroundRingGraphic(active: Boolean) {
    val ring = if (active) DashAccent.copy(alpha = 0.65f) else DashTextMuted.copy(alpha = 0.35f)
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(74.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xFF0A0A0C))
    ) {
        drawOval(
            color = ring,
            topLeft = Offset(size.width * 0.2f, size.height * 0.2f),
            size = Size(size.width * 0.6f, size.height * 0.6f),
            style = Stroke(2f)
        )
        drawCircle(if (active) DashAccent else DashTextMuted, 7.dp.toPx(), Offset(size.width * 0.5f, size.height * 0.5f), style = Stroke(2.5f))
        drawCircle(if (active) DashAccentBright else DashTextMuted.copy(alpha = 0.4f), 4.dp.toPx(), Offset(size.width * 0.34f, size.height * 0.5f))
        drawCircle(if (active) DashAccent else DashTextMuted.copy(alpha = 0.4f), 4.dp.toPx(), Offset(size.width * 0.66f, size.height * 0.5f))
    }
}

@Composable
private fun CrossfadeCurveGraphic(active: Boolean) {
    val color = if (active) DashAccent else DashTextMuted.copy(alpha = 0.4f)
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(54.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xFF0A0A0C))
    ) {
        val path = Path().apply {
            moveTo(size.width * 0.12f, size.height * 0.25f)
            lineTo(size.width * 0.4f, size.height * 0.25f)
            cubicTo(
                size.width * 0.48f, size.height * 0.25f,
                size.width * 0.52f, size.height * 0.75f,
                size.width * 0.6f, size.height * 0.75f
            )
            lineTo(size.width * 0.88f, size.height * 0.75f)
        }
        drawPath(path, color = color, style = Stroke(3f, cap = StrokeCap.Round))
        drawCircle(color, 4.dp.toPx(), Offset(size.width * 0.5f, size.height * 0.5f))
    }
}
