package com.mochy.offline.audiolab

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Lightweight real-time PCM16 DSP processor for ExoPlayer (API 23+).
 * Handles:
 * - Mono audio downmix
 * - Sound Mixer stereo L/R balance
 * - 8D Audio smooth rotating spatial panning
 * - Soft normalization gain limiter
 */
@OptIn(UnstableApi::class)
class DashDspProcessor : BaseAudioProcessor() {

    @Volatile var masterEnabled: Boolean = false
    @Volatile var monoEnabled: Boolean = false
    @Volatile var soundMixerEnabled: Boolean = false
    @Volatile var stereoBalance: Float = 0f // -1f Left .. +1f Right
    @Volatile var audio8dEnabled: Boolean = false
    @Volatile var audio8dSpeedHz: Float = 0.15f
    @Volatile var audio8dDepth: Float = 0.85f
    @Volatile var normalizationEnabled: Boolean = false

    private var phase: Double = 0.0
    private var sampleRate: Int = 44100
    private var channelCount: Int = 2

    override fun onConfigure(inputAudioFormat: AudioFormat): AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT) {
            return AudioFormat.NOT_SET
        }
        sampleRate = inputAudioFormat.sampleRate.coerceAtLeast(8000)
        channelCount = inputAudioFormat.channelCount
        return inputAudioFormat
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return

        val outputBuffer = replaceOutputBuffer(remaining)
        val active = masterEnabled && (monoEnabled || soundMixerEnabled || audio8dEnabled || normalizationEnabled)

        if (!active || channelCount != 2) {
            outputBuffer.put(inputBuffer)
            outputBuffer.flip()
            return
        }

        val phaseInc = (2.0 * PI * audio8dSpeedHz.toDouble()) / sampleRate.toDouble()
        val normGain = if (normalizationEnabled) 1.18f else 1.0f

        while (inputBuffer.remaining() >= 4) {
            var left = inputBuffer.short.toFloat()
            var right = inputBuffer.short.toFloat()

            if (monoEnabled) {
                val avg = (left + right) * 0.5f
                left = avg
                right = avg
            }

            if (soundMixerEnabled && stereoBalance != 0f) {
                val leftGain = if (stereoBalance > 0f) (1f - stereoBalance) else 1f
                val rightGain = if (stereoBalance < 0f) (1f + stereoBalance) else 1f
                left *= leftGain
                right *= rightGain
            }

            if (audio8dEnabled) {
                val pan = sin(phase).toFloat() * audio8dDepth // -depth .. +depth
                val angle = ((pan + 1f) * 0.5f) * (PI.toFloat() * 0.5f)
                val lGain = cos(angle)
                val rGain = sin(angle)
                left *= lGain * 1.15f
                right *= rGain * 1.15f
                phase += phaseInc
                if (phase >= 2.0 * PI) phase -= 2.0 * PI
            }

            if (normalizationEnabled) {
                left *= normGain
                right *= normGain
            }

            val outL = left.toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
            val outR = right.toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
            outputBuffer.putShort(outL)
            outputBuffer.putShort(outR)
        }

        // Copy any trailing bytes safely
        while (inputBuffer.hasRemaining()) {
            outputBuffer.put(inputBuffer.get())
        }

        outputBuffer.flip()
    }
}
