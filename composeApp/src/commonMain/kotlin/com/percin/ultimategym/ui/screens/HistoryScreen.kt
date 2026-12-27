package com.percin.ultimategym.ui.screens

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.percin.ultimategym.data.SupplementRepository
import com.percin.ultimategym.data.UltimateGymRepository
import com.percin.ultimategym.notification.NotificationScheduler
import kotlinx.datetime.*

/** Takvim ve bugunun takviyeleri. Bolumlerin durumu, kaydirinca kaybolmamasi icin listenin disinda tutulur. */
@Composable
fun HistoryScreen(
    repository: UltimateGymRepository?,
    supplementRepository: SupplementRepository?,
    scheduler: NotificationScheduler? = null
) {
    val calendar    = rememberCalendarState(repository, supplementRepository)
    val supplements = rememberSupplementsState(supplementRepository, scheduler)

    LazyColumn(modifier = Modifier.fillMaxSize()) {
        calendarItems(calendar)
        item { HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)) }
        supplementItems(supplements)
        item { Spacer(Modifier.height(80.dp)) }
    }

    CalendarDialogs(calendar, supplementRepository, supplements.all)
    SupplementDialogs(supplements)
}
