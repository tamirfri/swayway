package com.swayway.domain

import java.util.Locale
import kotlin.math.ceil
import kotlin.time.Duration

fun Float.formatDurationMinutes(): String = String.format(Locale.ROOT, "%.1fm", this)

fun Int.formatSampleDuration(): String = (this / SECONDS_PER_MINUTE.toFloat()).formatDurationMinutes()

// Project a Duration onto the whole seconds the sample labels display, rounding
// up so a sub-second value never reports as a smaller duration than it is.
// Lives beside [formatSampleDuration]: the two compose as
// `duration.ceilWholeSeconds().formatSampleDuration()`.
fun Duration.ceilWholeSeconds(): Int =
    ceil(inWholeMilliseconds / MILLIS_PER_SECOND.toDouble())
        .toLong()
        .coerceAtMost(Int.MAX_VALUE.toLong())
        .toInt()

private const val SECONDS_PER_MINUTE = 60
private const val MILLIS_PER_SECOND = 1_000L
