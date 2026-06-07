package com.swayway.domain

import org.junit.jupiter.api.Test
import java.time.Instant
import java.time.ZoneId
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class HistoryModelsTest {
    @Test
    fun groupsSamplesByLocalDayAndMarksIntervalExtremes() {
        val zoneId = ZoneId.of("Asia/Jerusalem")
        val fastest = routeSample("2026-05-20T06:05:00Z", durationSeconds = 1_500)
        val slowest = routeSample("2026-05-20T06:10:00Z", durationSeconds = 2_100)
        val middle = routeSample("2026-05-20T06:15:00Z", durationSeconds = 1_800)
        val forecast =
            routeSample("2026-05-20T06:20:00Z", durationSeconds = 1_200)
                .copy(triggerSource = TriggerSource.Forecast)

        val days = History(listOf(fastest, slowest, middle, forecast)).summaries(zoneId)

        assertEquals(1, days.size)
        val interval = days.single().intervals.single()
        assertEquals(setOf(fastest, slowest, middle), interval.observedSamples.toSet())
        assertEquals(listOf(fastest), interval.fastestSamples)
        assertEquals(listOf(slowest), interval.slowestSamples)
        assertTrue(interval.isFastest(fastest))
        assertTrue(interval.isSlowest(slowest))
        assertFalse(interval.isFastest(middle))
        assertFalse(interval.isSlowest(middle))
        assertFalse(interval.isFastest(forecast))
        assertFalse(interval.isSlowest(forecast))
    }

    @Test
    fun fastestAndSlowestExposeEveryTiedSample() {
        val zoneId = ZoneId.of("Asia/Jerusalem")
        val firstFastest = routeSample("2026-05-20T06:05:00Z", durationSeconds = 1_500)
        val secondFastest = routeSample("2026-05-20T06:07:00Z", durationSeconds = 1_500)
        val slow = routeSample("2026-05-20T06:10:00Z", durationSeconds = 2_100)

        val interval =
            History(listOf(firstFastest, secondFastest, slow))
                .summaries(zoneId)
                .single()
                .intervals
                .single()

        // Both fastest samples are surfaced — spec: highlight every tied sample.
        assertEquals(setOf(firstFastest, secondFastest), interval.fastestSamples.toSet())
        assertEquals(listOf(slow), interval.slowestSamples)
    }

    @Test
    fun singleSampleIntervalSurfacesItAsBothFastestAndSlowest() {
        val zoneId = ZoneId.of("Asia/Jerusalem")
        val solo = routeSample("2026-05-20T06:05:00Z", durationSeconds = 1_800)

        val interval =
            History(listOf(solo))
                .summaries(zoneId)
                .single()
                .intervals
                .single()

        // Single sample is both extremes — spec: show both labels.
        assertEquals(listOf(solo), interval.fastestSamples)
        assertEquals(listOf(solo), interval.slowestSamples)
    }

    @Test
    fun emptyIntervalHasNoExtremes() {
        val interval = RouteHistoryInterval(label = "Home -> Work", samples = emptyList())

        assertEquals(emptyList(), interval.fastestSamples)
        assertEquals(emptyList(), interval.slowestSamples)
        assertFalse(interval.isFastest(routeSample("2026-05-20T06:05:00Z", durationSeconds = 1_500)))
        assertFalse(interval.isSlowest(routeSample("2026-05-20T06:05:00Z", durationSeconds = 1_500)))
    }

    @Test
    fun routeSampleExposesDerivedDurationFields() {
        val delayed =
            RouteSample(
                id = 42,
                timestamp = Instant.parse("2026-05-20T06:05:00Z").toEpochMilli(),
                durationSeconds = 1_500,
                staticDurationSeconds = 1_200,
            )
        val withoutStaticDuration = delayed.copy(staticDurationSeconds = null)

        assertEquals(300, delayed.trafficDelaySeconds)
        assertEquals(25, delayed.durationMinutes)
        assertEquals(42, delayed.id)
        assertNull(withoutStaticDuration.trafficDelaySeconds)
        assertEquals(0, delayed.copy(durationSeconds = 1_100).trafficDelaySeconds)
    }

    @Test
    fun keepsFastestAndSlowestSeparatePerInterval() {
        val zoneId = ZoneId.of("Asia/Jerusalem")
        val homeToWorkFastest =
            routeSample(
                timestamp = "2026-05-20T06:05:00Z",
                durationSeconds = 1_500,
                originName = "Home",
                destinationName = "Work",
            )
        val homeToWorkSlowest =
            routeSample(
                timestamp = "2026-05-20T06:10:00Z",
                durationSeconds = 2_100,
                originName = "Home",
                destinationName = "Work",
            )
        val workToHomeOnlySample =
            routeSample(
                timestamp = "2026-05-20T14:10:00Z",
                durationSeconds = 3_000,
                originName = "Work",
                destinationName = "Home",
            )

        val intervals =
            History(
                listOf(homeToWorkFastest, homeToWorkSlowest, workToHomeOnlySample),
            ).summaries(zoneId).single().intervals

        assertEquals(2, intervals.size)
        val homeToWork = intervals.single { it.label == "Home -> Work" }
        val workToHome = intervals.single { it.label == "Work -> Home" }
        assertTrue(homeToWork.isFastest(homeToWorkFastest))
        assertTrue(homeToWork.isSlowest(homeToWorkSlowest))
        assertTrue(workToHome.isFastest(workToHomeOnlySample))
        assertTrue(workToHome.isSlowest(workToHomeOnlySample))
    }

    @Test
    fun toJsonlEmitsSamplesNewestFirstRegardlessOfInputOrder() {
        val older = routeSample("2026-05-20T06:05:00Z", durationSeconds = 1_500)
        val newer = routeSample("2026-05-20T06:10:00Z", durationSeconds = 2_100)

        // Producer puts them in arbitrary order; export must be deterministic.
        val exported = History(samples = listOf(older, newer)).toJsonl()
        assertEquals(History(samples = listOf(newer, older)), History.fromJsonl(exported))
    }

    @Test
    fun jsonlRoundTripPreservesTriggerAndDirection() {
        // New fields added after the initial schema. Default Interval/HomeToWork
        // make older JSONL files (without these keys) decode cleanly; newer
        // samples must round-trip the explicit values.
        val testSample =
            RouteSample(
                timestamp = Instant.parse("2026-05-20T06:05:00Z").toEpochMilli(),
                durationSeconds = 1_500,
                originName = "Home",
                destinationName = "Work",
                triggerSource = TriggerSource.Test,
                direction = Direction.HomeToWork,
            )
        val workTrip =
            RouteSample(
                timestamp = Instant.parse("2026-05-20T17:05:00Z").toEpochMilli(),
                durationSeconds = 1_800,
                originName = "Work",
                destinationName = "Home",
                triggerSource = TriggerSource.Interval,
                direction = Direction.WorkToHome,
            )
        val source = History(listOf(testSample, workTrip))
        val decoded = History.fromJsonl(source.toJsonl())
        // Newest-first ordering inverts the input.
        assertEquals(listOf(workTrip, testSample), decoded.samples)
        assertEquals(TriggerSource.Test, decoded.samples[1].triggerSource)
        assertEquals(Direction.HomeToWork, decoded.samples[1].direction)
        assertEquals(TriggerSource.Interval, decoded.samples[0].triggerSource)
        assertEquals(Direction.WorkToHome, decoded.samples[0].direction)
    }

    @Test
    fun jsonlRoundTripPreservesForecastTrigger() {
        val forecast =
            RouteSample(
                timestamp = Instant.parse("2026-05-20T08:30:00Z").toEpochMilli(),
                durationSeconds = 1_500,
                originName = "Home",
                destinationName = "Work",
                triggerSource = TriggerSource.Forecast,
                direction = Direction.HomeToWork,
            )

        assertEquals(
            TriggerSource.Forecast,
            History
                .fromJsonl(History(listOf(forecast)).toJsonl())
                .samples
                .single()
                .triggerSource,
        )
    }

    @Test
    fun jsonlRoundTripPreservesRecordId() {
        val sample = routeSample("2026-05-20T06:05:00Z", durationSeconds = 1_500).copy(id = 42)

        assertEquals(
            42,
            History
                .fromJsonl(History(listOf(sample)).toJsonl())
                .samples
                .single()
                .id,
        )
    }

    @Test
    fun jsonlWithoutRecordIdDefaultsToZero() {
        val decoded =
            History.fromJsonl(
                """
                {"timestamp":1779257100000,"durationSeconds":1500}
                """.trimIndent(),
            )

        assertEquals(0, decoded.samples.single().id)
    }

    @Test
    fun jsonlRoundTripIsStableAfterSorting() {
        val sortedHistory =
            History(
                samples =
                    listOf(
                        routeSample("2026-05-20T06:10:00Z", durationSeconds = 2_100),
                        routeSample("2026-05-20T06:05:00Z", durationSeconds = 1_500),
                    ),
            )

        // Already newest-first → toJsonl + fromJsonl is identity.
        assertEquals(sortedHistory, History.fromJsonl(sortedHistory.toJsonl()))
    }

    private fun routeSample(
        timestamp: String,
        durationSeconds: Int,
        originName: String = "Home",
        destinationName: String = "Work",
    ): RouteSample =
        RouteSample(
            timestamp = Instant.parse(timestamp).toEpochMilli(),
            durationSeconds = durationSeconds,
            originName = originName,
            destinationName = destinationName,
        )
}
