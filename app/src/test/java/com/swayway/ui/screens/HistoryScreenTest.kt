package com.swayway.ui.screens

import com.swayway.domain.History
import com.swayway.domain.RouteSample
import com.swayway.domain.TriggerSource
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals

class HistoryScreenTest {
    @Test
    fun hiddenForecastsKeepLiveAndTestSamplesVisible() {
        val live = sample(id = 1, triggerSource = TriggerSource.Interval)
        val test = sample(id = 2, triggerSource = TriggerSource.Test)
        val forecast = sample(id = 3, triggerSource = TriggerSource.Forecast)

        val visibleHistory = History(listOf(live, test, forecast)).visibleForHistory(showForecasts = false)

        assertEquals(listOf(live, test), visibleHistory.samples)
    }

    @Test
    fun shownForecastsKeepAllSamplesVisible() {
        val live = sample(id = 1, triggerSource = TriggerSource.Interval)
        val forecast = sample(id = 2, triggerSource = TriggerSource.Forecast)

        val visibleHistory = History(listOf(live, forecast)).visibleForHistory(showForecasts = true)

        assertEquals(listOf(live, forecast), visibleHistory.samples)
    }

    private fun sample(
        id: Long,
        triggerSource: TriggerSource,
    ): RouteSample =
        RouteSample(
            id = id,
            timestamp = id * 1000,
            durationSeconds = id.toInt() * 60,
            triggerSource = triggerSource,
        )
}
