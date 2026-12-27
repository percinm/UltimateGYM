package com.percin.ultimategym.notification

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.content.edit
import com.percin.ultimategym.shared.R
import com.percin.ultimategym.data.SupplementRepository
import com.percin.ultimategym.database.AndroidDatabaseDriverFactory
import com.percin.ultimategym.database.UGDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.util.*
import kotlin.time.Clock
import com.percin.ultimategym.util.todayDate

const val CHANNEL_ID        = "supplement_reminders"
const val EXTRA_TITLE       = "notif_title"
const val EXTRA_BODY        = "notif_body"
const val EXTRA_ID          = "notif_id"
const val EXTRA_HOUR        = "notif_hour"
const val EXTRA_MINUTE      = "notif_minute"
const val EXTRA_SUPP_ID     = "notif_supp_id"
const val EXTRA_TIME_OF_DAY = "notif_time_of_day"
const val EXTRA_INTERVAL    = "notif_interval"
const val EXTRA_TRIGGER_AT  = "notif_trigger_at"
const val ACTION_MARK_TAKEN = "com.percin.ultimategym.MARK_TAKEN"
const val ACTION_MARK_TAKEN_SHIFT = "com.percin.ultimategym.MARK_TAKEN_SHIFT"

actual class NotificationScheduler(private val context: Context) {

    init { createChannel() }

    private fun createChannel() {
        val isEn = context.isEnglish()
        val channel = NotificationChannel(
            CHANNEL_ID,
            if (isEn) "Supplement Reminders" else "Takviye Hatırlatıcıları",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = if (isEn) "Daily supplement dose reminders" else "Günlük takviye doz hatırlatıcıları"
            enableLights(true)
            enableVibration(true)
        }
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    actual fun requestPermission() {}

    actual fun scheduleDailyReminder(
        id       : Int,
        title    : String,
        body     : String,
        hour     : Int,
        minute   : Int,
        suppId   : Long,
        timeOfDay: String,
        interval : Int,
        triggerAtMs: Long?
    ) {
        val alarmManager = context.getSystemService(AlarmManager::class.java)
        val triggerMs = triggerAtMs?.takeIf { it > System.currentTimeMillis() + 5_000L }
            ?: nextTriggerMs(hour, minute, interval)
        val intent = Intent(context, ReminderReceiver::class.java).apply {
            putExtra(EXTRA_TRIGGER_AT,  triggerMs)
            putExtra(EXTRA_TITLE,       title)
            putExtra(EXTRA_BODY,        body)
            putExtra(EXTRA_ID,          id)
            putExtra(EXTRA_HOUR,        hour)
            putExtra(EXTRA_MINUTE,      minute)
            putExtra(EXTRA_SUPP_ID,     suppId)
            putExtra(EXTRA_TIME_OF_DAY, timeOfDay)
            putExtra(EXTRA_INTERVAL,    interval)
        }
        val pending = PendingIntent.getBroadcast(context, id, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

        alarmManager.setAlarm(triggerMs, pending)

        context.getSharedPreferences("reminders", Context.MODE_PRIVATE).edit {
            putString("reminder_$id", StoredReminder(title, body, hour, minute, suppId, timeOfDay, interval, triggerMs).encode())
        }
    }

    actual fun cancelReminder(id: Int) {
        val alarmManager = context.getSystemService(AlarmManager::class.java)
        val pending = PendingIntent.getBroadcast(context, id, Intent(context, ReminderReceiver::class.java), PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE)
        pending?.let { alarmManager.cancel(it) }
        context.getSharedPreferences("reminders", Context.MODE_PRIVATE).edit { remove("reminder_$id") }
    }
}

/** "reminders" SharedPreferences kaydi. BootReceiver alarmlari buradan geri kurar. */
internal data class StoredReminder(
    val title: String, val body: String,
    val hour: Int, val minute: Int,
    val suppId: Long, val timeOfDay: String,
    val interval: Int, val triggerAtMs: Long?
) {
    fun encode(): String = JSONObject()
        .put("title", title).put("body", body)
        .put("hour", hour).put("minute", minute)
        .put("suppId", suppId).put("timeOfDay", timeOfDay)
        .put("interval", interval).put("triggerAtMs", triggerAtMs)
        .toString()

    companion object {
        /** Bozuk kayitta null doner. */
        fun decode(raw: String): StoredReminder? = runCatching {
            if (raw.startsWith("{")) fromJson(JSONObject(raw)) else fromLegacy(raw)
        }.getOrNull()

        private fun fromJson(o: JSONObject) = StoredReminder(
            o.getString("title"), o.getString("body"), o.getInt("hour"), o.getInt("minute"),
            o.getLong("suppId"), o.getString("timeOfDay"), o.getInt("interval"),
            if (o.has("triggerAtMs")) o.getLong("triggerAtMs") else null
        )

        // Eski bicim: title|body|hour|minute|suppId|timeOfDay|interval[|triggerMs]
        // Baslik ve metin de '|' icerebildigi icin sabit alanlar sondan okunur.
        private fun fromLegacy(raw: String): StoredReminder {
            val p          = raw.split("|")
            val hasTrigger = p[p.size - 2].toIntOrNull() != null
            val f          = p.size - if (hasTrigger) 6 else 5
            val text       = p.take(f)
            val half       = (text.size + 1) / 2
            return StoredReminder(
                title       = text.take(half).joinToString("|"),
                body        = text.drop(half).joinToString("|"),
                hour        = p[f].toInt(),
                minute      = p[f + 1].toInt(),
                suppId      = p[f + 2].toLong(),
                timeOfDay   = p[f + 3],
                interval    = p[f + 4].toInt(),
                triggerAtMs = if (hasTrigger) p.last().toLongOrNull() else null
            )
        }
    }
}

fun nextTriggerMs(hour: Int, minute: Int, interval: Int): Long {
    val minFuture = System.currentTimeMillis() + 60_000L
    val cal = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, hour)
        set(Calendar.MINUTE,      minute)
        set(Calendar.SECOND,      0)
        set(Calendar.MILLISECOND, 0)
    }
    if (cal.timeInMillis < minFuture) {
        cal.add(Calendar.DAY_OF_YEAR, interval)
    }
    return cal.timeInMillis
}

/**
 * Bir alarm caldiktan sonra bir sonraki alarmin zamani: calan alarmin planli gununun
 * saat:dakika'si + interval gun. (Kaydirilmis bir alarm caldiysa ayarli saate doner.)
 */
fun nextTriggerAfterFireMs(hour: Int, minute: Int, interval: Int, plannedMs: Long): Long {
    val now  = System.currentTimeMillis()
    val step = interval.coerceAtLeast(1)
    val cal = Calendar.getInstance().apply {
        timeInMillis = if (plannedMs > 0L) plannedMs else now
        set(Calendar.HOUR_OF_DAY, hour)
        set(Calendar.MINUTE,      minute)
        set(Calendar.SECOND,      0)
        set(Calendar.MILLISECOND, 0)
        add(Calendar.DAY_OF_YEAR, step)
    }
    while (cal.timeInMillis < now + 60_000L) cal.add(Calendar.DAY_OF_YEAR, step)
    return cal.timeInMillis
}

class ReminderReceiver : BroadcastReceiver() {
    private fun supplementRepository(context: Context) =
        SupplementRepository(UGDatabase(AndroidDatabaseDriverFactory(context).createDriver()))

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action
        val id = intent.getIntExtra(EXTRA_ID, 0)
        val suppId = intent.getLongExtra(EXTRA_SUPP_ID, -1L)
        val timeOfDay = intent.getStringExtra(EXTRA_TIME_OF_DAY) ?: ""
        val interval = intent.getIntExtra(EXTRA_INTERVAL, 1)

        val isEn  = context.isEnglish()
        val title = intent.getStringExtra(EXTRA_TITLE)
            ?: if (isEn) "Supplement Time" else "Takviye Zamanı"
        val body  = intent.getStringExtra(EXTRA_BODY)
            ?: if (isEn) "Don't forget your supplement!" else "Takviyeni almayı unutma!"
        val hour   = intent.getIntExtra(EXTRA_HOUR, 8)
        val minute = intent.getIntExtra(EXTRA_MINUTE, 0)

        if (action == ACTION_MARK_TAKEN || action == ACTION_MARK_TAKEN_SHIFT) {
            if (suppId != -1L && timeOfDay.isNotBlank()) {
                val shift = action == ACTION_MARK_TAKEN_SHIFT
                val pendingResult = goAsync()
                CoroutineScope(Dispatchers.IO).launch {
                    try {
                        val now = Clock.System.now()
                        supplementRepository(context)
                            .markTakenFromReminder(suppId, todayDate().toString(), timeOfDay, now.toEpochMilliseconds())
                        context.getSystemService(NotificationManager::class.java).cancel(id)

                        // Normal "Alindi": bildirim calarken sonraki alarm zaten kuruldu, mevcut plan aynen devam eder.
                        // "Alindi, kaydir": sonraki alarm, gercek alinma anina gore interval gun sonraya kurulur.
                        if (shift) {
                            NotificationScheduler(context).scheduleDailyReminder(
                                id, title, body, hour, minute, suppId, timeOfDay, interval,
                                triggerAtMs = now.toEpochMilliseconds() + interval.coerceAtLeast(1) * 86_400_000L
                            )
                        }
                    } finally {
                        pendingResult.finish()
                    }
                }
            }
            return
        }

        val repo = supplementRepository(context)
        val pendingResult2 = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val supp = repo.getAllSupplementsOnce().find { it.id == suppId }
                if (supp == null || supp.reminderHour == null) {
                    NotificationScheduler(context).cancelReminder(id)
                    return@launch
                }

                val openPending = PendingIntent.getActivity(
                    context, id,
                    context.packageManager.getLaunchIntentForPackage(context.packageName)
                        ?.apply { flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP } ?: Intent(),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )

                fun actionPending(act: String, requestCode: Int) = PendingIntent.getBroadcast(
                    context, requestCode,
                    Intent(context, ReminderReceiver::class.java).apply {
                        this.action = act
                        putExtra(EXTRA_ID, id)
                        putExtra(EXTRA_SUPP_ID, suppId)
                        putExtra(EXTRA_TIME_OF_DAY, timeOfDay)
                        putExtra(EXTRA_TITLE, title)
                        putExtra(EXTRA_BODY, body)
                        putExtra(EXTRA_HOUR, hour)
                        putExtra(EXTRA_MINUTE, minute)
                        putExtra(EXTRA_INTERVAL, interval)
                    },
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                val markPending  = actionPending(ACTION_MARK_TAKEN, id + 10_000)
                val shiftPending = actionPending(ACTION_MARK_TAKEN_SHIFT, id + 20_000)

                val notification = NotificationCompat.Builder(context, CHANNEL_ID)
                    .setSmallIcon(R.drawable.ic_notification)
                    .setContentTitle(title)
                    .setContentText(body)
                    .setPriority(NotificationCompat.PRIORITY_HIGH)
                    .setAutoCancel(true)
                    .setContentIntent(openPending)
                    .addAction(R.drawable.ic_check, if (isEn) "✓ Taken" else "✓ Alındı", markPending)
                    .addAction(R.drawable.ic_check, if (isEn) "⏱ Taken, shift next" else "⏱ Alındı, kaydır", shiftPending)
                    .build()

                context.getSystemService(NotificationManager::class.java).notify(id, notification)
                NotificationScheduler(context).scheduleDailyReminder(
                    id, title, body, hour, minute, suppId, timeOfDay, interval,
                    triggerAtMs = nextTriggerAfterFireMs(hour, minute, interval, intent.getLongExtra(EXTRA_TRIGGER_AT, 0L))
                )
            } finally {
                pendingResult2.finish()
            }
        }
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) {
            val scheduler = NotificationScheduler(context)
            val prefs = context.getSharedPreferences("reminders", Context.MODE_PRIVATE)

            prefs.all.forEach { (key, value) ->
                if (!key.startsWith("reminder_")) return@forEach
                val id = key.removePrefix("reminder_").toIntOrNull() ?: return@forEach
                val r  = (value as? String)?.let { StoredReminder.decode(it) } ?: return@forEach
                scheduler.scheduleDailyReminder(
                    id, r.title, r.body, r.hour, r.minute, r.suppId, r.timeOfDay, r.interval, r.triggerAtMs
                )
            }
        }
    }
}