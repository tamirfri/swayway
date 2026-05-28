package com.swayway.domain

import java.util.Locale

fun Int.formatSampleDuration(): String = String.format(Locale.ROOT, "%.1fm", this / SECONDS_PER_MINUTE.toDouble())

private const val SECONDS_PER_MINUTE = 60
