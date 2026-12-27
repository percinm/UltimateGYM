package com.percin.ultimategym.audio

interface AudioPlayer {
    fun playSound()
}

expect fun getAudioPlayer(): AudioPlayer