package com.percin.ultimategym.data.backup

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class QrSetData(
    val w: Double? = null,
    val r: Int?    = null
)

@Serializable
data class QrExercise(
    val n: String,
    val s: List<QrSetData>? = null
)

@Serializable
data class QrProgramDay(
    val n: String,
    val e: List<QrExercise>
)

@Serializable
data class QrProgram(
    val ugp: Int = 1,
    val n: String,
    val d: List<QrProgramDay>
)

private val qrJson = Json { encodeDefaults = false }

fun QrProgram.toQrString(): String = qrJson.encodeToString(this)

fun String.toQrProgram(): QrProgram? = runCatching {
    qrJson.decodeFromString<QrProgram>(this)
}.getOrNull()