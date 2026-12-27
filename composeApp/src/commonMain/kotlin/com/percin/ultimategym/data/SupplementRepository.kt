package com.percin.ultimategym.data

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import com.percin.ultimategym.database.Supplement
import com.percin.ultimategym.database.SupplementLog
import com.percin.ultimategym.database.UGDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.map
import kotlinx.datetime.LocalDate
import com.percin.ultimategym.database.UltimateGymQueries

/** Takviye formunda girilen degerler. */
data class SupplementInput(
    val name: String,
    val dosage: String?,
    val unit: String?,
    val colorTag: String,
    val morning: Boolean,
    val noon: Boolean,
    val evening: Boolean,
    val intervalDays: Int,
    val notes: String?,
    val reminderHour: Int?,
    val reminderMinute: Int?
)

private fun Boolean.toDb(): Long = if (this) 1L else 0L

internal fun UltimateGymQueries.insertSupplement(input: SupplementInput) {
    insertSupplement(
        input.name, input.dosage, input.unit, input.colorTag,
        input.morning.toDb(), input.noon.toDb(), input.evening.toDb(),
        input.intervalDays.toString(), input.notes,
        input.reminderHour?.toLong(), input.reminderMinute?.toLong()
    )
}

class SupplementRepository(private val db: UGDatabase) {
    private val queries = db.ultimateGymQueries

    fun getAllSupplements(): Flow<List<Supplement>> {
        return queries.getAllSupplements().asFlow().mapToList(Dispatchers.IO)
    }

    fun getSupplementLogsForDateFlow(date: String): Flow<List<SupplementLog>> {
        return queries.getSupplementLogsForDate(date).asFlow().mapToList(Dispatchers.IO)
    }

    suspend fun getAllSupplementsOnce(): List<Supplement> {
        return withContext(Dispatchers.IO) {
            queries.getAllSupplementsIncludeInactive().executeAsList()
        }
    }

    suspend fun insertSupplement(input: SupplementInput) {
        withContext(Dispatchers.IO) { queries.insertSupplement(input) }
    }

    suspend fun updateSupplement(id: Long, input: SupplementInput) {
        withContext(Dispatchers.IO) {
            queries.updateSupplement(
                input.name, input.dosage, input.unit, input.colorTag,
                input.morning.toDb(), input.noon.toDb(), input.evening.toDb(),
                input.intervalDays.toString(), input.notes,
                input.reminderHour?.toLong(), input.reminderMinute?.toLong(), id
            )
        }
    }

    suspend fun deleteSupplement(id: Long) {
        withContext(Dispatchers.IO) { queries.deleteSupplement(id) }
    }

    suspend fun getLastInsertedSupplementId(): Long? {
        return withContext(Dispatchers.IO) {
            queries.getLastInsertedId().executeAsOneOrNull()
        }
    }

    suspend fun getSupplementLogsForDate(date: String): List<SupplementLog> {
        return withContext(Dispatchers.IO) {
            queries.getSupplementLogsForDate(date).executeAsList()
        }
    }

    suspend fun ensureSupplementLogsForDate(date: String, supplements: List<Supplement>) {
        withContext(Dispatchers.IO) {
            db.transaction {
                supplements.forEach { supp ->
                    if (supp.morning == 1L) queries.insertSupplementLog(supp.id, date, "morning", null)
                    if (supp.noon    == 1L) queries.insertSupplementLog(supp.id, date, "noon",    null)
                    if (supp.evening == 1L) queries.insertSupplementLog(supp.id, date, "evening", null)
                }
            }
        }
    }

    suspend fun markSupplementTaken(supplementId: Long, date: String, timeOfDay: String, takenAt: Long) {
        withContext(Dispatchers.IO) {
            queries.upsertSupplementTaken(supplementId, date, timeOfDay, takenAt)
        }
    }

    /**
     * Bildirimden "Alindi" geldiginde cagrilir. Bildirimin vakti (sabah/ogle/aksam),
     * takviyenin secili vakitleriyle uyusmuyorsa en yakin secili vakte yazar.
     * Aksi halde log baska bir vakte yazilir ve History'de isaretsiz gorunur.
     */
    suspend fun markTakenFromReminder(supplementId: Long, date: String, requestedTimeOfDay: String, takenAt: Long) {
        withContext(Dispatchers.IO) {
            val centers = mapOf("morning" to 8, "noon" to 13, "evening" to 20)
            val supp = queries.getAllSupplementsIncludeInactive().executeAsList().find { it.id == supplementId }
            val slots = buildList {
                if (supp?.morning == 1L) add("morning")
                if (supp?.noon    == 1L) add("noon")
                if (supp?.evening == 1L) add("evening")
            }
            val resolved = if (slots.isEmpty() || requestedTimeOfDay in slots) requestedTimeOfDay
            else {
                val target = centers[requestedTimeOfDay] ?: 20
                slots.minByOrNull { kotlin.math.abs((centers[it] ?: 20) - target) } ?: requestedTimeOfDay
            }
            queries.upsertSupplementTaken(supplementId, date, resolved, takenAt)
        }
    }

    suspend fun unmarkSupplementTaken(supplementId: Long, date: String, timeOfDay: String) {
        withContext(Dispatchers.IO) {
            queries.unmarkSupplementTaken(supplementId, date, timeOfDay)
        }
    }

    /** Verilen aralikta (son gun haric) her gun alinan takviyelerin renkleri; gunde her takviye bir kez. */
    fun getTakenColors(from: LocalDate, until: LocalDate): Flow<Map<String, List<String>>> =
        queries.getTakenColorsBetween(from.toString(), until.toString()).asFlow().mapToList(Dispatchers.IO)
            .map { rows -> rows.groupBy({ it.date }, { it.colorTag }) }

    /** Her takviyenin en son alindigi gun. Hic alinmayanlar haritada yer almaz. */
    fun getLastTakenDates(): Flow<Map<Long, LocalDate>> =
        queries.getLastTakenDates().asFlow().mapToList(Dispatchers.IO).map { rows ->
            rows.mapNotNull { row ->
                runCatching { LocalDate.parse(row.lastDate) }.getOrNull()?.let { row.supplementId to it }
            }.toMap()
        }
}