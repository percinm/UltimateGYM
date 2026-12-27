package com.percin.ultimategym

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffold
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.percin.ultimategym.audio.getAudioPlayer
import com.percin.ultimategym.data.AppSettings
import com.percin.ultimategym.data.ObservableAppSettings
import com.percin.ultimategym.data.StatsRepository
import com.percin.ultimategym.data.SupplementRepository
import com.percin.ultimategym.data.UltimateGymRepository
import com.percin.ultimategym.data.backup.FileSharingHandler
import com.percin.ultimategym.database.DatabaseDriverFactory
import com.percin.ultimategym.database.UGDatabase
import com.percin.ultimategym.health.HeartRateReader
import com.percin.ultimategym.i18n.EnglishStrings
import com.percin.ultimategym.i18n.LocalStrings
import com.percin.ultimategym.i18n.TurkishStrings
import com.percin.ultimategym.notification.NotificationScheduler
import com.percin.ultimategym.notification.WorkoutNotificationManager
import com.percin.ultimategym.ui.screens.*
import com.percin.ultimategym.ui.theme.AppDarkColorScheme
import com.percin.ultimategym.ui.theme.AppLightColorScheme
import kotlin.time.Clock
import com.percin.ultimategym.util.todayDate

enum class AppScreen(val icon: ImageVector) {
    Workout(Icons.Default.PlayArrow),
    Programs(Icons.AutoMirrored.Filled.List),
    History(Icons.Default.DateRange),
    Stats(Icons.Default.BarChart),
    Settings(Icons.Default.Settings)
}

@Composable
fun App(
    driverFactory: DatabaseDriverFactory? = null,
    scheduler: NotificationScheduler? = null,
    markTakenSuppId: Long = -1L,
    markTakenTimeOfDay: String = "",
    notificationManager: WorkoutNotificationManager? = null,
    appSettings: AppSettings,
    fileSharingHandler: FileSharingHandler? = null,
    heartRateReader: HeartRateReader? = null
) {
    val obs = remember { ObservableAppSettings(appSettings) }
    val darkTheme = when (obs.theme) {
        "dark" -> true
        "light" -> false
        else -> isSystemInDarkTheme()
    }

    MaterialTheme(colorScheme = if (darkTheme) AppDarkColorScheme else AppLightColorScheme) {
        Surface(color = MaterialTheme.colorScheme.background) {

            val strings = if (obs.language == "en") EnglishStrings else TurkishStrings
            CompositionLocalProvider(LocalStrings provides strings) {

                val dependencies = remember(driverFactory) {
                    val driver = driverFactory?.createDriver()
                    val db = driver?.let { UGDatabase(it) }
                    if (db != null) Triple(
                        UltimateGymRepository(db),
                        SupplementRepository(db),
                        StatsRepository(db)
                    ) else null
                }

                val scope = rememberCoroutineScope()
                val audioPlayer = remember { getAudioPlayer() }
                val workoutState =
                    remember { WorkoutState(scope, audioPlayer, notificationManager, appSettings, heartRateReader) }

                LaunchedEffect(markTakenSuppId, markTakenTimeOfDay) {
                    if (markTakenSuppId != -1L && markTakenTimeOfDay.isNotBlank()) {
                        val suppRepo = dependencies?.second
                        val now = Clock.System.now().toEpochMilliseconds()
                        suppRepo?.markTakenFromReminder(markTakenSuppId, todayDate().toString(), markTakenTimeOfDay, now)
                    }
                }

                var currentScreen by remember { mutableStateOf(AppScreen.Workout) }

                val s = LocalStrings.current

                NavigationSuiteScaffold(
                    navigationSuiteItems = {
                        val screenLabels = listOf(
                            s.navWorkout, s.navPrograms, s.navHistory, s.navStats, s.navSettings
                        )
                        AppScreen.entries.forEachIndexed { index, screen ->
                            item(
                                selected = currentScreen == screen,
                                onClick  = { if (currentScreen != screen) currentScreen = screen },
                                icon     = { Icon(screen.icon, contentDescription = null) },
                                label    = { Text(screenLabels[index]) }
                            )
                        }
                    }
                ) {
                    AnimatedContent(
                        targetState = currentScreen,
                        transitionSpec = {
                            fadeIn(animationSpec = tween(150)) togetherWith fadeOut(animationSpec = tween(150))
                        },
                        modifier = Modifier.fillMaxSize()
                    ) { targetScreen ->
                        Box(modifier = Modifier.fillMaxSize().padding(top = 24.dp)) {
                            if (dependencies == null) {
                                CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                            } else {
                                val (gymRepo, suppRepo, statsRepo) = dependencies

                                when (targetScreen) {
                                    AppScreen.Workout ->
                                        WorkoutScreen(gymRepo, workoutState)

                                    AppScreen.Programs ->
                                        ProgramsScreen(gymRepo, fileSharingHandler, scheduler)

                                    AppScreen.History ->
                                        HistoryScreen(
                                            repository = gymRepo,
                                            supplementRepository = suppRepo,
                                            scheduler = scheduler
                                        )

                                    AppScreen.Stats ->
                                        StatsScreen(statsRepo)

                                    AppScreen.Settings ->
                                        SettingsScreen(obs)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}