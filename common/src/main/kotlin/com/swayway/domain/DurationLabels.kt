package com.swayway.domain

fun Int.formatSampleDuration(): String {
    val minutes = this / SECONDS_PER_MINUTE
    val seconds = this % SECONDS_PER_MINUTE
    return "${minutes}m ${seconds}s"
}

private const val SECONDS_PER_MINUTE = 60
