package com.aesoltec.afrowebserv.data.network

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin

data class AcousticFeedbackProfile(
    val frequencyHz: Int,
    val intervalMs: Long,
    val pulseMs: Int,
    val cadenceLabel: String
)

/**
 * Pure-Kotlin PCM sine wave acoustic alignment beeper using AudioTrack.
 * Translates live dBm signal strength into continuous pitch (320-1360 Hz) and pulse rate
 * so tower/rooftop technicians can peak antenna azimuth/elevation by ear.
 */
class AcousticAlignmentBeeper {

    companion object {
        private const val SAMPLE_RATE = 22050

        fun profileForRssi(rssiDbm: Int, targetThresholdDbm: Int): AcousticFeedbackProfile {
            val normalized = ((rssiDbm + 95f) / 60f).coerceIn(0f, 1f)
            val freq = (320f + normalized * 1040f).roundToInt().coerceIn(320, 1400)
            return when {
                rssiDbm >= targetThresholdDbm -> AcousticFeedbackProfile(
                    frequencyHz = freq,
                    intervalMs = 150L,
                    pulseMs = 95,
                    cadenceLabel = "Verrouillé (cible atteinte)"
                )
                rssiDbm >= -65 -> AcousticFeedbackProfile(
                    frequencyHz = freq,
                    intervalMs = 260L,
                    pulseMs = 85,
                    cadenceLabel = "Rapide"
                )
                rssiDbm >= -76 -> AcousticFeedbackProfile(
                    frequencyHz = freq,
                    intervalMs = 460L,
                    pulseMs = 80,
                    cadenceLabel = "Moyen"
                )
                else -> AcousticFeedbackProfile(
                    frequencyHz = freq,
                    intervalMs = 780L,
                    pulseMs = 75,
                    cadenceLabel = "Lent"
                )
            }
        }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var loopJob: Job? = null

    @Volatile
    private var isEnabled: Boolean = false

    @Volatile
    private var currentRssiDbm: Int = -90

    @Volatile
    private var targetThresholdDbm: Int = -58

    @Volatile
    private var peakChimeEnabled: Boolean = true

    @Volatile
    private var hasSignalReading: Boolean = false

    fun updateState(
        enabled: Boolean,
        rssiDbm: Int?,
        targetThresholdDbm: Int,
        peakChimeEnabled: Boolean
    ) {
        this.targetThresholdDbm = targetThresholdDbm
        this.peakChimeEnabled = peakChimeEnabled
        if (rssiDbm != null) {
            this.currentRssiDbm = rssiDbm
            this.hasSignalReading = true
        } else {
            this.hasSignalReading = false
        }

        if (enabled && !this.isEnabled) {
            this.isEnabled = true
            startLoop()
        } else if (!enabled && this.isEnabled) {
            this.isEnabled = false
            stopLoop()
        }
    }

    fun playPeakChime() {
        if (!isEnabled || !peakChimeEnabled) return
        scope.launch {
            playTone(freqHz = 1046, durationMs = 65, amplitude = 0.45)
            delay(25)
            playTone(freqHz = 1396, durationMs = 110, amplitude = 0.52)
        }
    }

    private fun startLoop() {
        if (loopJob?.isActive == true) return
        loopJob = scope.launch {
            while (isActive && isEnabled) {
                if (!hasSignalReading) {
                    delay(250L)
                    continue
                }
                val profile = profileForRssi(currentRssiDbm, targetThresholdDbm)
                playTone(freqHz = profile.frequencyHz, durationMs = profile.pulseMs, amplitude = 0.42)
                val wait = (profile.intervalMs - profile.pulseMs).coerceAtLeast(50L)
                delay(wait)
            }
        }
    }

    private fun stopLoop() {
        loopJob?.cancel()
        loopJob = null
    }

    private fun playTone(freqHz: Int, durationMs: Int, amplitude: Double) {
        val sampleCount = ((SAMPLE_RATE * durationMs) / 1000).coerceAtLeast(160)
        val samples = ShortArray(sampleCount)
        val fadeSamples = (SAMPLE_RATE * 0.008).toInt().coerceIn(8, sampleCount / 3)
        val twoPiFreq = 2.0 * PI * freqHz / SAMPLE_RATE

        for (i in 0 until sampleCount) {
            val env = when {
                i < fadeSamples -> i.toDouble() / fadeSamples
                i > sampleCount - fadeSamples -> (sampleCount - i).toDouble() / fadeSamples
                else -> 1.0
            }
            val raw = sin(i * twoPiFreq) * amplitude * env
            samples[i] = (raw * Short.MAX_VALUE).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }

        var track: AudioTrack? = null
        try {
            val byteSize = samples.size * 2
            track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(SAMPLE_RATE)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setTransferMode(AudioTrack.MODE_STATIC)
                .setBufferSizeInBytes(byteSize)
                .build()

            track.write(samples, 0, samples.size)
            track.play()
            Thread.sleep(durationMs.toLong() + 12L)
        } catch (_: Exception) {
        } finally {
            runCatching {
                track?.stop()
                track?.release()
            }
        }
    }

    fun release() {
        isEnabled = false
        stopLoop()
        scope.cancel()
    }
}
