package com.percin.ultimategym.data

import com.percin.ultimategym.database.ProgramDay

/** Dinlenme gunleri ayri bir alanla degil, gun adiyla belirlenir. */
val ProgramDay.isRestDay: Boolean
    get() {
        val name = dayName.trim().lowercase()
        return name.contains("rest") || name.contains("off") || name.contains("dinlenme")
    }
