package com.swayway.ui.screens

import com.swayway.domain.RouteSample
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class DurationChartModelTest {
    @Test
    fun emptySamplesHaveNoChartModel() {
        assertNull(durationChartModel(emptyList()))
    }

    @Test
    fun chartModelSortsSamplesOldestFirstAndProjectsFractions() {
        val older = sample(timestamp = 1000, durationSeconds = 1200)
        val middle = sample(timestamp = 2000, durationSeconds = 1500)
        val newer = sample(timestamp = 3000, durationSeconds = 1800)

        val model = requireNotNull(durationChartModel(listOf(newer, older, middle)))

        assertEquals(1000, model.minTimestamp)
        assertEquals(3000, model.maxTimestamp)
        assertEquals(1200, model.minDurationSeconds)
        assertEquals(1800, model.maxDurationSeconds)
        assertEquals(listOf(older, middle, newer), model.points.map { it.sample })
        assertEquals(0f, model.points[0].xFraction, absoluteTolerance = 0.0001f)
        assertEquals(0f, model.points[0].yFraction, absoluteTolerance = 0.0001f)
        assertEquals(0.5f, model.points[1].xFraction, absoluteTolerance = 0.0001f)
        assertEquals(0.5f, model.points[1].yFraction, absoluteTolerance = 0.0001f)
        assertEquals(1f, model.points[2].xFraction, absoluteTolerance = 0.0001f)
        assertEquals(1f, model.points[2].yFraction, absoluteTolerance = 0.0001f)
    }

    @Test
    fun equalTimestampsAreCenteredOnXAxis() {
        val first = sample(timestamp = 1000, durationSeconds = 1200)
        val second = sample(timestamp = 1000, durationSeconds = 1800)

        val model = requireNotNull(durationChartModel(listOf(first, second)))

        assertEquals(listOf(0.5f, 0.5f), model.points.map { it.xFraction })
        assertEquals(0f, model.points[0].yFraction, absoluteTolerance = 0.0001f)
        assertEquals(1f, model.points[1].yFraction, absoluteTolerance = 0.0001f)
    }

    @Test
    fun equalDurationsAreCenteredOnYAxis() {
        val first = sample(timestamp = 1000, durationSeconds = 1200)
        val second = sample(timestamp = 3000, durationSeconds = 1200)

        val model = requireNotNull(durationChartModel(listOf(first, second)))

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
