package com.studysetu.app.feedback

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.compose.runtime.staticCompositionLocalOf
import java.util.concurrent.Executors
import kotlin.math.PI
import kotlin.math.sin

/**
 * Lightweight offline sound effects & haptic feedback controller for StudySetu v17.
 * Synthesizes clean PCM chimes/clicks/buzzes with zero bundled audio files and fails safely
 * in headless/Robolectric environments.
 */
interface StudyFeedbackController {
    fun playTap()
    fun playSuccess()
    fun playError()
    fun playAttendanceMark()
    fun playQuizAnswer(isCorrect: Boolean)
}

object NoOpStudyFeedback : StudyFeedbackController {
    override fun playTap() = Unit
    override fun playSuccess() = Unit
    override fun playError() = Unit
    override fun playAttendanceMark() = Unit
    override fun playQuizAnswer(isCorrect: Boolean) = Unit
}

val LocalStudyFeedback = staticCompositionLocalOf<StudyFeedbackController> { NoOpStudyFeedback }

enum class FeedbackTone(val frequenciesHz: DoubleArray, val durationsMs: IntArray, val amplitude: Double) {
    TAP(doubleArrayOf(820.0), intArrayOf(22), 0.14),
    SUCCESS(doubleArrayOf(587.33, 880.0), intArrayOf(55, 110), 0.20),
    ERROR(doubleArrayOf(220.0, 175.0), intArrayOf(75, 115), 0.20)
}

class StudyFeedbackManager(
    context: Context,
    private val isSoundEnabled: () -> Boolean,
    private val isHapticsEnabled: () -> Boolean
) : StudyFeedbackController {

    private val appContext = context.applicationContext
    private val audioExecutor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "StudyFeedbackAudio").apply { isDaemon = true }
    }

    override fun playTap() {
        vibrateTap()
        playToneAsync(FeedbackTone.TAP)
    }

    override fun playSuccess() {
        vibrateSuccess()
        playToneAsync(FeedbackTone.SUCCESS)
    }

    override fun playError() {
        vibrateError()
        playToneAsync(FeedbackTone.ERROR)
    }

    override fun playAttendanceMark() {
        vibrateSuccess()
        playToneAsync(FeedbackTone.SUCCESS)
    }

    override fun playQuizAnswer(isCorrect: Boolean) {
        if (isCorrect) {
            playSuccess()
        } else {
            playError()
        }
    }

    private fun vibrateTap() {
        if (!isHapticsEnabled()) return
        runCatching {
            val vibrator = obtainVibrator() ?: return
            if (!vibrator.hasVibrator()) return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                vibrator.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_TICK))
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator.vibrate(VibrationEffect.createOneShot(18L, 80))
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(18L)
            }
        }
    }

    private fun vibrateSuccess() {
        if (!isHapticsEnabled()) return
        runCatching {
            val vibrator = obtainVibrator() ?: return
            if (!vibrator.hasVibrator()) return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator.vibrate(
                    VibrationEffect.createWaveform(
                        longArrayOf(0L, 28L, 45L, 42L),
                        intArrayOf(0, 120, 0, 180),
                        -1
                    )
                )
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(longArrayOf(0L, 28L, 45L, 42L), -1)
            }
        }
    }

    private fun vibrateError() {
        if (!isHapticsEnabled()) return
        runCatching {
            val vibrator = obtainVibrator() ?: return
            if (!vibrator.hasVibrator()) return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator.vibrate(
                    VibrationEffect.createWaveform(
                        longArrayOf(0L, 65L, 40L, 85L),
                        intArrayOf(0, 210, 0, 230),
                        -1
                    )
                )
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(longArrayOf(0L, 65L, 40L, 85L), -1)
            }
        }
    }

    private fun obtainVibrator(): Vibrator? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            appContext.getSystemService(VibratorManager::class.java)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            appContext.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }

    private fun playToneAsync(tone: FeedbackTone) {
        if (!isSoundEnabled()) return
        audioExecutor.execute {
            runCatching {
                val samples = synthesizePcm16(tone, SAMPLE_RATE_HZ)
                val byteCount = samples.size * 2
                val track = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(SAMPLE_RATE_HZ)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .setBufferSizeInBytes(byteCount.coerceAtLeast(1024))
                    .build()
                track.write(samples, 0, samples.size)
                track.play()
                val totalMs = tone.durationsMs.sum().toLong() + 40L
                Thread.sleep(totalMs)
                track.stop()
                track.release()
            }
        }
    }

    companion object {
        const val SAMPLE_RATE_HZ = 22_050

        /** Pure Kotlin PCM-16 tone synthesizer (unit-testable without Android audio hardware). */
        fun synthesizePcm16(tone: FeedbackTone, sampleRateHz: Int = SAMPLE_RATE_HZ): ShortArray {
            val totalSamples = tone.durationsMs.sumOf { (sampleRateHz * it) / 1000 }
            val out = ShortArray(totalSamples)
            var offset = 0
            for (i in tone.frequenciesHz.indices) {
                val freq = tone.frequenciesHz[i]
                val segLen = (sampleRateHz * tone.durationsMs[i]) / 1000
                val fadeLen = (segLen / 5).coerceAtLeast(1)
                for (n in 0 until segLen) {
                    val env = when {
                        n < fadeLen -> n.toDouble() / fadeLen
                        n > segLen - fadeLen -> (segLen - n).toDouble() / fadeLen
                        else -> 1.0
                    }
                    val value = sin(2.0 * PI * freq * n / sampleRateHz) * env * tone.amplitude
                    out[offset + n] = (value * Short.MAX_VALUE).toInt()
                        .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
                }
                offset += segLen
            }
            return out
        }
    }
}
