package com.swayway.ui.screens

import com.swayway.domain.RouteSample
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes

class DurationChartModelTest {
    @Test
    fun emptySampleGroupsHaveNoAxis() {
        assertNull(durationAxis(emptyList()))
        assertNull(durationAxis(listOf(emptyList())))
    }

    @Test
    fun singleGroupAxisAnchorsAtZeroAndKeepsAWholeTenMinuteTop() {
        // Max is exactly 30 min, already on a 10-minute mark.
        val axis = durationAxis(listOf(listOf(sample(1000, 1200), sample(2000, 1800))))

        assertEquals(DurationAxis(min = Duration.ZERO, max = 30.minutes), axis)
    }

    @Test
    fun singleGroupAxisRoundsTopUpToNextTenMinuteMark() {
        // Max is 23.5 min (1410 s); the zero-anchored top rounds up to 30 min.
        val axis = durationAxis(listOf(listOf(sample(1000, 600), sample(2000, 1410))))

        assertEquals(DurationAxis(min = Duration.ZERO, max = 30.minutes), axis)
    }

    @Test
    fun multipleGroupsAxisSpansMinimalMinimumToMaximalMaximum() {
        val axis =
            durationAxis(
                listOf(
                    listOf(sample(1000, 1500), sample(2000, 1800)),
                    listOf(sample(3000, 1200), sample(4000, 2400)),
                ),
            )

        assertEquals(DurationAxis(min = 20.minutes, max = 40.minutes), axis)
    }

    @Test
    fun multipleGroupsIgnoreEmptyGroupsWhenCountingForZeroAnchor() {
        // One empty group plus one real group is still a single graph, so the
        // axis anchors at zero rather than the lone group's minimum.
        val axis = durationAxis(listOf(emptyList(), listOf(sample(1000, 1200), sample(2000, 1800))))

        assertEquals(DurationAxis(min = Duration.ZERO, max = 30.minutes), axis)
    }

    @Test
    fun emptySamplesHaveNoChartModel() {
        assertNull(durationChartModel(emptyList(), DurationAxis(min = Duration.ZERO, max = 30.minutes)))
    }

    @Test
    fun chartModelSortsSamplesOldestFirstAndProjectsAgainstAxis() {
        val older = sample(timestamp = 1000, durationSeconds = 1200)
        val middle = sample(timestamp = 2000, durationSeconds = 1500)
        val newer = sample(timestamp = 3000, durationSeconds = 1800)

        val model =
            requireNotNull(
                durationChartModel(
                    listOf(newer, older, middle),
                    DurationAxis(min = 20.minutes, max = 30.minutes),
                ),
            )

        assertEquals(1000, model.minTimestamp)
        assertEquals(3000, model.maxTimestamp)
        assertEquals(20.minutes, model.minDuration)
        assertEquals(30.minutes, model.maxDuration)
        assertEquals(listOf(older, middle, newer), model.points.map { it.sample })
        assertEquals(0f, model.points[0].xFraction, absoluteTolerance = 0.0001f)
        assertEquals(0f, model.points[0].yFraction, absoluteTolerance = 0.0001f)
        assertEquals(0.5f, model.points[1].xFraction, absoluteTolerance = 0.0001f)
        assertEquals(0.5f, model.points[1].yFraction, absoluteTolerance = 0.0001f)
        assertEquals(1f, model.points[2].xFraction, absoluteTolerance = 0.0001f)
        assertEquals(1f, model.points[2].yFraction, absoluteTolerance = 0.0001f)
    }

    @Test
    fun yFractionUsesAxisBoundsNotPerSampleExtremes() {
        // Samples span 20..30 min but the shared axis is 0..40 min, so the points
        // sit partway up the chart instead of filling it top to bottom.
        val model =
            requireNotNull(
                durationChartModel(
                    listOf(sample(1000, 1200), sample(2000, 1800)),
                    DurationAxis(min = Duration.ZERO, max = 40.minutes),
                ),
            )

        assertEquals(0.5f, model.points[0].yFraction, absoluteTolerance = 0.0001f)
        assertEquals(0.75f, model.points[1].yFraction, absoluteTolerance = 0.0001f)
    }

    @Test
    fun equalTimestampsAreCenteredOnXAxis() {
        val first = sample(timestamp = 1000, durationSeconds = 1200)
        val second = sample(timestamp = 1000, durationSeconds = 1800)

        val model =
            requireNotNull(
                durationChartModel(listOf(first, second), DurationAxis(min = 20.minutes, max = 30.minutes)),
            )

        assertEquals(listOf(0.5f, 0.5f), model.points.map { it.xFraction })
        assertEquals(0f, model.points[0].yFraction, absoluteTolerance = 0.0001f)
        assertEquals(1f, model.points[1].yFraction, absoluteTolerance = 0.0001f)
    }

    @Test
    fun collapsedAxisCentersDurationsOnYAxis() {
        // A degenerate axis (min == max) has no span, so points fall back to the
        // chart's vertical center rather than dividing by zero.
        val model =
            requireNotNull(
                durationChartModel(
                    listOf(sample(1000, 1200), sample(3000, 1200)),
                    DurationAxis(min = 20.minutes, max = 20.minutes),
                ),
            )

        assertEquals(0f, model.points[0].xFraction, absoluteTolerance = 0.0001f)
        assertEquals(1f, model.points[1].xFraction, absoluteTolerance = 0.0001f)
        assertEquals(listOf(0.5f, 0.5f), model.points.map { it.yFraction })
    }

    private fun sample(
        timestamp: Long,
        durationSeconds: Int,
    ): RouteSample =
        RouteSample(
            timestamp = timestamp,
            durationSeconds = durationSeconds,
        )
}
