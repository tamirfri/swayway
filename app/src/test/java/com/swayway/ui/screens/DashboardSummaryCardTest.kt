package com.swayway.ui.screens

import com.swayway.domain.Direction
import com.swayway.domain.RouteSample
import com.swayway.domain.TriggerSource
import com.swayway.domain.spacedRouteEmojiLabel
import org.junit.jupiter.api.Test
import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.test.assertEquals

class DashboardSummaryCardTest {
    private val zone = ZoneId.of("Asia/Jerusalem")

    @Test
    fun lastRouteSampleLabelShowsRouteDurationTimeAndSource() {
        val now = LocalDateTime.of(2026, 5, 28, 9, 0).atZone(zone)
        val sample =
            RouteSample(
                timestamp =
                    LocalDateTime
                        .of(2026, 5, 28, 8, 42)
                        .atZone(zone)
                        .toInstant()
                        .toEpochMilli(),
                durationSeconds = 25 * 60,
                triggerSource = TriggerSource.Interval,
                direction = Direction.HomeToWork,
            )

        assertEquals(
            "${Direction.HomeToWork.spacedRouteEmojiLabel()} 25.0m · 08:42 · Live",
            sample.lastRouteSampleLabel(now),
        )
    }
}
