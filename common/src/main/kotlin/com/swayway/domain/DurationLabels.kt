package com.swayway.domain

import java.util.Locale
import kotlin.math.ceil
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.DurationUnit

fun Duration.formatDurationMinutes(): String = String.format(Locale.ROOT, "%.1fm", toDouble(DurationUnit.MINUTES))

fun Int.formatSampleDuration(): String = seconds.formatDurationMinutes()

// Project a Duration onto the whole seconds the sample labels display, rounding
// up so a sub-second value never reports as a smaller duration than it is.
// Lives beside [formatSampleDuration]: the two compose as
// `duration.ceilWholeSeconds().formatSampleDuration()`.
fun Duration.ceilWholeSeconds(): Int =
    ceil(inWholeMilliseconds / MILLIS_PER_SECOND.toDouble())
        .toLong()
        .coerceAtMost(Int.MAX_VALUE.toLong())
        .toInt()

private const val MILLIS_PER_SECOND = 1_000L
