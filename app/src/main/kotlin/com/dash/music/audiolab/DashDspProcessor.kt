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
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * 32-bit Float (with PCM_16BIT fallback) real-time DSP processor for ExoPlayer (API 23+).
 * Zero-allocation inner loop for smooth performance on all devices.
 *
 * Pipeline:
 * 1. Preamp + ReplayGain offset
 * 2. 10-Band Peaking Biquad EQ (31 Hz .. 16 kHz)
 * 3. True Car Audio Mode (+4 dB @ 70 Hz, -2.5 dB @ 250 Hz, +3 dB @ 10 kHz)
 * 4. Mega Bass (28 Hz HPF + 60 Hz Low-Shelf + 110 Hz Punch Peak)
 * 5. BS2B Headphone Crossfeed (700 Hz LPF cross-channel blend)
 * 6. Software Binaural Surround (Mid/Side + 11 ms Haas crossfeed)
 * 7. Mono / Sound Mixer L-R Balance / 8D Audio
 * 8. Smart Dynamic Loudness (RMS envelope AGC) + Smooth Float Soft Limiter
 */
@OptIn(UnstableApi::class)
class DashDspProcessor : BaseAudioProcessor() {

    @Volatile var masterEnabled: Boolean = false
    @Volatile var preampDb: Float = 0f
    @Volatile var carModeEnabled: Boolean = false
    @Volatile var crossfeedEnabled: Boolean = false
    @Volatile var replayGainDb: Float = 0f

    @Volatile var monoEnabled: Boolean = false
    @Volatile var soundMixerEnabled: Boolean = false
    @Volatile var stereoBalance: Float = 0f
    @Volatile var audio8dEnabled: Boolean = false
    @Volatile var audio8dSpeedHz: Float = 0.15f
    @Volatile var audio8dDepth: Float = 0.85f
    @Volatile var normalizationEnabled: Boolean = false

    @Volatile var surroundEnabled: Boolean = false
    @Volatile var surroundWidth: Float = 0.70f

    @Volatile var megaBassEnabled: Boolean = false
    @Volatile var megaBassLevel: Int = 50
    @Volatile var megaBassMode: String = "Deep"
    @Volatile var cleanSubRumble: Boolean = true

    @Volatile private var eqDirty: Boolean = true
    @Volatile private var bassDirty: Boolean = true
    @Volatile private var carDirty: Boolean = true
    @Volatile var isFloatActive: Boolean = false
        private set

    private val eqGainsDb = FloatArray(10)
    private val eqBands = Array(10) { BiquadStereo() }

    // Car Audio 3-band acoustic curve
    private val carLow = BiquadStereo()
    private val carMidCut = BiquadStereo()
    private val carHigh = BiquadStereo()

    // Mega Bass biquads
    private val hpf = BiquadStereo()
    private val shelf = BiquadStereo()
    private val peak = BiquadStereo()

    // BS2B crossfeed 1st-order LPF state
    private var bs2bLpL = 0.0
    private var bs2bLpR = 0.0
    private var bs2bAlpha = 0.1

    // Haas delay buffer (~11 ms) for Software Binaural Surround
    private var delayBufL = FloatArray(1024)
    private var delayBufR = FloatArray(1024)
    private var delayWriteIdx = 0
    private var delaySamples = 480

    // Smart Dynamic Loudness RMS envelope
    private var rmsEnv = 0.1f
    private var agcGain = 1.0f

    // Real-time 24-bar visualizer levels (0f..1f)
    val visualizerBars = FloatArray(24) { 0.08f }
    private val vizBins = FloatArray(24)

    private var phase: Double = 0.0
    private var sampleRate: Int = 44100
    private var channelCount: Int = 2
    private var encoding: Int = C.ENCODING_PCM_FLOAT

    fun setEqBandDb(index: Int, db: Float) {
        if (index in 0..9) {
            eqGainsDb[index] = db.coerceIn(-12f, 12f)
            eqDirty = true
        }
    }

    fun markBassDirty() {
        bassDirty = true
    }

    override fun onConfigure(inputAudioFormat: AudioFormat): AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_FLOAT &&
            inputAudioFormat.encoding != C.ENCODING_PCM_16BIT
        ) {
            return AudioFormat.NOT_SET
        }
        encoding = inputAudioFormat.encoding
        isFloatActive = (encoding == C.ENCODING_PCM_FLOAT)
        sampleRate = inputAudioFormat.sampleRate.coerceAtLeast(8000)
        channelCount = inputAudioFormat.channelCount

        delaySamples = ((sampleRate * 0.011).toInt()).coerceIn(32, 1020)
        val bufSize = delaySamples + 4
        if (delayBufL.size < bufSize) {
            delayBufL = FloatArray(bufSize)
            delayBufR = FloatArray(bufSize)
        }
        delayWriteIdx = 0
        bs2bAlpha = 1.0 - exp(-2.0 * PI * 700.0 / sampleRate.toDouble())
        eqDirty = true
        bassDirty = true
        carDirty = true
        return inputAudioFormat
    }

    override fun onFlush() {
        eqBands.forEach { it.reset() }
        carLow.reset()
        carMidCut.reset()
        carHigh.reset()
        hpf.reset()
        shelf.reset()
        peak.reset()
        bs2bLpL = 0.0
        bs2bLpR = 0.0
        delayBufL.fill(0f)
        delayBufR.fill(0f)
        delayWriteIdx = 0
        rmsEnv = 0.1f
        agcGain = 1.0f
    }

    private fun recomputeEq() {
        eqDirty = false
        val sr = sampleRate.toDouble()
        for (i in 0 until 10) {
            eqBands[i].setPeaking(sr, EQ_FREQS[i], eqGainsDb[i].toDouble(), 1.41)
        }
    }

    private fun recomputeCarCurve() {
        carDirty = false
        val sr = sampleRate.toDouble()
        carLow.setPeaking(sr, 70.0, 4.0, 0.9)
        carMidCut.setPeaking(sr, 250.0, -2.5, 1.1)
        carHigh.setHighShelf(sr, 10000.0, 3.0, 0.707)
    }

    private fun recomputeBassCoeffs() {
        bassDirty = false
        val sr = sampleRate.toDouble()
        val strength = (megaBassLevel / 100.0).coerceIn(0.0, 1.0)
        val (shelfDb, peakDb) = when (megaBassMode) {
            "Punch" -> (5.0 * strength) to (9.5 * strength)
            "Extreme" -> (11.5 * strength) to (8.5 * strength)
            else -> (8.5 * strength) to (6.0 * strength)
        }
        hpf.setHighPass(sr, 28.0, 0.707)
        shelf.setLowShelf(sr, 60.0, shelfDb, 0.707)
        peak.setPeaking(sr, 110.0, peakDb, 1.1)
    }

    private fun softClipFloat(x: Float): Float {
        return when {
            x > 0.92f -> 0.92f + (x - 0.92f) / (1f + (x - 0.92f) * 3.5f)
            x < -0.92f -> -0.92f + (x + 0.92f) / (1f - (x + 0.92f) * 3.5f)
            else -> x
        }.coerceIn(-1.0f, 1.0f)
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return

        val outputBuffer = replaceOutputBuffer(remaining)
        val isFloat = (encoding == C.ENCODING_PCM_FLOAT)
        val bytesPerFrame = if (isFloat) 8 else 4

        // Always sample live audio for the visualizer
        if (channelCount == 2 && remaining >= bytesPerFrame) {
            val dup = inputBuffer.asReadOnlyBuffer().order(inputBuffer.order())
            var binIdx = 0
            var step = 0
            while (dup.remaining() >= bytesPerFrame) {
                val l = if (isFloat) dup.float else (dup.short / 32768f)
                val r = if (isFloat) dup.float else (dup.short / 32768f)
                if (step % 16 == 0) {
                    val mag = (abs(l) + abs(r)) * 0.5f
                    val shaped = (mag * 3.2f).coerceIn(0.05f, 1.0f)
                    vizBins[binIdx] = vizBins[binIdx] * 0.55f + shaped * 0.45f
                    binIdx = (binIdx + 1) % 24
                }
                step++
            }
            for (i in 0 until 24) {
                visualizerBars[i] = visualizerBars[i] * 0.45f + vizBins[i] * 0.55f
            }
        }

        val hasEq = eqGainsDb.any { abs(it) > 0.05f } || abs(preampDb) > 0.05f
        val anyActive = masterEnabled && (
            hasEq || carModeEnabled || crossfeedEnabled || megaBassEnabled ||
                surroundEnabled || monoEnabled || soundMixerEnabled ||
                audio8dEnabled || normalizationEnabled || abs(replayGainDb) > 0.05f
            )

        if (!anyActive || channelCount != 2) {
            outputBuffer.put(inputBuffer)
            outputBuffer.flip()
            return
        }

        if (eqDirty) recomputeEq()
        if (carDirty) recomputeCarCurve()
        if (bassDirty) recomputeBassCoeffs()

        val preampLinear = 10.0.pow((preampDb + replayGainDb) / 20.0).toFloat()
        val phaseInc = (2.0 * PI * audio8dSpeedHz.toDouble()) / sampleRate.toDouble()
        val bufLen = delayBufL.size
        val width = surroundWidth.coerceIn(0f, 1f)
        val envAttack = 0.002f
        val envRelease = 0.00015f

        while (inputBuffer.remaining() >= bytesPerFrame) {
            var left = if (isFloat) inputBuffer.float else (inputBuffer.short / 32768f)
            var right = if (isFloat) inputBuffer.float else (inputBuffer.short / 32768f)

            // 1. Preamp + ReplayGain
            if (preampLinear != 1.0f) {
                left *= preampLinear
                right *= preampLinear
            }

            // 2. 10-Band Peaking Biquad EQ
            if (hasEq) {
                for (i in 0 until 10) {
                    if (abs(eqGainsDb[i]) > 0.05f) {
                        left = eqBands[i].processL(left)
                        right = eqBands[i].processR(right)
                    }
                }
            }

            // 3. True Car Audio Mode
            if (carModeEnabled) {
                left = carLow.processL(left)
                right = carLow.processR(right)
                left = carMidCut.processL(left)
                right = carMidCut.processR(right)
                left = carHigh.processL(left)
                right = carHigh.processR(right)
            }

            // 4. Mega Bass (clean dual-biquad bass boost + 28 Hz sub-rumble cut)
            if (megaBassEnabled && megaBassLevel > 0) {
                if (cleanSubRumble) {
                    left = hpf.processL(left)
                    right = hpf.processR(right)
                }
                left = shelf.processL(left)
                right = shelf.processR(right)
                left = peak.processL(left)
                right = peak.processR(right)
                left *= 0.88f
                right *= 0.88f
            }

            // 5. BS2B Headphone Crossfeed (700 Hz LPF cross-channel blend)
            if (crossfeedEnabled && !monoEnabled) {
                bs2bLpL += bs2bAlpha * (left.toDouble() - bs2bLpL)
                bs2bLpR += bs2bAlpha * (right.toDouble() - bs2bLpR)
                val cross = 0.28f
                val outL = left * 0.86f + bs2bLpR.toFloat() * cross
                val outR = right * 0.86f + bs2bLpL.toFloat() * cross
                left = outL
                right = outR
            }

            // 6. Software Binaural Surround (Mid/Side widen + Haas micro-delay crossfeed)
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

            // 7. Mono Audio downmix
            if (monoEnabled) {
                val avg = (left + right) * 0.5f
                left = avg
                right = avg
            }

            // 8. Sound Mixer L/R Balance
            if (soundMixerEnabled && stereoBalance != 0f) {
                val leftGain = if (stereoBalance > 0f) (1f - stereoBalance) else 1f
                val rightGain = if (stereoBalance < 0f) (1f + stereoBalance) else 1f
                left *= leftGain
                right *= rightGain
            }

            // 9. 8D Audio smooth rotating spatial pan
            if (audio8dEnabled) {
                val pan = sin(phase).toFloat() * audio8dDepth
                val angle = ((pan + 1f) * 0.5f) * (PI.toFloat() * 0.5f)
                left *= cos(angle) * 1.15f
                right *= sin(angle) * 1.15f
                phase += phaseInc
                if (phase >= 2.0 * PI) phase -= 2.0 * PI
            }

            // 10. Smart Dynamic Loudness (RMS envelope AGC toward ~0.20 RMS)
            if (normalizationEnabled) {
                val inst = (abs(left) + abs(right)) * 0.5f
                val coeff = if (inst > rmsEnv) envAttack else envRelease
                rmsEnv += coeff * (inst - rmsEnv)
                val targetGain = if (rmsEnv > 0.015f) (0.20f / rmsEnv).coerceIn(0.65f, 2.4f) else 1.0f
                agcGain += 0.0005f * (targetGain - agcGain)
                left *= agcGain
                right *= agcGain
            }

            val finalL = softClipFloat(left)
            val finalR = softClipFloat(right)
            if (isFloat) {
                outputBuffer.putFloat(finalL)
                outputBuffer.putFloat(finalR)
            } else {
                outputBuffer.putShort((finalL * 32767f).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort())
                outputBuffer.putShort((finalR * 32767f).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort())
            }
        }

        while (inputBuffer.hasRemaining()) {
            outputBuffer.put(inputBuffer.get())
        }
        outputBuffer.flip()
    }

    companion object {
        val EQ_FREQS = doubleArrayOf(31.0, 62.0, 125.0, 250.0, 500.0, 1000.0, 2000.0, 4000.0, 8000.0, 16000.0)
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

        fun setHighShelf(sr: Double, freq: Double, gainDb: Double, q: Double) {
            val a = 10.0.pow(gainDb / 40.0)
            val w0 = 2.0 * PI * freq / sr
            val cosW0 = cos(w0)
            val alpha = sin(w0) / (2.0 * q)
            val twoSqrtAAlpha = 2.0 * sqrt(a) * alpha
            val a0 = (a + 1.0) - (a - 1.0) * cosW0 + twoSqrtAAlpha
            b0 = (a * ((a + 1.0) + (a - 1.0) * cosW0 + twoSqrtAAlpha)) / a0
            b1 = (-2.0 * a * ((a - 1.0) + (a + 1.0) * cosW0)) / a0
            b2 = (a * ((a + 1.0) + (a - 1.0) * cosW0 - twoSqrtAAlpha)) / a0
            a1 = (2.0 * ((a - 1.0) - (a + 1.0) * cosW0)) / a0
            a2 = ((a + 1.0) - (a - 1.0) * cosW0 - twoSqrtAAlpha) / a0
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
