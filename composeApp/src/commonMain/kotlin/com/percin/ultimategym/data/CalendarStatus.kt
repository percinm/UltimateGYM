package com.percin.ultimategym.data

/** CalendarEntry.status sutununun degerleri. Veritabaninda sayi olarak durur, degistirilmemeli. */
object CalendarStatus {
    const val PLANNED   = 0L
    const val COMPLETED = 1L
    /** Atlanan gun; antrenmani ertesi gune kayar. */
    const val SKIPPED   = 2L
}
