package com.sjserver.app

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import java.util.Locale
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

class SpideySoundEngine(context: Context) {
    private val prefs = context.getSharedPreferences("sj_app_prefs_v4", Context.MODE_PRIVATE)
    private val sampleRate = 22050
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var pendingSpeech: String? = null

    init {
        try {
            tts = TextToSpeech(context.applicationContext) { status ->
                if (status == TextToSpeech.SUCCESS) {
                    ttsReady = true
                    try {
                        val res = tts?.setLanguage(Locale("en", "IN"))
                        if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
                            tts?.language = Locale.US
                        }
                    } catch (_: Exception) { }
                    tts?.setSpeechRate(0.88f)
                    tts?.setPitch(1.02f)
                    pendingSpeech?.let { msg ->
                        pendingSpeech = null
                        Handler(Looper.getMainLooper()).postDelayed({ speakNow(msg) }, 450L)
                    }
                }
            }
        } catch (_: Exception) { }
    }

    var isEnabled: Boolean
        get() = prefs.getBoolean("sfx_enabled", AppConfig.SOUND_EFFECTS_DEFAULT)
        set(value) = prefs.edit().putBoolean("sfx_enabled", value).apply()

    var startupVoiceEnabled: Boolean
        get() = prefs.getBoolean("voice_enabled", AppConfig.STARTUP_VOICE_DEFAULT)
        set(value) = prefs.edit().putBoolean("voice_enabled", value).apply()

    var collectionVoiceEnabled: Boolean
        get() = prefs.getBoolean("col_voice_en", AppConfig.COLLECTION_VOICE_DEFAULT)
        set(value) = prefs.edit().putBoolean("col_voice_en", value).apply()

    fun speakStartup(text: String) {
        if (!startupVoiceEnabled) return
        if (ttsReady) {
            Handler(Looper.getMainLooper()).postDelayed({ speakNow(text) }, 550L)
        } else {
            pendingSpeech = text
        }
    }

    fun speakClear(text: String) {
        if (text.isBlank()) return
        if (ttsReady) speakNow(text) else pendingSpeech = text
    }

    private fun speakNow(text: String) {
        try {
            tts?.setSpeechRate(0.88f)
            tts?.setPitch(1.02f)
            tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "sj_tts_${System.currentTimeMillis()}")
        } catch (_: Exception) { }
    }

    fun release() {
        try { tts?.stop(); tts?.shutdown() } catch (_: Exception) { }
    }

    fun playWebShoot() {
        if (!isEnabled) return
        playAsync {
            val dur = 0.16
            val n = (sampleRate * dur).toInt()
            val pcm = ShortArray(n)
            var phase = 0.0
            for (i in 0 until n) {
                val t = i.toDouble() / sampleRate
                val env = if (t < 0.018) t / 0.018 else exp(-(t - 0.018) * 18.0)
                val freq = 340.0 + 920.0 * exp(-t * 15.0)
                phase += 2.0 * PI * freq / sampleRate
                val tone = sin(phase) * 0.45
                val noise = (Random.nextDouble() * 2.0 - 1.0) * 0.55 * exp(-t * 13.0)
                pcm[i] = ((tone + noise) * env * 21000.0).toInt().coerceIn(-32767, 32767).toShort()
            }
            pcm
        }
    }

    fun playSpiderSense() {
        if (!isEnabled) return
        playAsync {
            val dur = 0.30
            val n = (sampleRate * dur).toInt()
            val pcm = ShortArray(n)
            for (i in 0 until n) {
                val t = i.toDouble() / sampleRate
                val env = sin(PI * (t / dur))
                val f1 = 980.0 + 480.0 * (t / dur) + 45.0 * sin(2.0 * PI * 28.0 * t)
                val f2 = f1 * 1.48
                val s = (sin(2.0 * PI * f1 * t) * 0.5 + sin(2.0 * PI * f2 * t) * 0.35) * env
                pcm[i] = (s * 17000.0).toInt().coerceIn(-32767, 32767).toShort()
            }
            pcm
        }
    }

    fun playWebZip() {
        if (!isEnabled) return
        playAsync {
            val dur = 0.14
            val n = (sampleRate * dur).toInt()
            val pcm = ShortArray(n)
            var phase = 0.0
            for (i in 0 until n) {
                val t = i.toDouble() / sampleRate
                val env = exp(-t * 15.0)
                val freq = 900.0 - 520.0 * (t / dur)
                phase += 2.0 * PI * freq / sampleRate
                val s = (sin(phase) * 0.6 + (Random.nextDouble() * 2.0 - 1.0) * 0.25) * env
                pcm[i] = (s * 17000.0).toInt().coerceIn(-32767, 32767).toShort()
            }
            pcm
        }
    }

    fun playConnected() {
        if (!isEnabled) return
        playAsync {
            val notes = doubleArrayOf(523.25, 659.25, 783.99, 1046.50)
            val noteDur = 0.075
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
                    val s = sin(2.0 * PI * f * t) * exp(-t * 10.0)
                    pcm[pos] = (s * 16500.0).toInt().coerceIn(-32767, 32767).toShort()
                }
            }
            pcm
        }
    }

    fun playError() {
        if (!isEnabled) return
        playAsync {
            val dur = 0.20
            val n = (sampleRate * dur).toInt()
            val pcm = ShortArray(n)
            for (i in 0 until n) {
                val t = i.toDouble() / sampleRate
                val s = sin(2.0 * PI * (190.0 - 60.0 * (t / dur)) * t) * exp(-t * 9.0)
                pcm[i] = (s * 19000.0).toInt().coerceIn(-32767, 32767).toShort()
            }
            pcm
        }
    }

    private fun playAsync(builder: () -> ShortArray) {
        Thread {
            try {
                val pcm = builder()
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
                    .setBufferSizeInBytes(pcm.size * 2)
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .build()
                track.write(pcm, 0, pcm.size)
                track.play()
                Thread.sleep(((pcm.size.toDouble() / sampleRate) * 1000).toLong() + 50)
                track.stop()
                track.release()
            } catch (_: Exception) { }
        }.start()
    }
}
