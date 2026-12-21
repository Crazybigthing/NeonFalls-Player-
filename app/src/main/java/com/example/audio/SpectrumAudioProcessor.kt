package com.example.audio

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import com.example.model.SpectrumFrame
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.nio.ByteBuffer
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Real-time Radix-2 Hann-windowed FFT Audio Spectrum & Beat Detector tapped directly
 * into ExoPlayer's decoded PCM output stream. Requires zero RECORD_AUDIO permission
 * and delivers genuine, beat-reactive frequency bars at 60fps across all devices.
 */
@UnstableApi
class SpectrumAudioProcessor : BaseAudioProcessor() {

    companion object {
        private const val FFT_SIZE = 512
        private const val BAR_COUNT = 36
        private const val WAVEFORM_POINTS = 64
        private const val MIN_UPDATE_INTERVAL_NS = 16_000_000L // ~60fps cap
    }

    private val _spectrumFlow = MutableStateFlow(SpectrumFrame())
    val spectrumFlow: StateFlow<SpectrumFrame> = _spectrumFlow.asStateFlow()

    private val hannWindow = DoubleArray(FFT_SIZE) { i ->
        0.5 * (1.0 - cos(2.0 * PI * i / (FFT_SIZE - 1)))
    }
    private val sampleRing = DoubleArray(FFT_SIZE)
    private var ringIndex = 0

    private val fftReal = DoubleArray(FFT_SIZE)
    private val fftImag = DoubleArray(FFT_SIZE)

    private val smoothedBars = FloatArray(BAR_COUNT)
    private val peakCaps = FloatArray(BAR_COUNT)
    private var smoothedBeat = 0f
    private var runningBassAvg = 0.08f
    private var lastEmitTimeNs = 0L

    override fun onConfigure(inputAudioFormat: AudioFormat): AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT) {
            return AudioFormat.NOT_SET
        }
        return inputAudioFormat
    }

    override fun onFlush() {
        resetVisuals()
    }

    override fun onReset() {
        resetVisuals()
    }

    fun resetVisuals() {
        sampleRing.fill(0.0)
        smoothedBars.fill(0f)
        peakCaps.fill(0f)
        smoothedBeat = 0f
        _spectrumFlow.value = SpectrumFrame(
            bars = FloatArray(BAR_COUNT),
            peaks = FloatArray(BAR_COUNT),
            waveform = FloatArray(WAVEFORM_POINTS),
            beatIntensity = 0f,
            isActive = false
        )
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return

        val startPosition = inputBuffer.position()
        val channels = inputAudioFormat.channelCount.coerceAtLeast(1)
        val frameSize = channels * 2
        val totalFrames = remaining / frameSize

        // Tap mono-summed PCM samples into ring buffer
        val step = (totalFrames / 128).coerceAtLeast(1)
        var frameIdx = 0
        while (frameIdx < totalFrames) {
            val byteOffset = startPosition + frameIdx * frameSize
            var monoSum = 0.0
            for (ch in 0 until channels) {
                val sample = inputBuffer.getShort(byteOffset + ch * 2)
                monoSum += sample / 32768.0
            }
            sampleRing[ringIndex] = monoSum / channels
            ringIndex = (ringIndex + 1) % FFT_SIZE
            frameIdx += step
        }

        val nowNs = System.nanoTime()
        if (nowNs - lastEmitTimeNs >= MIN_UPDATE_INTERVAL_NS) {
            lastEmitTimeNs = nowNs
            computeAndEmitSpectrum()
        }

        // Pass audio straight through untouched
        val out = replaceOutputBuffer(remaining)
        out.put(inputBuffer)
        out.flip()
    }

    private fun computeAndEmitSpectrum() {
        // Prepare windowed FFT buffer & downsampled waveform
        val waveform = FloatArray(WAVEFORM_POINTS)
        val waveStride = FFT_SIZE / WAVEFORM_POINTS
        for (i in 0 until FFT_SIZE) {
            val sample = sampleRing[(ringIndex + i) % FFT_SIZE]
            fftReal[i] = sample * hannWindow[i]
            fftImag[i] = 0.0
            if (i % waveStride == 0) {
                val wIdx = i / waveStride
                if (wIdx < WAVEFORM_POINTS) {
                    waveform[wIdx] = sample.toFloat().coerceIn(-1f, 1f)
                }
            }
        }

        fftInPlace(fftReal, fftImag)

        val halfSize = FFT_SIZE / 2
        val magnitudes = DoubleArray(halfSize)
        for (k in 1 until halfSize) {
            val re = fftReal[k]
            val im = fftImag[k]
            magnitudes[k] = sqrt(re * re + im * im) / (FFT_SIZE * 0.25)
        }

        // Map bins logarithmically across 36 neon bars
        val minBin = 1.0
        val maxBin = (halfSize - 1).toDouble()
        val logRatio = ln(maxBin / minBin)
        var subBassEnergy = 0f

        for (bar in 0 until BAR_COUNT) {
            val startF = minBin * kotlin.math.exp(logRatio * bar / BAR_COUNT)
            val endF = minBin * kotlin.math.exp(logRatio * (bar + 1) / BAR_COUNT)
            val binStart = startF.toInt().coerceIn(1, halfSize - 1)
            val binEnd = endF.toInt().coerceIn(binStart, halfSize - 1)

            var maxMag = 0.0
            for (b in binStart..binEnd) {
                if (magnitudes[b] > maxMag) maxMag = magnitudes[b]
            }

            // Perceptual weighting (boost subtle highs slightly so full spectrum dances vividly)
            val freqTilt = 1.0 + (bar.toDouble() / BAR_COUNT) * 0.95
            val dbScaled = (ln(1.0 + maxMag * freqTilt * 16.0) / ln(17.0)).toFloat().coerceIn(0f, 1f)

            // Smooth attack (fast) and decay (fluid)
            val prev = smoothedBars[bar]
            val next = if (dbScaled > prev) {
                prev + (dbScaled - prev) * 0.58f
            } else {
                (prev * 0.84f).coerceAtLeast(0f)
            }
            smoothedBars[bar] = next

            // Peak-hold gravity
            if (next >= peakCaps[bar]) {
                peakCaps[bar] = next
            } else {
                peakCaps[bar] = (peakCaps[bar] - 0.016f).coerceAtLeast(next)
            }

            if (bar < 6) {
                subBassEnergy += next
            }
        }

        val currentBass = subBassEnergy / 6f
        runningBassAvg = runningBassAvg * 0.94f + currentBass * 0.06f
        val beatSpike = ((currentBass - runningBassAvg * 0.85f) * 2.4f).coerceIn(0f, 1f)
        smoothedBeat = if (beatSpike > smoothedBeat) {
            smoothedBeat + (beatSpike - smoothedBeat) * 0.65f
        } else {
            (smoothedBeat * 0.86f).coerceAtLeast(0f)
        }

        _spectrumFlow.value = SpectrumFrame(
            bars = smoothedBars.copyOf(),
            peaks = peakCaps.copyOf(),
            waveform = waveform,
            beatIntensity = smoothedBeat,
            isActive = true
        )
    }

    private fun fftInPlace(real: DoubleArray, imag: DoubleArray) {
        val n = real.size
        var j = 0
        for (i in 1 until n) {
            var bit = n shr 1
            while (j and bit != 0) {
                j = j xor bit
                bit = bit shr 1
            }
            j = j xor bit
            if (i < j) {
                val tr = real[i]; real[i] = real[j]; real[j] = tr
                val ti = imag[i]; imag[i] = imag[j]; imag[j] = ti
            }
        }

        var len = 2
        while (len <= n) {
            val ang = -2.0 * PI / len
            val wLenRe = cos(ang)
            val wLenIm = sin(ang)
            var i = 0
            while (i < n) {
                var wRe = 1.0
                var wIm = 0.0
                val half = len shr 1
                for (k in 0 until half) {
                    val uRe = real[i + k]
                    val uIm = imag[i + k]
                    val vRe = real[i + k + half] * wRe - imag[i + k + half] * wIm
                    val vIm = real[i + k + half] * wIm + imag[i + k + half] * wRe
                    real[i + k] = uRe + vRe
                    imag[i + k] = uIm + vIm
                    real[i + k + half] = uRe - vRe
                    imag[i + k + half] = uIm - vIm
                    val nextWRe = wRe * wLenRe - wIm * wLenIm
                    wIm = wRe * wLenIm + wIm * wLenRe
                    wRe = nextWRe
                }
                i += len
            }
            len = len shl 1
        }
    }
}
