package com.swayway.domain

import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalTime
import java.time.ZonedDateTime

// Pure resolvers for the watch-window system. Two operational questions:
//   1. "Should the worker run right now, and if so for which direction?"
//      — activeDirection. Returns null off-window or off-weekday.
//   2. "When should the worker wake up next if it has nothing to do now?"
//      — nextWindowStart. Returns null only if neither direction is
//      configured to ever fire (no weekdays, or both windows null).
// No now(), no I/O — JVM-testable with a deterministic clock.

/**
 * The direction that should be checked at [now], or null if none applies.
 * If both directions are inside their windows simultaneously (overlap in
 * the user's config), HomeToWork wins by convention — overlap is a config
 * smell rather than a normal state.
 */
fun AppConfig.activeDirection(now: ZonedDateTime): Direction? {
    if (now.dayOfWeek !in watchWeekdays) return null
    val nowLocal = now.toLocalTime()
    if (homeToWorkWindow?.contains(nowLocal) == true) return Direction.HomeToWork
    if (workToHomeWindow?.contains(nowLocal) == true) return Direction.WorkToHome
    return null
}

/**
 * The next instant at which a watch window opens, looking forward up to
 * 7 days. Walks day-by-day from `now` (inclusive of today's remaining
 * windows). Returns null when no weekday is configured or when both
 * directions have null windows — in that case the worker should
 * effectively stop scheduling itself.
 */
fun AppConfig.nextWindowStart(now: ZonedDateTime): ZonedDateTime? {
    if (watchWeekdays.isEmpty()) return null
    if (homeToWorkWindow == null && workToHomeWindow == null) return null

    // Search this day, then up to six more days. After 7 candidate days we
    // would have come back to the same weekday; if none matched, no window
    // exists at all (already covered by the empty checks above, but the
    // bound makes the loop terminating regardless of config shape).
    repeat(8) { offsetDays ->
        val candidateDay = now.plusDays(offsetDays.toLong())
        if (candidateDay.dayOfWeek !in watchWeekdays) return@repeat
        val candidateStart = earliestStartOnOrAfter(now, candidateDay)
        if (candidateStart != null) return candidateStart
    }
    return null
}

/**
 * Among today's windows, return the earliest start that is still in the
 * future (or `now` itself), or null if every today-window has already
 * ended. For non-today candidates we return the earliest start regardless,
 * since "in the future" is automatic.
 */
private fun AppConfig.earliestStartOnOrAfter(
    now: ZonedDateTime,
    candidateDay: ZonedDateTime,
): ZonedDateTime? {
    val isToday = candidateDay.toLocalDate() == now.toLocalDate()
    val starts =
        listOfNotNull(
            homeToWorkWindow?.startMinuteOfDay,
            workToHomeWindow?.startMinuteOfDay,
        ).sorted()
    for (startMinute in starts) {
        val candidate =
            candidateDay
                .withHour(startMinute / 60)
                .withMinute(startMinute % 60)
                .withSecond(0)
                .withNano(0)
        if (!isToday || !candidate.isBefore(now)) return candidate
    }
    return null
}

/**
 * True iff [time] is in the half-open interval [start, end). Half-open
 * matches the convention that an 11:00 window-end means "fires up to but
 * not including 11:00".
 */
private fun TimeWindow.contains(time: LocalTime): Boolean {
    val minute = time.hour * 60 + time.minute
    return minute in startMinuteOfDay until endMinuteOfDay
}

/**
 * Total minutes from `now` until [nextWindowStart]. Helpful for the worker
 * to clamp the reschedule delay against AdaptiveSampler.maxDelay rather
 * than waking up days from now.
 */
fun AppConfig.minutesUntilNextWindow(now: ZonedDateTime): Long? {
    val next = nextWindowStart(now) ?: return null
    return Duration.between(now, next).toMinutes().coerceAtLeast(0)
}

// Re-export for tests that want the default Sun-Thu set without rebuilding it.
internal val DefaultWatchWeekdays: Set<DayOfWeek> =
    setOf(
        DayOfWeek.SUNDAY,
        DayOfWeek.MONDAY,
        DayOfWeek.TUESDAY,
        DayOfWeek.WEDNESDAY,
        DayOfWeek.THURSDAY,
    )
