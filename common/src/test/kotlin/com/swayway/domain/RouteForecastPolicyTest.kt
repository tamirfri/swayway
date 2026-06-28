package com.swayway.domain

import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

class RouteForecastPolicyTest {
    private val zone = ZoneId.of("Asia/Jerusalem")

    @Test
    fun departuresContainOneLiveSampleAndTwoFutureSamples() {
        val now = LocalDateTime.of(2026, 6, 7, 8, 0).atZone(zone)
        val end = LocalDateTime.of(2026, 6, 7, 11, 0).atZone(zone)

        val departures = routeForecastDepartures(now = now, windowEnd = end)

        assertEquals(3, departures.size)
        assertEquals(1, departures.count { it.departureTime == null })
        assertEquals(RouteForecastSamplePoint.LiveNow, departures[0].point)
        assertEquals(null, departures[0].departureTime)
        assertEquals(now.plusMinutes(90).toInstant(), departures[1].departureTime)
        assertEquals(end.toInstant(), departures[2].departureTime)
    }

    @Test
    fun liveSampleParticipatesInMinimumEstimate() {
        val decision =
            routeForecastDecision(
                samples =
                    listOf(
                        RouteForecastSample(RouteForecastSamplePoint.LiveNow, 20.minutes),
                        RouteForecastSample(RouteForecastSamplePoint.ForecastMidpoint, 30.minutes),
                        RouteForecastSample(RouteForecastSamplePoint.ForecastWindowEnd, 40.minutes),
                    ),
                maxDelay = 10.minutes,
            )

        assertNotNull(decision)
        assertEquals(20.minutes, decision.estimatedMinimumDuration)
        assertEquals(229.seconds, decision.tolerance)
        assertEquals(23.minutes + 49.seconds, decision.dynamicTarget)
        assertTrue(decision.alertWorthy)
        assertEquals(10.minutes, decision.nextDelay)
    }

    @Test
    fun estimatesMinimumByHarmonicMeanOfTrafficDelaysOverSharedDryTime() {
        // dry = 20m. Two smallest durations 26m, 30m → delays 6m, 10m.
        // HM(6, 10) = 7.5m → estimate = 20 + 7.5 = 27.5m. A plain min would
        // have used 26m; decomposing pulls the floor toward the smaller delay.
        val decision =
            routeForecastDecision(
                samples =
                    listOf(
                        RouteForecastSample(RouteForecastSamplePoint.LiveNow, 26.minutes),
                        RouteForecastSample(RouteForecastSamplePoint.ForecastMidpoint, 30.minutes),
                        RouteForecastSample(RouteForecastSamplePoint.ForecastWindowEnd, 50.minutes),
                    ),
                maxDelay = 10.minutes,
                dry = 20.minutes,
            )

        assertNotNull(decision)
        assertEquals(27.minutes + 30.seconds, decision.estimatedMinimumDuration)
    }

    @Test
    fun estimateCollapsesToDryWhenEitherSmallestSampleIsAtOrBelowDry() {
        // dry = 20m. Two smallest durations 20m, 30m → delays 0m, 10m. A zero
        // delay means free-flow was reachable, so the harmonic mean is 0 and
        // the estimate is simply the dry time.
        val decision =
            routeForecastDecision(
                samples =
                    listOf(
                        RouteForecastSample(RouteForecastSamplePoint.LiveNow, 20.minutes),
                        RouteForecastSample(RouteForecastSamplePoint.ForecastMidpoint, 30.minutes),
                        RouteForecastSample(RouteForecastSamplePoint.ForecastWindowEnd, 40.minutes),
                    ),
                maxDelay = 10.minutes,
                dry = 20.minutes,
            )

        assertNotNull(decision)
        assertEquals(20.minutes, decision.estimatedMinimumDuration)
    }

    @Test
    fun estimateFloorsNegativeDelayWhenLiveBeatsFreeFlowModel() {
        // Live 18m is under dry 20m (live beat Google's free-flow guess). Its
        // delay floors at 0 rather than going negative; being one of the two
        // smallest, it collapses the estimate to the dry time.
        val decision =
            routeForecastDecision(
                samples =
                    listOf(
                        RouteForecastSample(RouteForecastSamplePoint.LiveNow, 18.minutes),
                        RouteForecastSample(RouteForecastSamplePoint.ForecastMidpoint, 35.minutes),
                        RouteForecastSample(RouteForecastSamplePoint.ForecastWindowEnd, 50.minutes),
                    ),
                maxDelay = 10.minutes,
                dry = 20.minutes,
            )

        assertNotNull(decision)
        assertEquals(20.minutes, decision.estimatedMinimumDuration)
    }

    @Test
    fun estimateFallsBackToPlainMinimumWhenDryTimeUnavailable() {
        // No staticDuration on the live sample → no dry baseline to decompose
        // against, so the estimate is the plain smallest duration.
        val decision =
            routeForecastDecision(
                samples =
                    listOf(
                        RouteForecastSample(RouteForecastSamplePoint.LiveNow, 26.minutes),
                        RouteForecastSample(RouteForecastSamplePoint.ForecastMidpoint, 30.minutes),
                        RouteForecastSample(RouteForecastSamplePoint.ForecastWindowEnd, 50.minutes),
                    ),
                maxDelay = 10.minutes,
            )

        assertNotNull(decision)
        assertEquals(26.minutes, decision.estimatedMinimumDuration)
    }

    @Test
    fun refinementSamplesEarlierHalfWhenLiveIsLowerThanWindowEnd() {
        val now = LocalDateTime.of(2026, 6, 7, 8, 0).atZone(zone)
        val end = LocalDateTime.of(2026, 6, 7, 12, 0).atZone(zone)

        val departure =
            routeForecastRefinementDeparture(
                now = now,
                windowEnd = end,
                samples =
                    listOf(
                        RouteForecastSample(RouteForecastSamplePoint.LiveNow, 20.minutes),
                        RouteForecastSample(RouteForecastSamplePoint.ForecastMidpoint, 30.minutes),
                        RouteForecastSample(RouteForecastSamplePoint.ForecastWindowEnd, 60.minutes),
                    ),
            )

        assertNotNull(departure)
        assertEquals(RouteForecastSamplePoint.ForecastRefinement, departure.point)
        assertEquals(now.plusHours(1).toInstant(), departure.departureTime)
    }

    @Test
    fun refinementSamplesLaterHalfWhenWindowEndIsLowerThanLive() {
        val now = LocalDateTime.of(2026, 6, 7, 8, 0).atZone(zone)
        val end = LocalDateTime.of(2026, 6, 7, 12, 0).atZone(zone)

        val departure =
            routeForecastRefinementDeparture(
                now = now,
                windowEnd = end,
                samples =
                    listOf(
                        RouteForecastSample(RouteForecastSamplePoint.LiveNow, 80.minutes),
                        RouteForecastSample(RouteForecastSamplePoint.ForecastMidpoint, 30.minutes),
                        RouteForecastSample(RouteForecastSamplePoint.ForecastWindowEnd, 20.minutes),
                    ),
            )

        assertNotNull(departure)
        assertEquals(RouteForecastSamplePoint.ForecastRefinement, departure.point)
        assertEquals(now.plusHours(3).toInstant(), departure.departureTime)
    }

    @Test
    fun refinementIgnoresMidpointWhenChoosingHalf() {
        val now = LocalDateTime.of(2026, 6, 7, 8, 0).atZone(zone)
        val end = LocalDateTime.of(2026, 6, 7, 12, 0).atZone(zone)

        val departure =
            routeForecastRefinementDeparture(
                now = now,
                windowEnd = end,
                samples =
                    listOf(
                        RouteForecastSample(RouteForecastSamplePoint.LiveNow, 80.minutes),
                        RouteForecastSample(RouteForecastSamplePoint.ForecastMidpoint, 1.minutes),
                        RouteForecastSample(RouteForecastSamplePoint.ForecastWindowEnd, 20.minutes),
                    ),
            )

        assertNotNull(departure)
        assertEquals(now.plusHours(3).toInstant(), departure.departureTime)
    }

    @Test
    fun refinementSkipsWhenWindowEndDurationIsMissing() {
        val now = LocalDateTime.of(2026, 6, 7, 8, 0).atZone(zone)
        val end = LocalDateTime.of(2026, 6, 7, 12, 0).atZone(zone)

        val departure =
            routeForecastRefinementDeparture(
                now = now,
                windowEnd = end,
                samples =
                    listOf(
                        RouteForecastSample(RouteForecastSamplePoint.LiveNow, 80.minutes),
                        RouteForecastSample(RouteForecastSamplePoint.ForecastMidpoint, 30.minutes),
                        RouteForecastSample(RouteForecastSamplePoint.ForecastWindowEnd, null),
                    ),
            )

        assertNull(departure)
    }

    @ParameterizedTest(name = "[{index}] min={0}m -> tolerance={1}s")
    @CsvSource(
        // estimatedMinimum (min) | expectedTolerance (s), per -0.00045m² + 0.15m + 1 (minutes) capped at 10m
        "20, 229",
        "30, 306",
        "60, 503",
        "200, 600",
    )
    fun toleranceFollowsQuadraticFormula(
        minimumMinutes: Int,
        expectedToleranceSeconds: Int,
    ) {
        val decision =
            routeForecastDecision(
                samples =
                    listOf(
                        RouteForecastSample(RouteForecastSamplePoint.LiveNow, (minimumMinutes + 20).minutes),
                        RouteForecastSample(RouteForecastSamplePoint.ForecastMidpoint, minimumMinutes.minutes),
                    ),
                maxDelay = 20.minutes,
            )

        assertNotNull(decision)
        assertEquals(expectedToleranceSeconds.seconds, decision.tolerance)
    }

    @Test
    fun nextDelayUsesLiveDurationMinusDynamicTarget() {
        val decision =
            routeForecastDecision(
                samples =
                    listOf(
                        RouteForecastSample(RouteForecastSamplePoint.LiveNow, 28.minutes),
                        RouteForecastSample(RouteForecastSamplePoint.ForecastMidpoint, 20.minutes),
                    ),
                maxDelay = 10.minutes,
            )

        assertNotNull(decision)
        assertEquals(23.minutes + 49.seconds, decision.dynamicTarget)
        assertEquals(4.minutes + 11.seconds, decision.nextDelay)
    }

    @Test
    fun nextDelayClampsToMinDelay() {
        val decision =
            routeForecastDecision(
                samples =
                    listOf(
                        RouteForecastSample(RouteForecastSamplePoint.LiveNow, 28.minutes),
                        RouteForecastSample(RouteForecastSamplePoint.ForecastMidpoint, 20.minutes),
                    ),
                minDelay = 5.minutes,
                maxDelay = 10.minutes,
            )

        assertNotNull(decision)
        assertEquals(23.minutes + 49.seconds, decision.dynamicTarget)
        assertEquals(5.minutes, decision.nextDelay)
    }

    @Test
    fun incompleteScanUsesMaxDelayEvenWhenTargetGapIsSmaller() {
        val decision =
            routeForecastDecision(
                samples =
                    listOf(
                        RouteForecastSample(RouteForecastSamplePoint.LiveNow, 28.minutes),
                        RouteForecastSample(RouteForecastSamplePoint.ForecastMidpoint, 20.minutes),
                    ),
                maxDelay = 10.minutes,
                scanComplete = false,
            )

        assertNotNull(decision)
        assertEquals(23.minutes + 49.seconds, decision.dynamicTarget)
        assertEquals(10.minutes, decision.nextDelay)
    }

    @Test
    fun onlyLiveSampleIsNotEnoughForForecastDecision() {
        val decision =
            routeForecastDecision(
                samples = listOf(RouteForecastSample(RouteForecastSamplePoint.LiveNow, 28.minutes)),
                maxDelay = 10.minutes,
            )

        assertNull(decision)
    }
}
