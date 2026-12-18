package com.bubbleblast.game.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import com.bubbleblast.game.data.ProgressStore
import java.util.concurrent.Executors
import kotlin.math.PI
import kotlin.math.sin

class SoundEngine(context: Context, private val store: ProgressStore) {
    private val appContext = context.applicationContext
    private val executor = Executors.newSingleThreadExecutor()

    fun playClick() {
        if (!store.soundEnabled) return
        executor.execute {
            playSync(1060.0, 460.0, 28, 0.14)
            playSync(240.0, 95.0, 32, 0.12)
        }
    }

    fun playSwap() {
        if (!store.soundEnabled) return
        playTone(startFreq = 420.0, endFreq = 760.0, durationMs = 60, gain = 0.16)
    }

    fun playShoot() {
        if (!store.soundEnabled) return
        executor.execute {
            playSync(165.0, 58.0, 65, 0.24)
            playSync(310.0, 760.0, 80, 0.22)
        }
    }

    fun playBounce() {
        if (!store.soundEnabled) return
        playTone(startFreq = 720.0, endFreq = 490.0, durationMs = 52, gain = 0.15)
    }

    fun playSnap() {
        if (!store.soundEnabled) return
        playTone(startFreq = 340.0, endFreq = 195.0, durationMs = 45, gain = 0.14)
    }

    fun playPop(combo: Int = 1) {
        if (!store.soundEnabled) return
        val base = (440.0 + (combo - 1).coerceAtMost(8) * 58.0)
        playTone(startFreq = base, endFreq = base * 1.5, durationMs = 88, gain = 0.28)
    }

    fun playBlast() {
        if (!store.soundEnabled) return
        playTone(startFreq = 180.0, endFreq = 52.0, durationMs = 210, gain = 0.36)
    }

    fun playWin() {
        if (!store.soundEnabled) return
        executor.execute {
            playSync(523.25, 523.25, 90, 0.25)
            playSync(659.25, 659.25, 90, 0.25)
            playSync(783.99, 1046.50, 180, 0.30)
        }
    }

    fun playGameOver() {
        if (!store.soundEnabled) return
        executor.execute {
            playSync(392.0, 311.13, 140, 0.24)
            playSync(293.66, 196.0, 220, 0.26)
        }
    }

    fun vibrate(durationMs: Long = 24L) {
        if (!store.vibrationEnabled) return
        runCatching {
            val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val mgr = appContext.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                mgr?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                appContext.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
            if (vibrator?.hasVibrator() == true) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    vibrator.vibrate(
                        VibrationEffect.createOneShot(durationMs, VibrationEffect.DEFAULT_AMPLITUDE)
                    )
                } else {
                    @Suppress("DEPRECATION")
                    vibrator.vibrate(durationMs)
                }
            }
        }
    }

    private fun playTone(startFreq: Double, endFreq: Double, durationMs: Int, gain: Double) {
        executor.execute {
            playSync(startFreq, endFreq, durationMs, gain)
        }
    }

    private fun playSync(startFreq: Double, endFreq: Double, durationMs: Int, gain: Double) {
        runCatching {
            val sampleRate = 22050
            val count = (sampleRate * durationMs) / 1000
            if (count <= 0) return
            val samples = ShortArray(count)
            var phase = 0.0
            for (i in 0 until count) {
                val t = i.toDouble() / count
                val freq = startFreq + (endFreq - startFreq) * t
                val envelope = (1.0 - t) * (if (i < count / 10) i / (count / 10.0) else 1.0)
                phase += 2.0 * PI * freq / sampleRate
                samples[i] = (sin(phase) * envelope * gain * Short.MAX_VALUE).toInt().toShort()
            }

            val track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_GAME)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(sampleRate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setTransferMode(AudioTrack.MODE_STATIC)
                .setBufferSizeInBytes(samples.size * 2)
                .build()

            track.write(samples, 0, samples.size)
            track.play()
            Thread.sleep(durationMs.toLong() + 10L)
            track.stop()
            track.release()
        }
    }
}
