package com.percin.ultimategym.audio

import android.content.Context
import android.media.AudioManager
import android.media.ToneGenerator
import java.lang.ref.WeakReference

class AndroidAudioPlayer(private val context: Context) : AudioPlayer {

    private val toneGenerator = ToneGenerator(AudioManager.STREAM_MUSIC, 100)

    override fun playSound() {
        toneGenerator.startTone(ToneGenerator.TONE_CDMA_ALERT_CALL_GUARD, 300)
    }
}

object AudioPlayerProvider {
    private var contextRef: WeakReference<Context>? = null

    var context: Context
        get() = contextRef?.get() ?: error("Context not initialized")
        set(value) { contextRef = WeakReference(value.applicationContext) }
}

actual fun getAudioPlayer(): AudioPlayer = AndroidAudioPlayer(AudioPlayerProvider.context)