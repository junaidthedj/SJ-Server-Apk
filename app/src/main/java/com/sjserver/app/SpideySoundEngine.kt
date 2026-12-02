package com.sjserver.app

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

class SpideySoundEngine(context: Context) {
    private val prefs = context.getSharedPreferences("sj_app_prefs_v2", Context.MODE_PRIVATE)
    private val sampleRate = 22050

    var isEnabled: Boolean
        get() = prefs.getBoolean("sfx_enabled", AppConfig.SOUND_EFFECTS_DEFAULT)
        set(value) = prefs.edit().putBoolean("sfx_enabled", value).apply()

    fun playWebShoot() {
        if (!isEnabled) return
        playAsync {
            val dur = 0.19
            val n = (sampleRate * dur).toInt()
            val pcm = ShortArray(n)
            var phase = 0.0
            for (i in 0 until n) {
                val t = i.toDouble() / sampleRate
                // Mechanical click + pressurized air whoosh + silk snap
                val env = if (t < 0.02) t / 0.02 else exp(-(t - 0.02) * 16.0)
                val freq = 320.0 + 900.0 * exp(-t * 14.0)
                phase += 2.0 * PI * freq / sampleRate
                val tone = sin(phase) * 0.45
                val noise = (Random.nextDouble() * 2.0 - 1.0) * 0.55 * exp(-t * 12.0)
                val sample = ((tone + noise) * env * 22000.0).toInt().coerceIn(-32767, 32767)
                pcm[i] = sample.toShort()
            }
            pcm
        }
    }

    fun playSpiderSense() {
        if (!isEnabled) return
        playAsync {
            val dur = 0.36
            val n = (sampleRate * dur).toInt()
            val pcm = ShortArray(n)
            for (i in 0 until n) {
                val t = i.toDouble() / sampleRate
                val env = sin(PI * (t / dur))
                val f1 = 980.0 + 480.0 * (t / dur) + 45.0 * sin(2.0 * PI * 28.0 * t)
                val f2 = f1 * 1.48
                val s = (sin(2.0 * PI * f1 * t) * 0.5 + sin(2.0 * PI * f2 * t) * 0.35) * env
                pcm[i] = (s * 18000.0).toInt().coerceIn(-32767, 32767).toShort()
            }
            pcm
        }
    }

    fun playWebZip() {
        if (!isEnabled) return
        playAsync {
            val dur = 0.16
            val n = (sampleRate * dur).toInt()
            val pcm = ShortArray(n)
            var phase = 0.0
            for (i in 0 until n) {
                val t = i.toDouble() / sampleRate
                val env = exp(-t * 14.0)
                val freq = 900.0 - 520.0 * (t / dur)
                phase += 2.0 * PI * freq / sampleRate
                val s = (sin(phase) * 0.6 + (Random.nextDouble() * 2.0 - 1.0) * 0.25) * env
                pcm[i] = (s * 18000.0).toInt().coerceIn(-32767, 32767).toShort()
            }
            pcm
        }
    }

    fun playConnected() {
        if (!isEnabled) return
        playAsync {
            val notes = doubleArrayOf(523.25, 659.25, 783.99, 1046.50)
            val noteDur = 0.085
            val total = (sampleRate * noteDur * notes.size).toInt()
            val pcm = ShortArray(total)
            for (idx in notes.indices) {
                val f = notes[idx]
                val start = (idx * noteDur * sampleRate).toInt()
                val len = (noteDur * sampleRate).toInt()
                for (i in 0 until len) {
                    val pos = start + i
                    if (pos >= total) break
                    val t = i.toDouble() / sampleRate
                    val env = exp(-t * 10.0)
                    val s = sin(2.0 * PI * f * t) * env
                    pcm[pos] = (s * 17000.0).toInt().coerceIn(-32767, 32767).toShort()
                }
            }
            pcm
        }
    }

    fun playError() {
        if (!isEnabled) return
        playAsync {
            val dur = 0.22
            val n = (sampleRate * dur).toInt()
            val pcm = ShortArray(n)
            for (i in 0 until n) {
                val t = i.toDouble() / sampleRate
                val env = exp(-t * 9.0)
                val f = 190.0 - 60.0 * (t / dur)
                val s = sin(2.0 * PI * f * t) * env
                pcm[i] = (s * 20000.0).toInt().coerceIn(-32767, 32767).toShort()
            }
            pcm
        }
    }

    private fun playAsync(builder: () -> ShortArray) {
        Thread {
            try {
                val pcm = builder()
                val bufSize = pcm.size * 2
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
                            .setSampleRate(sampleRate)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setBufferSizeInBytes(bufSize)
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .build()
                track.write(pcm, 0, pcm.size)
                track.play()
                Thread.sleep(((pcm.size.toDouble() / sampleRate) * 1000).toLong() + 60)
                track.stop()
                track.release()
            } catch (_: Exception) { }
        }.start()
    }
}
