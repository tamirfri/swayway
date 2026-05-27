package com.swayway.domain

import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.junit.jupiter.params.provider.EnumSource
import java.time.DayOfWeek
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class WatchWindowTest {
    private val zone: ZoneId = ZoneId.of("Asia/Jerusalem")
    private val baseConfig =
        AppConfig(
            homeToWorkWindow = TimeWindow.ofHours(startHour = 8, endHour = 11),
            workToHomeWindow = TimeWindow.ofHours(startHour = 16, endHour = 20),
        )

    @ParameterizedTest(name = "[{index}] day{0} {1}:{2} -> {3}")
    @CsvSource(
        // dayOfWeek (1=Mon..7=Sun) | hour | minute | expectedDirection (empty = null)
        // Inside Home->Work window on a configured weekday.
        "1,  8, 30, HomeToWork",
        // Boundary: window starts inclusive, ends exclusive.
        "1,  8,  0, HomeToWork",
        // 11:00 sharp is *outside* (end is exclusive).
        "1, 11,  0, ",
        // Inside Work->Home window.
        "1, 17,  0, WorkToHome",
        // 20:00 sharp is outside.
        "1, 20,  0, ",
        // Between windows on a configured weekday.
        "1, 13,  0, ",
        // Before any window.
        "1,  6,  0, ",
        // After all windows.
        "1, 23,  0, ",
        // Weekend (Sat) at the same hour that would otherwise match.
        "6,  8, 30, ",
        // Sunday is configured (Sun-Thu default).
        "7,  8, 30, HomeToWork",
        // Friday is NOT configured (default Sun-Thu).
        "5, 17,  0, ",
    )
    fun activeDirectionMatchesWeekdayAndTime(
        dayOfWeekIso: Int,
        hour: Int,
        minute: Int,
        expectedDirection: Direction?,
    ) {
        val now = aZonedDateTime(dayOfWeekIso = dayOfWeekIso, hour = hour, minute = minute)
        assertEquals(expectedDirection, baseConfig.activeDirection(now))
    }

    @Test
    fun activeDirectionIsNullWhenWeekdaysAreEmpty() {
        val cfg =
            baseConfig.copy(
                homeToWorkWeekdays = emptySet(),
                workToHomeWeekdays = emptySet(),
            )
        val mondayMorning = aZonedDateTime(dayOfWeekIso = 1, hour = 8, minute = 30)
        assertNull(cfg.activeDirection(mondayMorning))
    }

    @Test
    fun activeDirectionUsesDirectionSpecificWeekdays() {
        val cfg =
            baseConfig.copy(
                homeToWorkWeekdays = setOf(DayOfWeek.TUESDAY),
                workToHomeWeekdays = setOf(DayOfWeek.MONDAY),
            )

        assertNull(cfg.activeDirection(aZonedDateTime(dayOfWeekIso = 1, hour = 8, minute = 30)))
        assertEquals(Direction.WorkToHome, cfg.activeDirection(aZonedDateTime(dayOfWeekIso = 1, hour = 17, minute = 0)))
        assertEquals(Direction.HomeToWork, cfg.activeDirection(aZonedDateTime(dayOfWeekIso = 2, hour = 8, minute = 30)))
        assertNull(cfg.activeDirection(aZonedDateTime(dayOfWeekIso = 2, hour = 17, minute = 0)))
    }

    @Test
    fun activeDirectionIsNullWhenBothWindowsAreNull() {
        val cfg = baseConfig.copy(homeToWorkWindow = null, workToHomeWindow = null)
        val mondayMorning = aZonedDateTime(dayOfWeekIso = 1, hour = 8, minute = 30)
        assertNull(cfg.activeDirection(mondayMorning))
    }

    @Test
    fun activeDirectionPicksHomeToWorkOnOverlap() {
        // Pathological config: both windows include 09:00. HomeToWork wins.
        val cfg =
            baseConfig.copy(
                homeToWorkWindow = TimeWindow.ofHours(8, 12),
                workToHomeWindow = TimeWindow.ofHours(9, 18),
            )
        val mondayNine = aZonedDateTime(dayOfWeekIso = 1, hour = 9, minute = 0)
        assertEquals(Direction.HomeToWork, cfg.activeDirection(mondayNine))
    }

    @ParameterizedTest(name = "[{index}] day{0} {1}:{2} -> day{3} {4}:{5}")
    @CsvSource(
        // dayOfWeek | hour | minute | expectedDay | expectedHour | expectedMinute
        // Before today's first window — wakes up at today's 08:00.
        "1,  6,  0, 1,  8,  0",
        // Inside today's H→W window — next start is *today's* W→H 16:00 (next future start).
        "1,  9,  0, 1, 16,  0",
        // Between windows — next start is W→H 16:00 today.
        "1, 12, 30, 1, 16,  0",
        // After all of Monday's windows — next start is Tuesday's 08:00.
        "1, 22,  0, 2,  8,  0",
        // Friday after windows — Saturday is off, Sunday is the next active weekday.
        "5, 22,  0, 7,  8,  0",
        // Saturday (off-day) at any hour — next is Sunday 08:00.
        "6, 12,  0, 7,  8,  0",
    )
    fun nextWindowStartFindsTheCorrectFutureBoundary(
        dayOfWeekIso: Int,
        hour: Int,
        minute: Int,
        expectedDayIso: Int,
        expectedHour: Int,
        expectedMinute: Int,
    ) {
        val now = aZonedDateTime(dayOfWeekIso = dayOfWeekIso, hour = hour, minute = minute)
        val expected =
            aZonedDateTime(
                dayOfWeekIso = expectedDayIso,
                hour = expectedHour,
                minute = expectedMinute,
            )
        assertEquals(expected, baseConfig.nextWindowStart(now))
    }

    @Test
    fun nextWindowStartIsNullWhenNoWeekdays() {
        val cfg =
            baseConfig.copy(
                homeToWorkWeekdays = emptySet(),
                workToHomeWeekdays = emptySet(),
            )
        assertNull(cfg.nextWindowStart(aZonedDateTime(1, 8, 0)))
    }

    @Test
    fun nextWindowStartUsesDirectionSpecificWeekdays() {
        val cfg =
            baseConfig.copy(
                homeToWorkWeekdays = setOf(DayOfWeek.WEDNESDAY),
                workToHomeWeekdays = setOf(DayOfWeek.MONDAY),
            )

        assertEquals(aZonedDateTime(1, 16, 0), cfg.nextWindowStart(aZonedDateTime(1, 12, 30)))
        assertEquals(aZonedDateTime(3, 8, 0), cfg.nextWindowStart(aZonedDateTime(1, 22, 0)))
    }

    @Test
    fun nextWindowStartIsNullWhenNoWindows() {
        val cfg = baseConfig.copy(homeToWorkWindow = null, workToHomeWindow = null)
        assertNull(cfg.nextWindowStart(aZonedDateTime(1, 8, 0)))
    }

    @Test
    fun nextWindowStartHandlesSingleWindowOnly() {
        // Only HomeToWork configured; WorkToHome null.
        val cfg = baseConfig.copy(workToHomeWindow = null)
        val mondayLate = aZonedDateTime(1, 22, 0)
        assertEquals(aZonedDateTime(2, 8, 0), cfg.nextWindowStart(mondayLate))
    }

    @ParameterizedTest
    @EnumSource(Direction::class)
    fun directionEnumRoundTrips(direction: Direction) {
        // Cheap pin — both variants are reachable as values.
        assertNotNull(direction.name)
    }

    @Test
    fun timeWindowOfHoursMatchesMinuteOfDayConstruction() {
        val direct = TimeWindow(startMinuteOfDay = 8 * 60, endMinuteOfDay = 11 * 60)
        val viaHelper = TimeWindow.ofHours(startHour = 8, endHour = 11)
        assertEquals(direct, viaHelper)
    }

    @ParameterizedTest(name = "[{index}] {0}->{1} should fail validation")
    @CsvSource(
        // start, end (in minute-of-day) — invariants TimeWindow's init must reject.
        "  -1,    600",
        " 1440,   600",
        "    0,  1440",
        "   600,  600",
        "   600,  599",
    )
    fun timeWindowRejectsInvalidRanges(
        start: Int,
        end: Int,
    ) {
        try {
            TimeWindow(startMinuteOfDay = start, endMinuteOfDay = end)
            error("Should have thrown for ($start, $end)")
        } catch (_: IllegalArgumentException) {
            // expected
        }
    }

    /**
     * ISO weekday: 1=Monday, 2=Tuesday, ..., 7=Sunday. Builds a fixed
     * ZonedDateTime in 2026 (a year where the ISO-week calendar lines up
     * cleanly: 2026-01-05 is a Monday).
     */
    private fun aZonedDateTime(
        dayOfWeekIso: Int,
        hour: Int,
        minute: Int,
    ): ZonedDateTime {
        // 2026-01-05 = Monday, so adding (dayOfWeekIso - 1) days lands on the
        // requested weekday within that ISO week.
        val baseMonday = LocalDateTime.of(2026, 1, 5, 0, 0)
        val target =
            baseMonday
                .plusDays((dayOfWeekIso - 1).toLong())
                .withHour(hour)
                .withMinute(minute)
        return target.atZone(zone)
    }

    @Test
    fun aZonedDateTimeHelperLandsOnExpectedDayOfWeek() {
        // Sanity-check the helper itself so a calendar mistake doesn't hide
        // as a logic bug in the resolvers.
        assertEquals(DayOfWeek.MONDAY, aZonedDateTime(1, 0, 0).dayOfWeek)
        assertEquals(DayOfWeek.SUNDAY, aZonedDateTime(7, 0, 0).dayOfWeek)
        assertEquals(DayOfWeek.SATURDAY, aZonedDateTime(6, 0, 0).dayOfWeek)
    }
}
