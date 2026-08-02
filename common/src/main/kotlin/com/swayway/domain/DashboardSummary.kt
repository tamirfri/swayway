package com.swayway.domain

import java.time.Instant
import java.time.ZonedDateTime
import kotlin.math.roundToInt
import kotlin.time.Duration

data class DashboardSummary(
    val interval: DashboardIntervalState,
    val samples: DashboardSampleSummary,
    val latestRecorded: RouteSample?,
    val nextSampleAt: ZonedDateTime?,
    val checkInterval: DashboardCheckInterval,
)

data class DashboardCheckInterval(
    val minDelay: Duration,
    val maxDelay: Duration,
)

sealed interface DashboardIntervalState {
    data class Inside(
        val direction: Direction,
        val startAt: ZonedDateTime,
        val endAt: ZonedDateTime,
    ) : DashboardIntervalState

    data class Outside(
        val nextDirection: Direction?,
        val nextStartAt: ZonedDateTime?,
        val nextEndAt: ZonedDateTime?,
        val afterInterval: Boolean,
    ) : DashboardIntervalState
}

data class DashboardSampleSummary(
    val samples: List<RouteSample>,
    val latest: RouteSample?,
    val fastest: RouteSample?,
    val slowest: RouteSample?,
) {
    val count: Int get() = samples.size

    val averageDurationSeconds: Int?
        get() =
            samples
                .takeIf { it.isNotEmpty() }
                ?.let { values ->
                    (values.sumOf { it.durationSeconds } / values.size.toDouble()).roundToInt()
                }

    val latestFreeFlowSeconds: Int?
        get() = latest?.staticDurationSeconds

    val latestTrafficDelaySeconds: Int?
        get() = latest?.trafficDelaySeconds

    fun isFastest(sample: RouteSample): Boolean = sample.matchesDuration(fastest?.durationSeconds)

    fun isSlowest(sample: RouteSample): Boolean = sample.matchesDuration(slowest?.durationSeconds)
}

fun AppConfig.dashboardSummary(
    history: History,
    now: ZonedDateTime,
): DashboardSummary {
    val activeDirection = activeDirection(now)
    val interval =
        if (activeDirection != null) {
            val window = windowFor(activeDirection)
            if (window == null) {
                outsideInterval(now)
            } else {
                DashboardIntervalState.Inside(
                    direction = activeDirection,
                    startAt = now.atMinuteOfDay(window.startMinuteOfDay),
                    endAt = now.atMinuteOfDay(window.endMinuteOfDay),
                )
            }
        } else {
            outsideInterval(now)
        }

    val observedSamples = history.samples.filter { it.isObserved }
    val samples =
        when (interval) {
            is DashboardIntervalState.Inside -> {
                observedSamples
                    .filter { sample ->
                        sample.direction == interval.direction &&
                            sample.isInside(interval.startAt, interval.endAt)
                    }.toSampleSummary()
            }

            is DashboardIntervalState.Outside -> {
                emptySampleSummary()
            }
        }

    return DashboardSummary(
        interval = interval,
        samples = samples,
        latestRecorded = observedSamples.maxByOrNull { it.timestamp },
        nextSampleAt = nextSampleAt(interval = interval, samples = samples, now = now),
        checkInterval = DashboardCheckInterval(minDelay = minCheckDelay(), maxDelay = maxCheckDelay()),
    )
}

private fun AppConfig.outsideInterval(now: ZonedDateTime): DashboardIntervalState.Outside {
    val nextStart = nextWindowStart(now)
    val nextDirection = nextStart?.let(::activeDirection)
    val nextEnd =
        nextStart?.let { start ->
            nextDirection?.let { direction ->
                windowFor(direction)?.let { window -> start.atMinuteOfDay(window.endMinuteOfDay) }
            }
        }
    // "After the day's intervals" only when no upcoming window remains today.
    // Between two same-day windows, point at the next one rather than the past one.
    val nextStartIsToday = nextStart?.toLocalDate() == now.toLocalDate()
    return DashboardIntervalState.Outside(
        nextDirection = nextDirection,
        nextStartAt = nextStart,
        nextEndAt = nextEnd,
        afterInterval = hasEndedWindowToday(now) && !nextStartIsToday,
    )
}

private fun List<RouteSample>.toSampleSummary(): DashboardSampleSummary =
    DashboardSampleSummary(
        samples = this,
        latest = maxByOrNull { it.timestamp },
        fastest = minByOrNull { it.durationSeconds },
        slowest = maxByOrNull { it.durationSeconds },
    )

private fun emptySampleSummary(): DashboardSampleSummary =
    DashboardSampleSummary(
        samples = emptyList(),
        latest = null,
        fastest = null,
        slowest = null,
    )

private fun AppConfig.nextSampleAt(
    interval: DashboardIntervalState,
    samples: DashboardSampleSummary,
    now: ZonedDateTime,
): ZonedDateTime? {
    if (!isMonitoringEnabled) return null

    return when (interval) {
        is DashboardIntervalState.Outside -> {
            interval.nextStartAt
        }

        is DashboardIntervalState.Inside -> {
            val candidate =
                samples.latest
                    ?.let { latest -> nextSampleAt(latest.timestamp, now) }
                    ?.takeIf { it.isAfter(now) }
                    ?: now
            if (candidate.isBefore(interval.endAt)) {
                candidate
            } else {
                nextWindowStart(interval.endAt.plusNanos(1))
            }
        }
    }
}

private fun AppConfig.hasEndedWindowToday(now: ZonedDateTime): Boolean {
    val minuteOfDay = now.hour * 60 + now.minute
    return Direction.entries.any { direction ->
        now.dayOfWeek in weekdaysFor(direction) &&
            windowFor(direction)?.let { window -> minuteOfDay >= window.endMinuteOfDay } == true
    }
}

private fun AppConfig.nextSampleAt(
    sampleTimestamp: Long,
    now: ZonedDateTime,
): ZonedDateTime =
    Instant
        .ofEpochMilli(sampleTimestamp + maxCheckDelay().inWholeMilliseconds)
        .atZone(now.zone)

private fun RouteSample.isInside(
    startAt: ZonedDateTime,
    endAt: ZonedDateTime,
): Boolean {
    val capturedAt = Instant.ofEpochMilli(timestamp).atZone(startAt.zone)
    return !capturedAt.isBefore(startAt) && capturedAt.isBefore(endAt)
}
