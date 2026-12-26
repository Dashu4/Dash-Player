package com.dash.music.audiolab

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Lightweight real-time PCM16 DSP processor for ExoPlayer (API 23+).
 * Zero-allocation inner loop for smooth performance on Android 6.0+ CPUs.
 *
 * Features:
 * - Mega Bass (Sony Clear Bass inspired): 28 Hz sub-rumble HPF + 60 Hz Low-Shelf + 110 Hz Punch Peak + soft limiter
 * - Software Binaural Surround: Mid/Side stereo widening + subtle Haas micro-delay crossfeed
 * - Mono audio downmix
 * - Sound Mixer stereo L/R balance
 * - 8D Audio smooth rotating spatial panning
 * - Soft normalization gain boost
 */
@OptIn(UnstableApi::class)
class DashDspProcessor : BaseAudioProcessor() {

    @Volatile var masterEnabled: Boolean = false
    @Volatile var monoEnabled: Boolean = false
    @Volatile var soundMixerEnabled: Boolean = false
    @Volatile var stereoBalance: Float = 0f
    @Volatile var audio8dEnabled: Boolean = false
    @Volatile var audio8dSpeedHz: Float = 0.15f
    @Volatile var audio8dDepth: Float = 0.85f
    @Volatile var normalizationEnabled: Boolean = false

    // Software Binaural Surround (for phones without Dolby Atmos hardware, or enhanced width)
    @Volatile var surroundEnabled: Boolean = false
    @Volatile var surroundWidth: Float = 0.70f

    // Mega Bass parameters
    @Volatile var megaBassEnabled: Boolean = false
    @Volatile var megaBassLevel: Int = 50        // 0..100
    @Volatile var megaBassMode: String = "Deep"  // Punch, Deep, Extreme
    @Volatile var cleanSubRumble: Boolean = true
    @Volatile private var bassCoeffsDirty: Boolean = true

    // Real-time 24-bar visualizer levels (0f..1f) computed from live PCM16 audio
    val visualizerBars = FloatArray(24) { 0.08f }
    private val vizBins = FloatArray(24)
    private var vizSampleCounter = 0

    private var phase: Double = 0.0
    private var sampleRate: Int = 44100
    private var channelCount: Int = 2

    // Biquad states (L/R) for: High-Pass 28Hz, Low-Shelf 60Hz, Peak 110Hz
    private val hpf = BiquadStereo()
    private val shelf = BiquadStereo()
    private val peak = BiquadStereo()

    // Small Haas delay buffer (~11 ms) for Software Binaural Surround
    private var delayBufL = FloatArray(1024)
    private var delayBufR = FloatArray(1024)
    private var delayWriteIdx = 0
    private var delaySamples = 480

    fun markBassDirty() {
        bassCoeffsDirty = true
    }

    override fun onConfigure(inputAudioFormat: AudioFormat): AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT) {
            return AudioFormat.NOT_SET
        }
        sampleRate = inputAudioFormat.sampleRate.coerceAtLeast(8000)
        channelCount = inputAudioFormat.channelCount
        delaySamples = ((sampleRate * 0.011).toInt()).coerceIn(32, 1020)
        val bufSize = delaySamples + 4
        if (delayBufL.size < bufSize) {
            delayBufL = FloatArray(bufSize)
            delayBufR = FloatArray(bufSize)
        }
        delayWriteIdx = 0
        bassCoeffsDirty = true
        return inputAudioFormat
    }

    override fun onFlush() {
        hpf.reset()
        shelf.reset()
        peak.reset()
        delayBufL.fill(0f)
        delayBufR.fill(0f)
        delayWriteIdx = 0
    }

    private fun recomputeBassCoeffs() {
        bassCoeffsDirty = false
        val sr = sampleRate.toDouble()
        val strength = (megaBassLevel / 100.0).coerceIn(0.0, 1.0)
        val (shelfDb, peakDb) = when (megaBassMode) {
            "Punch" -> (5.0 * strength) to (9.5 * strength)
            "Extreme" -> (11.5 * strength) to (8.5 * strength)
            else -> (8.5 * strength) to (6.0 * strength) // Deep
        }
        hpf.setHighPass(sr, 28.0, 0.707)
        shelf.setLowShelf(sr, 60.0, shelfDb, 0.707)
        peak.setPeaking(sr, 110.0, peakDb, 1.1)
    }

    private fun softClip(x: Float): Float {
        // Warm analog-style soft limiter scaled for PCM16 (-32768..32767)
        val n = x / 32768f
        val y = when {
            n > 0.9f -> 0.9f + (n - 0.9f) / (1f + (n - 0.9f) * 2.5f)
            n < -0.9f -> -0.9f + (n + 0.9f) / (1f - (n + 0.9f) * 2.5f)
            else -> n
        }
        return (y * 32767f).coerceIn(Short.MIN_VALUE.toFloat(), Short.MAX_VALUE.toFloat())
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return

        val outputBuffer = replaceOutputBuffer(remaining)
        val anyActive = masterEnabled && (
            megaBassEnabled || surroundEnabled || monoEnabled ||
                soundMixerEnabled || audio8dEnabled || normalizationEnabled
            )

        // Always sample live PCM16 for the music visualizer even when DSP effects are off
        if (channelCount == 2 && remaining >= 4) {
            val dup = inputBuffer.asReadOnlyBuffer().order(inputBuffer.order())
            var binIdx = 0
            var step = 0
            while (dup.remaining() >= 4) {
                val l = dup.short.toFloat()
                val r = dup.short.toFloat()
                if (step % 16 == 0) {
                    val mag = ((abs(l) + abs(r)) * 0.5f) / 32768f
                    val shaped = (mag * 3.2f).coerceIn(0.05f, 1.0f)
                    vizBins[binIdx] = vizBins[binIdx] * 0.55f + shaped * 0.45f
                    binIdx = (binIdx + 1) % 24
                }
                step++
            }
            vizSampleCounter++
            if (vizSampleCounter >= 1) {
                vizSampleCounter = 0
                for (i in 0 until 24) {
                    visualizerBars[i] = visualizerBars[i] * 0.45f + vizBins[i] * 0.55f
                }
            }
        }

        if (!anyActive || channelCount != 2) {
            outputBuffer.put(inputBuffer)
            outputBuffer.flip()
            return
        }

        if (bassCoeffsDirty) recomputeBassCoeffs()

        val phaseInc = (2.0 * PI * audio8dSpeedHz.toDouble()) / sampleRate.toDouble()
        val normGain = if (normalizationEnabled) 1.18f else 1.0f
        val bufLen = delayBufL.size
        val width = surroundWidth.coerceIn(0f, 1f)

        while (inputBuffer.remaining() >= 4) {
            var left = inputBuffer.short.toFloat()
            var right = inputBuffer.short.toFloat()

            // 1. Mega Bass (clean dual-biquad bass boost + optional 28Hz sub-rumble cut)
            if (megaBassEnabled && megaBassLevel > 0) {
                if (cleanSubRumble) {
                    left = hpf.processL(left)
                    right = hpf.processR(right)
                }
                left = shelf.processL(left)
                right = shelf.processR(right)
                left = peak.processL(left)
                right = peak.processR(right)
                // Gentle headroom trim before soft limiter so bass feels tight, not boomy
                left *= 0.88f
                right *= 0.88f
            }

            // 2. Software Binaural Surround (Mid/Side widen + Haas micro-delay crossfeed)
            if (surroundEnabled && width > 0.01f && !monoEnabled) {
                val readIdx = (delayWriteIdx - delaySamples + bufLen) % bufLen
                val dL = delayBufL[readIdx]
                val dR = delayBufR[readIdx]
                delayBufL[delayWriteIdx] = left
                delayBufR[delayWriteIdx] = right
                delayWriteIdx = (delayWriteIdx + 1) % bufLen

                val mid = (left + right) * 0.5f
                val side = (left - right) * 0.5f * (1f + width * 0.85f)
                val cross = 0.14f * width
                left = (mid + side) + dR * cross
                right = (mid - side) + dL * cross
            }

            // 3. Mono Audio downmix
            if (monoEnabled) {
                val avg = (left + right) * 0.5f
                left = avg
                right = avg
            }

            // 4. Sound Mixer L/R Balance
            if (soundMixerEnabled && stereoBalance != 0f) {
                val leftGain = if (stereoBalance > 0f) (1f - stereoBalance) else 1f
                val rightGain = if (stereoBalance < 0f) (1f + stereoBalance) else 1f
                left *= leftGain
                right *= rightGain
            }

            // 5. 8D Audio smooth rotating spatial pan
            if (audio8dEnabled) {
                val pan = sin(phase).toFloat() * audio8dDepth
                val angle = ((pan + 1f) * 0.5f) * (PI.toFloat() * 0.5f)
                left *= cos(angle) * 1.15f
                right *= sin(angle) * 1.15f
                phase += phaseInc
                if (phase >= 2.0 * PI) phase -= 2.0 * PI
            }

            // 6. Normalization soft makeup gain
            if (normalizationEnabled) {
                left *= normGain
                right *= normGain
            }

            outputBuffer.putShort(softClip(left).toInt().toShort())
            outputBuffer.putShort(softClip(right).toInt().toShort())
        }

        while (inputBuffer.hasRemaining()) {
            outputBuffer.put(inputBuffer.get())
        }
        outputBuffer.flip()
    }

    private class BiquadStereo {
        private var b0 = 1.0; private var b1 = 0.0; private var b2 = 0.0
        private var a1 = 0.0; private var a2 = 0.0
        private var x1L = 0.0; private var x2L = 0.0; private var y1L = 0.0; private var y2L = 0.0
        private var x1R = 0.0; private var x2R = 0.0; private var y1R = 0.0; private var y2R = 0.0

        fun reset() {
            x1L = 0.0; x2L = 0.0; y1L = 0.0; y2L = 0.0
            x1R = 0.0; x2R = 0.0; y1R = 0.0; y2R = 0.0
        }

        fun setHighPass(sr: Double, freq: Double, q: Double) {
            val w0 = 2.0 * PI * freq / sr
            val cosW0 = cos(w0)
            val alpha = sin(w0) / (2.0 * q)
            val a0 = 1.0 + alpha
            b0 = ((1.0 + cosW0) / 2.0) / a0
            b1 = (-(1.0 + cosW0)) / a0
            b2 = ((1.0 + cosW0) / 2.0) / a0
            a1 = (-2.0 * cosW0) / a0
            a2 = (1.0 - alpha) / a0
        }

        fun setLowShelf(sr: Double, freq: Double, gainDb: Double, q: Double) {
            val a = 10.0.pow(gainDb / 40.0)
            val w0 = 2.0 * PI * freq / sr
            val cosW0 = cos(w0)
            val alpha = sin(w0) / (2.0 * q)
            val twoSqrtAAlpha = 2.0 * sqrt(a) * alpha
            val a0 = (a + 1.0) + (a - 1.0) * cosW0 + twoSqrtAAlpha
            b0 = (a * ((a + 1.0) - (a - 1.0) * cosW0 + twoSqrtAAlpha)) / a0
            b1 = (2.0 * a * ((a - 1.0) - (a + 1.0) * cosW0)) / a0
            b2 = (a * ((a + 1.0) - (a - 1.0) * cosW0 - twoSqrtAAlpha)) / a0
            a1 = (-2.0 * ((a - 1.0) + (a + 1.0) * cosW0)) / a0
            a2 = ((a + 1.0) + (a - 1.0) * cosW0 - twoSqrtAAlpha) / a0
        }

        fun setPeaking(sr: Double, freq: Double, gainDb: Double, q: Double) {
            val a = 10.0.pow(gainDb / 40.0)
            val w0 = 2.0 * PI * freq / sr
            val cosW0 = cos(w0)
            val alpha = sin(w0) / (2.0 * q)
            val a0 = 1.0 + alpha / a
            b0 = (1.0 + alpha * a) / a0
            b1 = (-2.0 * cosW0) / a0
            b2 = (1.0 - alpha * a) / a0
            a1 = (-2.0 * cosW0) / a0
            a2 = (1.0 - alpha / a) / a0
        }

        fun processL(xIn: Float): Float {
            val x = xIn.toDouble()
            val y = b0 * x + b1 * x1L + b2 * x2L - a1 * y1L - a2 * y2L
            x2L = x1L; x1L = x; y2L = y1L; y1L = y
            return y.toFloat()
        }

        fun processR(xIn: Float): Float {
            val x = xIn.toDouble()
            val y = b0 * x + b1 * x1R + b2 * x2R - a1 * y1R - a2 * y2R
            x2R = x1R; x1R = x; y2R = y1R; y1R = y
            return y.toFloat()
        }
    }
}
