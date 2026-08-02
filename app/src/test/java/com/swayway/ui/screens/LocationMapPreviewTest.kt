package com.swayway.ui.screens

import com.swayway.domain.Location
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LocationMapPreviewTest {
    @Test
    fun mapTapAtCenterKeepsLocation() {
        val location = Location(latitude = 32.1191375, longitude = 34.8028928, name = "Home")

        val adjusted =
            assertNotNull(
                adjustedLocationForMapTap(
                    location = location,
                    tapX = 300f,
                    tapY = 120f,
                    widthPx = 600,
                    heightPx = 240,
                ),
            )

        assertEquals(location.latitude, adjusted.latitude, absoluteTolerance = 0.0000001)
        assertEquals(location.longitude, adjusted.longitude, absoluteTolerance = 0.0000001)
        assertEquals(location.name, adjusted.name)
    }

    @Test
    fun mapTapMovesLocationInExpectedDirection() {
        val location = Location(latitude = 32.1191375, longitude = 34.8028928, name = "Home")

        val adjusted =
            assertNotNull(
                adjustedLocationForMapTap(
                    location = location,
                    tapX = 600f,
                    tapY = 0f,
                    widthPx = 600,
                    heightPx = 240,
                ),
            )

        assertTrue(adjusted.latitude > location.latitude)
        assertTrue(adjusted.longitude > location.longitude)
        assertEquals(location.name, adjusted.name)
    }

    @Test
    fun mapTapRejectsEmptySize() {
        assertNull(
            adjustedLocationForMapTap(
                location = Location(latitude = 32.1191375, longitude = 34.8028928, name = "Home"),
                tapX = 0f,
                tapY = 0f,
                widthPx = 0,
                heightPx = 240,
            ),
        )
    }
}
