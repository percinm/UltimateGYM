package com.percin.ultimategym

import android.Manifest
import android.app.AlarmManager
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import com.percin.ultimategym.audio.AudioPlayerProvider
import com.percin.ultimategym.data.AppSettings
import com.percin.ultimategym.data.backup.FileSharingHandler
import com.percin.ultimategym.database.AndroidDatabaseDriverFactory
import com.percin.ultimategym.health.HeartRateReader
import com.percin.ultimategym.notification.NotificationScheduler
import com.percin.ultimategym.notification.WorkoutNotificationManager
import com.percin.ultimategym.util.appContext

private const val PREF_EXACT_ALARM_ASKED = "exact_alarm_asked"

class MainActivity : ComponentActivity() {

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) {}

    private val healthPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {}

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED
            ) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val healthPermission = "android.permission.health.READ_HEART_RATE"
            if (ContextCompat.checkSelfPermission(this, healthPermission)
                != PackageManager.PERMISSION_GRANTED
            ) {
                healthPermissionLauncher.launch(arrayOf(healthPermission))
            }
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val alarmManager = getSystemService(AlarmManager::class.java)
            val prefs        = getPreferences(MODE_PRIVATE)
            val alreadyAsked = prefs.getBoolean(PREF_EXACT_ALARM_ASKED, false)
            if (!alarmManager.canScheduleExactAlarms() && !alreadyAsked) {
                prefs.edit { putBoolean(PREF_EXACT_ALARM_ASKED, true) }
                startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM))
            }
        }

        AudioPlayerProvider.context = applicationContext
        appContext = applicationContext
        val scheduler   = NotificationScheduler(applicationContext)
        val notifManager = WorkoutNotificationManager(applicationContext)
        val appSettings  = AppSettings(applicationContext)
        val fileSharingHandler  = FileSharingHandler(applicationContext, this)
        val heartRateReader = HeartRateReader(applicationContext)

        // setContent disinda: her recomposition'da yeni repository'ler kurulmasin.
        val driverFactory   = AndroidDatabaseDriverFactory(applicationContext)

        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                val lang = remember { appSettings.getLanguage() }
                val isEn = lang == "en"

                val exitTitle   = if (isEn) "Exit"                            else "Çıkış"
                val exitMessage = if (isEn) "Are you sure you want to exit?"  else "Uygulamadan çıkmak istiyor musunuz?"
                val yes         = if (isEn) "Yes"                             else "Evet"
                val no          = if (isEn) "No"                              else "Hayır"


                var showExitDialog by remember { mutableStateOf(false) }

                BackHandler { showExitDialog = true }

                if (showExitDialog) {
                    AlertDialog(
                        onDismissRequest = { showExitDialog = false },
                        title            = { Text(exitTitle) },
                        text             = { Text(exitMessage) },
                        confirmButton    = { TextButton(onClick = { finish() }) { Text(yes) } },
                        dismissButton    = { TextButton(onClick = { showExitDialog = false }) { Text(no) } }
                    )
                }

                App(
                    driverFactory       = driverFactory,
                    scheduler           = scheduler,
                    notificationManager = notifManager,
                    appSettings         = appSettings,
                    fileSharingHandler  = fileSharingHandler,
                    heartRateReader = heartRateReader
                )
            }
        }
    }
}
