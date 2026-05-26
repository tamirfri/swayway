package com.swayway.location

import com.google.android.gms.location.Priority
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals

class FusedLocationProviderImplTest {
    @Test
    fun currentLocationRequestRequiresFreshHighAccuracyFix() {
        val request = freshPreciseLocationRequest()

        assertEquals(Priority.PRIORITY_HIGH_ACCURACY, request.priority)
        assertEquals(0L, request.maxUpdateAgeMillis)
    }
}
