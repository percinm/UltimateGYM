package com.percin.ultimategym.notification

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.percin.ultimategym.shared.R

const val REST_CHANNEL_ID  = "rest_timer"
const val REST_NOTIF_ID    = 55
const val ACTION_REST_SKIP = "com.percin.ultimategym.REST_SKIP"
const val ACTION_REST_DONE = "com.percin.ultimategym.REST_DONE"

object RestStateHolder {
    var onSkipRest: (() -> Unit)? = null
}

object WorkoutRestService {

    private fun donePending(context: Context, flag: Int): PendingIntent? = PendingIntent.getBroadcast(
        context, 1,
        Intent(context, RestActionReceiver::class.java).apply { action = ACTION_REST_DONE },
        flag or PendingIntent.FLAG_IMMUTABLE
    )

    fun start(context: Context, restEndTimeMs: Long) {
        val isEn = context.isEnglish()
        createChannel(context, isEn)

        val skipPending = PendingIntent.getBroadcast(
            context, 0,
            Intent(context, RestActionReceiver::class.java).apply { action = ACTION_REST_SKIP },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val openPending = PendingIntent.getActivity(
            context, 0,
            context.packageManager.getLaunchIntentForPackage(context.packageName),
            PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, REST_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(if (isEn) "⏱ Rest Time" else "⏱ Dinlenme Süresi")
            .setContentIntent(openPending)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setShowWhen(true)
            .setWhen(restEndTimeMs)
            .setUsesChronometer(true)
            .setChronometerCountDown(true)
            .setSound(null)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .addAction(0, if (isEn) "⏭ Skip" else "⏭ Atla", skipPending)
            .build()

        context.getSystemService(NotificationManager::class.java)
            .notify(REST_NOTIF_ID, notification)

        donePending(context, PendingIntent.FLAG_UPDATE_CURRENT)?.let {
            context.getSystemService(AlarmManager::class.java).setAlarm(restEndTimeMs, it)
        }
    }

    fun stop(context: Context) {
        context.getSystemService(NotificationManager::class.java).cancel(REST_NOTIF_ID)

        donePending(context, PendingIntent.FLAG_NO_CREATE)?.let {
            context.getSystemService(AlarmManager::class.java).cancel(it)
        }
    }

    private fun createChannel(context: Context, isEn: Boolean = false) {
        val ch = NotificationChannel(
            REST_CHANNEL_ID,
            if (isEn) "Rest Timer" else "Dinlenme Zamanlayıcı",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = if (isEn) "Workout rest duration" else "Antrenman dinlenme süresi"
            setSound(null, null)
            lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
        }
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(ch)
    }
}

class RestActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            ACTION_REST_SKIP -> {
                RestStateHolder.onSkipRest?.invoke()
                WorkoutRestService.stop(context)
            }
            ACTION_REST_DONE -> {
                WorkoutRestService.stop(context)
            }
        }
    }
}