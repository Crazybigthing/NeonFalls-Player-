package com.example.audio

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import com.example.model.EqConstants
import java.nio.ByteBuffer
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.tanh

/**
 * Audiophile 10-band IIR Biquad Peaking Equalizer + Pre-Amp + Bass Shelf + Stereo Widener
 * running natively inside ExoPlayer's decoded PCM audio pipeline.
 * Works identically on every Android device and audio format (FLAC, MP3, WAV, OPUS, OGG, AAC, Streams).
 */
@UnstableApi
class TenBandEqAudioProcessor : BaseAudioProcessor() {

    private class BiquadState {
        var b0 = 1.0
        var b1 = 0.0
        var b2 = 0.0
        var a1 = 0.0
        var a2 = 0.0
        // Filter delay memory per channel (up to 8 channels supported)
        val x1 = DoubleArray(8)
        val x2 = DoubleArray(8)
        val y1 = DoubleArray(8)
        val y2 = DoubleArray(8)

        fun resetMemory() {
            x1.fill(0.0)
            x2.fill(0.0)
            y1.fill(0.0)
            y2.fill(0.0)
        }
    }

    @Volatile
    private var enabled: Boolean = true

    @Volatile
    private var preampLinear: Double = 1.0

    @Volatile
    private var stereoWidth: Double = 0.0

    @Volatile
    private var bassBoostDb: Float = 0f

    private val bandGainsDb = FloatArray(10) { 0f }
    private val filters = Array(10) { BiquadState() }
    private val bassShelf = BiquadState()
    private val lock = Any()
    private var currentSampleRate = 48000

    fun setEqEnabled(isEnabled: Boolean) {
        enabled = isEnabled
    }

    fun updateParameters(
        isEnabled: Boolean,
        gainsDb: List<Float>,
        preampDb: Float,
        bassBoost: Float,
        stereoWidthAmount: Float
    ) {
        synchronized(lock) {
            enabled = isEnabled
            preampLinear = 10.0.pow(preampDb.coerceIn(-12f, 12f) / 20.0)
            bassBoostDb = (bassBoost.coerceIn(0f, 1f) * 9.0f)
            stereoWidth = stereoWidthAmount.coerceIn(0f, 1f).toDouble()
            for (i in 0 until 10) {
                bandGainsDb[i] = gainsDb.getOrElse(i) { 0f }
                    .coerceIn(EqConstants.MIN_GAIN_DB, EqConstants.MAX_GAIN_DB)
            }
            recomputeCoefficientsLocked(currentSampleRate)
        }
    }

    override fun onConfigure(inputAudioFormat: AudioFormat): AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT) {
            return AudioFormat.NOT_SET
        }
        synchronized(lock) {
            currentSampleRate = inputAudioFormat.sampleRate.coerceAtLeast(8000)
            recomputeCoefficientsLocked(currentSampleRate)
        }
        return inputAudioFormat
    }

    override fun onFlush() {
        synchronized(lock) {
            filters.forEach { it.resetMemory() }
            bassShelf.resetMemory()
        }
    }

    override fun onReset() {
        onFlush()
    }

    private fun recomputeCoefficientsLocked(sampleRate: Int) {
        val sr = sampleRate.toDouble()
        for (i in 0 until 10) {
            val freq = EqConstants.BAND_FREQUENCIES_HZ[i].toDouble()
            val gainDb = bandGainsDb[i].toDouble()
            configurePeakingEq(filters[i], sr, freq, gainDb, q = 1.41)
        }
        configureLowShelf(bassShelf, sr, freq = 85.0, gainDb = bassBoostDb.toDouble())
    }

    private fun configurePeakingEq(
        filter: BiquadState,
        sampleRate: Double,
        freq: Double,
        gainDb: Double,
        q: Double
    ) {
        val safeFreq = freq.coerceAtMost(sampleRate * 0.45)
        if (kotlin.math.abs(gainDb) < 0.05) {
            filter.b0 = 1.0
            filter.b1 = 0.0
            filter.b2 = 0.0
            filter.a1 = 0.0
            filter.a2 = 0.0
            return
        }
        val a = 10.0.pow(gainDb / 40.0)
        val w0 = 2.0 * PI * safeFreq / sampleRate
        val cosW0 = cos(w0)
        val alpha = sin(w0) / (2.0 * q)

        val b0 = 1.0 + alpha * a
        val b1 = -2.0 * cosW0
        val b2 = 1.0 - alpha * a
        val a0 = 1.0 + alpha / a
        val a1 = -2.0 * cosW0
        val a2 = 1.0 - alpha / a

        filter.b0 = b0 / a0
        filter.b1 = b1 / a0
        filter.b2 = b2 / a0
        filter.a1 = a1 / a0
        filter.a2 = a2 / a0
    }

    private fun configureLowShelf(
        filter: BiquadState,
        sampleRate: Double,
        freq: Double,
        gainDb: Double
    ) {
        if (gainDb < 0.05) {
            filter.b0 = 1.0
            filter.b1 = 0.0
            filter.b2 = 0.0
            filter.a1 = 0.0
            filter.a2 = 0.0
            return
        }
        val a = 10.0.pow(gainDb / 40.0)
        val w0 = 2.0 * PI * freq.coerceAtMost(sampleRate * 0.4) / sampleRate
        val cosW0 = cos(w0)
        val sinW0 = sin(w0)
        val alpha = sinW0 / 2.0 * kotlin.math.sqrt(2.0)
        val twoSqrtAAlpha = 2.0 * kotlin.math.sqrt(a) * alpha

        val b0 = a * ((a + 1.0) - (a - 1.0) * cosW0 + twoSqrtAAlpha)
        val b1 = 2.0 * a * ((a - 1.0) - (a + 1.0) * cosW0)
        val b2 = a * ((a + 1.0) - (a - 1.0) * cosW0 - twoSqrtAAlpha)
        val a0 = (a + 1.0) + (a - 1.0) * cosW0 + twoSqrtAAlpha
        val a1 = -2.0 * ((a - 1.0) + (a + 1.0) * cosW0)
        val a2 = (a + 1.0) + (a - 1.0) * cosW0 - twoSqrtAAlpha

        filter.b0 = b0 / a0
        filter.b1 = b1 / a0
        filter.b2 = b2 / a0
        filter.a1 = a1 / a0
        filter.a2 = a2 / a0
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return

        val outputBuffer = replaceOutputBuffer(remaining)
        if (!enabled) {
            outputBuffer.put(inputBuffer)
            outputBuffer.flip()
            return
        }

        val channels = inputAudioFormat.channelCount.coerceIn(1, 8)
        val frameSize = channels * 2
        val frameCount = remaining / frameSize

        synchronized(lock) {
            val preamp = preampLinear
            val width = stereoWidth

            for (frame in 0 until frameCount) {
                val frameSamples = DoubleArray(channels)
                for (ch in 0 until channels) {
                    val sampleShort = inputBuffer.short
                    var x = (sampleShort / 32768.0) * preamp

                    // Process 10 peaking EQ bands
                    for (b in 0 until 10) {
                        val f = filters[b]
                        if (f.b0 != 1.0 || f.b1 != 0.0 || f.b2 != 0.0) {
                            val y = f.b0 * x + f.b1 * f.x1[ch] + f.b2 * f.x2[ch] -
                                f.a1 * f.y1[ch] - f.a2 * f.y2[ch]
                            f.x2[ch] = f.x1[ch]
                            f.x1[ch] = x
                            f.y2[ch] = f.y1[ch]
                            f.y1[ch] = y
                            x = y
                        }
                    }

                    // Process Bass Shelf
                    if (bassShelf.b0 != 1.0 || bassShelf.b1 != 0.0) {
                        val y = bassShelf.b0 * x + bassShelf.b1 * bassShelf.x1[ch] +
                            bassShelf.b2 * bassShelf.x2[ch] -
                            bassShelf.a1 * bassShelf.y1[ch] - bassShelf.a2 * bassShelf.y2[ch]
                        bassShelf.x2[ch] = bassShelf.x1[ch]
                        bassShelf.x1[ch] = x
                        bassShelf.y2[ch] = bassShelf.y1[ch]
                        bassShelf.y1[ch] = y
                        x = y
                    }
                    frameSamples[ch] = x
                }

                // Mid/Side Stereo Widening for 2-channel audio
                if (channels == 2 && width > 0.01) {
                    val mid = (frameSamples[0] + frameSamples[1]) * 0.5
                    val side = (frameSamples[0] - frameSamples[1]) * 0.5 * (1.0 + width * 0.85)
                    frameSamples[0] = mid + side
                    frameSamples[1] = mid - side
                }

                // Soft audiophile saturation limiter to prevent harsh digital clipping
                for (ch in 0 until channels) {
                    val s = frameSamples[ch]
                    val limited = if (kotlin.math.abs(s) > 0.92) {
                        tanh(s)
                    } else {
                        s
                    }
                    val outShort = (limited * 32767.0).toInt().coerceIn(-32768, 32767).toShort()
                    outputBuffer.putShort(outShort)
                }
            }

            // Copy any stray trailing bytes safely
            while (inputBuffer.hasRemaining()) {
                outputBuffer.put(inputBuffer.get())
            }
        }

        outputBuffer.flip()
    }
}
