package com.onevoice.app.voice

import android.content.Context
import android.os.Build
import android.os.Bundle
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.util.Locale
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean

class SpeechOut(context: Context) : TextToSpeech.OnInitListener {
    private val appContext = context.applicationContext
    private val tts = TextToSpeech(appContext, this)
    private val ready = AtomicBoolean(false)
    private var rate = 1.0f

    var onSpeakingChanged: ((Boolean) -> Unit)? = null

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            tts.language = Locale("en", "IN")
            tts.setSpeechRate(rate)
            tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {
                    onSpeakingChanged?.invoke(true)
                }

                override fun onDone(utteranceId: String?) {
                    onSpeakingChanged?.invoke(false)
                }

                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {
                    onSpeakingChanged?.invoke(false)
                }
            })
            ready.set(true)
        }
    }

    fun speak(text: String) {
        if (!ready.get()) return
        val id = UUID.randomUUID().toString()
        val params = Bundle()
        tts.speak(text, TextToSpeech.QUEUE_FLUSH, params, id)
    }

    fun stop() {
        tts.stop()
        onSpeakingChanged?.invoke(false)
    }

    fun slower() {
        rate = (rate - 0.15f).coerceAtLeast(0.6f)
        tts.setSpeechRate(rate)
    }

    fun vibrate(kind: VibKind = VibKind.DONE) {
        val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val manager = appContext.getSystemService(VibratorManager::class.java)
            manager?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            appContext.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        } ?: return

        if (!vibrator.hasVibrator()) return
        val pattern = when (kind) {
            VibKind.START -> longArrayOf(0, 40)
            VibKind.DONE -> longArrayOf(0, 30, 40, 30)
            VibKind.WARN -> longArrayOf(0, 80, 60, 80, 60, 120)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            vibrator.vibrate(VibrationEffect.createWaveform(pattern, -1))
        } else {
            @Suppress("DEPRECATION")
            vibrator.vibrate(pattern, -1)
        }
    }

    fun shutdown() {
        tts.stop()
        tts.shutdown()
    }

    enum class VibKind { START, DONE, WARN }
}
