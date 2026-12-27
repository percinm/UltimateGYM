package com.percin.ultimategym.audio

import kotlinx.cinterop.ExperimentalForeignApi
import platform.AVFAudio.*
import platform.AudioToolbox.AudioServicesPlaySystemSound
import platform.darwin.DISPATCH_TIME_NOW
import platform.darwin.dispatch_after
import platform.darwin.dispatch_get_main_queue
import platform.darwin.dispatch_time

class IOSAudioPlayer : AudioPlayer {

    @OptIn(ExperimentalForeignApi::class)
    override fun playSound() {
        val session = AVAudioSession.sharedInstance()

        try {
            session.setCategory(
                AVAudioSessionCategoryPlayback,
                withOptions = AVAudioSessionCategoryOptionDuckOthers,
                error = null
            )
            session.setActive(true, error = null)
        } catch (e: Exception) { }

        AudioServicesPlaySystemSound(1057u)

        dispatch_after(
            dispatch_time(DISPATCH_TIME_NOW, 500_000_000L),
            dispatch_get_main_queue()
        ) {
            try {
                session.setActive(
                    false,
                    withOptions = AVAudioSessionSetActiveOptionNotifyOthersOnDeactivation,
                    error = null
                )
            } catch (e: Exception) { }
        }
    }
}

actual fun getAudioPlayer(): AudioPlayer = IOSAudioPlayer()