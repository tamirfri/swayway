package com.swayway.ui.screens

import com.swayway.domain.RouteSample
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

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

        assertEquals(DurationAxis(minMinutes = 0f, maxMinutes = 30f), axis)
    }

    @Test
    fun singleGroupAxisRoundsTopUpToNextTenMinuteMark() {
        // Max is 23.5 min (1410 s); the zero-anchored top rounds up to 30 min.
        val axis = durationAxis(listOf(listOf(sample(1000, 600), sample(2000, 1410))))

        assertEquals(DurationAxis(minMinutes = 0f, maxMinutes = 30f), axis)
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

        assertEquals(DurationAxis(minMinutes = 20f, maxMinutes = 40f), axis)
    }

    @Test
    fun multipleGroupsIgnoreEmptyGroupsWhenCountingForZeroAnchor() {
        // One empty group plus one real group is still a single graph, so the
        // axis anchors at zero rather than the lone group's minimum.
        val axis = durationAxis(listOf(emptyList(), listOf(sample(1000, 1200), sample(2000, 1800))))

        assertEquals(DurationAxis(minMinutes = 0f, maxMinutes = 30f), axis)
    }

    @Test
    fun emptySamplesHaveNoChartModel() {
        assertNull(durationChartModel(emptyList(), DurationAxis(minMinutes = 0f, maxMinutes = 30f)))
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
                    DurationAxis(minMinutes = 20f, maxMinutes = 30f),
                ),
            )

        assertEquals(1000, model.minTimestamp)
        assertEquals(3000, model.maxTimestamp)
        assertEquals(20f, model.minDurationMinutes, absoluteTolerance = 0.0001f)
        assertEquals(30f, model.maxDurationMinutes, absoluteTolerance = 0.0001f)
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
                    DurationAxis(minMinutes = 0f, maxMinutes = 40f),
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
                durationChartModel(listOf(first, second), DurationAxis(minMinutes = 20f, maxMinutes = 30f)),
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
                    DurationAxis(minMinutes = 20f, maxMinutes = 20f),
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
