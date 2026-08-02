package com.swayway.domain

import org.junit.jupiter.api.Test
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.minutes

class DashboardSummaryTest {
    private val zone = ZoneId.of("Asia/Jerusalem")
    private val config =
        AppConfig(
            isMonitoringEnabled = true,
            homeToWorkDurationTargetMinutes = 30,
            workToHomeDurationTargetMinutes = 45,
            checkIntervalMinutes = 10,
            homeToWorkWindow = TimeWindow.ofHours(startHour = 8, endHour = 11),
            workToHomeWindow = TimeWindow.ofHours(startHour = 16, endHour = 20),
        )

    @Test
    fun insideIntervalSummarizesCurrentWindowSamplesAndNextSample() {
        val now = at(dayOfWeekIso = 1, hour = 10, minute = 40)
        val fastest = sample(at(dayOfWeekIso = 1, hour = 10, minute = 40), durationSeconds = 21 * 60)
        val slowest = sample(at(dayOfWeekIso = 1, hour = 10, minute = 0), durationSeconds = 21 * 60 + 1)
        val previousWindow = sample(at(dayOfWeekIso = 1, hour = 7, minute = 59), durationSeconds = 10 * 60)
        val otherDirection =
            sample(
                at(dayOfWeekIso = 1, hour = 10, minute = 30),
                durationSeconds = 20 * 60,
                direction = Direction.WorkToHome,
            )
        val forecast =
            sample(at(dayOfWeekIso = 1, hour = 10, minute = 45), durationSeconds = 5 * 60)
                .copy(triggerSource = TriggerSource.Forecast)

        val summary = config.dashboardSummary(History(listOf(slowest, fastest, previousWindow, otherDirection, forecast)), now)

        val interval = assertIs<DashboardIntervalState.Inside>(summary.interval)
        assertEquals(Direction.HomeToWork, interval.direction)
        assertEquals(at(dayOfWeekIso = 1, hour = 8, minute = 0), interval.startAt)
        assertEquals(at(dayOfWeekIso = 1, hour = 11, minute = 0), interval.endAt)
        assertEquals(2, summary.samples.count)
        assertEquals(listOf(slowest, fastest), summary.samples.samples)
        assertEquals(fastest, summary.samples.latest)
        assertEquals(fastest, summary.samples.fastest)
        assertEquals(slowest, summary.samples.slowest)
        assertEquals(fastest, summary.latestRecorded)
        assertEquals(1_261, summary.samples.averageDurationSeconds)
        assertEquals(at(dayOfWeekIso = 1, hour = 10, minute = 50), summary.nextSampleAt)
        assertEquals(1.minutes, summary.checkInterval.minDelay)
        assertEquals(10.minutes, summary.checkInterval.maxDelay)
    }

    @Test
    fun intervalSummarySurfacesLatestTrafficStatistics() {
        val now = at(dayOfWeekIso = 1, hour = 10, minute = 40)
        val earlier = sample(at(dayOfWeekIso = 1, hour = 10, minute = 10), durationSeconds = 24 * 60)
        val latest =
            sample(
                timestamp = at(dayOfWeekIso = 1, hour = 10, minute = 30),
                durationSeconds = 28 * 60,
                staticDurationSeconds = 20 * 60,
            )

        val summary = config.dashboardSummary(History(listOf(earlier, latest)), now)

        assertEquals(latest, summary.samples.latest)
        assertEquals(26 * 60, summary.samples.averageDurationSeconds)
        assertEquals(20 * 60, summary.samples.latestFreeFlowSeconds)
        assertEquals(8 * 60, summary.samples.latestTrafficDelaySeconds)
    }

    @Test
    fun latestRecordedExcludesForecastAndTestSamples() {
        val now = at(dayOfWeekIso = 1, hour = 10, minute = 40)
        val observed = sample(at(dayOfWeekIso = 1, hour = 10, minute = 10), durationSeconds = 24 * 60)
        val test =
            sample(at(dayOfWeekIso = 1, hour = 10, minute = 20), durationSeconds = 23 * 60)
                .copy(triggerSource = TriggerSource.Test)
        val forecast =
            sample(at(dayOfWeekIso = 1, hour = 10, minute = 30), durationSeconds = 22 * 60)
                .copy(triggerSource = TriggerSource.Forecast)

        val summary = config.dashboardSummary(History(listOf(forecast, test, observed)), now)

        assertEquals(observed, summary.latestRecorded)
    }

    @Test
    fun outsideIntervalBetweenTwoSameDayWindowsPointsAtNextOne() {
        // Mon 12:30 — H2W 08-11 has ended, but W2H 16-20 is still ahead today.
        // The header reads "Next Interval", not "Last Interval".
        val now = at(dayOfWeekIso = 1, hour = 12, minute = 30)

        val summary = config.dashboardSummary(History(), now)

        val interval = assertIs<DashboardIntervalState.Outside>(summary.interval)
        assertEquals(Direction.WorkToHome, interval.nextDirection)
        assertEquals(at(dayOfWeekIso = 1, hour = 16, minute = 0), interval.nextStartAt)
        assertEquals(at(dayOfWeekIso = 1, hour = 20, minute = 0), interval.nextEndAt)
        assertEquals(false, interval.afterInterval)
        assertEquals(at(dayOfWeekIso = 1, hour = 16, minute = 0), summary.nextSampleAt)
        assertEquals(0, summary.samples.count)
    }

    @Test
    fun outsideIntervalAfterLastWindowOfDayMarksAfterInterval() {
        // Mon 21:00 — both windows have ended; next is Tue 08:00.
        val now = at(dayOfWeekIso = 1, hour = 21, minute = 0)

        val summary = config.dashboardSummary(History(), now)

        val interval = assertIs<DashboardIntervalState.Outside>(summary.interval)
        assertEquals(Direction.HomeToWork, interval.nextDirection)
        assertEquals(at(dayOfWeekIso = 2, hour = 8, minute = 0), interval.nextStartAt)
        assertEquals(true, interval.afterInterval)
    }

    @Test
    fun beforeFirstIntervalIsOutsideButNotAfterInterval() {
        val now = at(dayOfWeekIso = 1, hour = 6, minute = 30)

        val summary = config.dashboardSummary(History(), now)

        val interval = assertIs<DashboardIntervalState.Outside>(summary.interval)
        assertEquals(Direction.HomeToWork, interval.nextDirection)
        assertEquals(at(dayOfWeekIso = 1, hour = 8, minute = 0), interval.nextStartAt)
        assertEquals(at(dayOfWeekIso = 1, hour = 11, minute = 0), interval.nextEndAt)
        assertEquals(false, interval.afterInterval)
    }

    @Test
    fun insideIntervalRollsNextSampleToNextWindowWhenDelayWouldPassCurrentEnd() {
        val now = at(dayOfWeekIso = 1, hour = 10, minute = 58)
        val latest = sample(at(dayOfWeekIso = 1, hour = 10, minute = 57), durationSeconds = 21 * 60)

        val summary = config.dashboardSummary(History(listOf(latest)), now)

        assertEquals(at(dayOfWeekIso = 1, hour = 16, minute = 0), summary.nextSampleAt)
    }

    @Test
    fun nextSampleUsesMaxCheckIntervalForLatestObservedSample() {
        val now = at(dayOfWeekIso = 1, hour = 16, minute = 40)
        val latest =
            sample(
                timestamp = at(dayOfWeekIso = 1, hour = 16, minute = 40),
                durationSeconds = 35 * 60,
                direction = Direction.WorkToHome,
            )

        val summary = config.dashboardSummary(History(listOf(latest)), now)

        assertEquals(at(dayOfWeekIso = 1, hour = 16, minute = 50), summary.nextSampleAt)
    }

    @Test
    fun pausedMonitoringHasNoNextSample() {
        val now = at(dayOfWeekIso = 1, hour = 10, minute = 40)

        val summary = config.copy(isMonitoringEnabled = false).dashboardSummary(History(), now)

        assertNull(summary.nextSampleAt)
    }

    private fun sample(
        timestamp: ZonedDateTime,
        durationSeconds: Int,
        staticDurationSeconds: Int? = null,
        direction: Direction = Direction.HomeToWork,
    ): RouteSample =
        RouteSample(
            timestamp = timestamp.toInstant().toEpochMilli(),
            durationSeconds = durationSeconds,
            staticDurationSeconds = staticDurationSeconds,
            direction = direction,
        )

    private fun at(
        dayOfWeekIso: Int,
        hour: Int,
        minute: Int,
    ): ZonedDateTime =
        LocalDateTime
            .of(2026, 1, 4 + dayOfWeekIso, hour, minute)
            .atZone(zone)
}
