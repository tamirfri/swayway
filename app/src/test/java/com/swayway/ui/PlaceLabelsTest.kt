package com.swayway.ui

import com.swayway.domain.Direction
import com.swayway.domain.RouteSample
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.EnumSource
import kotlin.test.assertEquals

class PlaceLabelsTest {
    @ParameterizedTest
    @EnumSource(Direction::class)
    fun routeEmojiLabelShowsDirectionOnly(direction: Direction) {
        val expected =
            when (direction) {
                Direction.HomeToWork -> "🏠 → 🏢"
                Direction.WorkToHome -> "🏢 → 🏠"
            }

        assertEquals(expected, direction.routeEmojiLabel())
    }

    @Test
    fun routeEmojiLabelUsesSampleDirection() {
        val sample =
            RouteSample(
                timestamp = 0L,
                durationSeconds = 60,
                originName = "Long private home address",
                destinationName = "Long private work address",
                direction = Direction.WorkToHome,
            )

        assertEquals("🏢 → 🏠", sample.routeEmojiLabel())
    }
}
