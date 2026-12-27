package com.percin.ultimategym.util

/** Yazilan agirligi okur; ondalik ayirici nokta da virgul de olabilir. */
fun String.toWeightOrNull(): Double? = trim().replace(',', '.').toDoubleOrNull()

/** Metindeki ondalik ayiriciyi dilin ayiricisiyla gosterir. Uzunluk degismez, imlec yerinde kalir. */
fun String.withDecimalSeparator(separator: Char): String = replace('.', separator).replace(',', separator)

/** Agirligi gosterim icin yazar: 80.0 yerine 80. */
fun Double.toWeightText(): String = toString().removeSuffix(".0")
