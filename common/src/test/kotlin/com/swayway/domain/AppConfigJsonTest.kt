package com.swayway.domain

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import java.time.DayOfWeek
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class AppConfigJsonTest {
    @Test
    fun roundTripPreservesAllFields() {
        val config =
            AppConfig(
                homeLocation = Location(32.0, 34.0, "Home"),
                workLocation = Location(32.1, 34.1, "Work"),
                activationRadiusMeters = 2500f,
                minCheckIntervalMinutes = 3,
                checkIntervalMinutes = 15,
                isMonitoringEnabled = true,
                telegramChatId = "89317086",
                homeToWorkDurationTargetMinutes = 25,
                workToHomeDurationTargetMinutes = 35,
                homeToWorkWeekdays = setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY),
                workToHomeWeekdays = setOf(DayOfWeek.THURSDAY),
            )
        val encoded = AppConfigJson.encode(config)
        val decoded = AppConfigJson.decode(encoded)
        assertEquals(config, decoded)
    }

    @Test
    fun workerStateRoundTrip() {
        val state = WorkerState(lastLoudAtEpochMillis = 1_700_000_000_000L)
        val encoded = AppConfigJson.encode(state)
        val decoded = AppConfigJson.decodeWorkerState(encoded)
        assertEquals(state, decoded)
    }

    @Test
    fun workerStateIgnoresRemovedPinId() {
        val decoded =
            AppConfigJson.decodeWorkerState(
                """
                {
                  "lastLoudAtEpochMillis": 1700000000000,
                  "lastLoudMessageId": 4242
                }
                """.trimIndent(),
            )

        assertEquals(WorkerState(lastLoudAtEpochMillis = 1_700_000_000_000L), decoded)
    }

    @Test
    fun workerStateMalformedFallsBackToDefaults() {
        assertEquals(WorkerState(), AppConfigJson.decodeWorkerState(null))
        assertEquals(WorkerState(), AppConfigJson.decodeWorkerState(""))
        assertEquals(WorkerState(), AppConfigJson.decodeWorkerState("garbage"))
    }

    @Test
    fun unknownKeysFromOlderSchemaAreIgnored() {
        // The exact shape of a v1 (single-target/cooldown era) blob written by the previous
        // app version. Without ignoreUnknownKeys=true this throws and the
        // user loses every populated field on first launch of the new build.
        val v1Json =
            """
            {
              "homeLocation": {"latitude": 32.0, "longitude": 34.0, "name": "Home"},
              "workLocation": {"latitude": 32.1, "longitude": 34.1, "name": "Work"},
              "geofenceRadiusMeters": 100.0,
              "checkIntervalMinutes": 15,
              "isMonitoringEnabled": false,
              "telegramChatId": "89317086",
              "alertThresholdMinutes": 30,
              "lastAlertAtEpochMillis": null,
              "alertCooldownMinutes": 30,
              "homeToWorkWindow": {"startMinuteOfDay": 480, "endMinuteOfDay": 660},
              "workToHomeWindow": {"startMinuteOfDay": 960, "endMinuteOfDay": 1200}
            }
            """.trimIndent()

        val decoded = AppConfigJson.decode(v1Json)
        // The user's chat ID and locations must survive — that was the bug.
        assertEquals("89317086", decoded.telegramChatId)
        assertEquals(Location(32.0, 34.0, "Home"), decoded.homeLocation)
        assertEquals(Location(32.1, 34.1, "Work"), decoded.workLocation)
        // Field renames (e.g. geofenceRadiusMeters → activationRadiusMeters
        // and lastAlertAtEpochMillis → moved to WorkerState entirely) hit the
        // same unknown-key path; new-schema fields get defaults.
        assertEquals(AppConfig().activationRadiusMeters, decoded.activationRadiusMeters)
        assertEquals(AppConfig().minCheckIntervalMinutes, decoded.minCheckIntervalMinutes)
        assertEquals(AppConfig().homeToWorkWeekdays, decoded.homeToWorkWeekdays)
        assertEquals(AppConfig().workToHomeWeekdays, decoded.workToHomeWeekdays)
        assertEquals(30, decoded.homeToWorkDurationTargetMinutes)
        assertEquals(30, decoded.workToHomeDurationTargetMinutes)
    }

    @Test
    fun legacySingleTargetSeedsBothDirectionTargets() {
        val decoded =
            AppConfigJson.decode(
                """
                {
                  "alertThresholdMinutes": 25
                }
                """.trimIndent(),
            )

        assertEquals(25, decoded.homeToWorkDurationTargetMinutes)
        assertEquals(25, decoded.workToHomeDurationTargetMinutes)
    }

    @Test
    fun missingKeysFromOlderSchemaUseFieldDefaults() {
        // A v0 blob from before threshold and chat-id were added. Missing
        // fields should populate from AppConfig's primary-constructor defaults.
        val v0Json =
            """
            {
              "homeLocation": {"latitude": 1.0, "longitude": 2.0, "name": "X"}
            }
            """.trimIndent()

        val decoded = AppConfigJson.decode(v0Json)
        assertEquals(Location(1.0, 2.0, "X"), decoded.homeLocation)
        assertEquals(AppConfig().minCheckIntervalMinutes, decoded.minCheckIntervalMinutes)
        assertEquals(AppConfig().homeToWorkDurationTargetMinutes, decoded.homeToWorkDurationTargetMinutes)
        assertEquals(AppConfig().workToHomeDurationTargetMinutes, decoded.workToHomeDurationTargetMinutes)
        assertEquals(AppConfig().homeToWorkWeekdays, decoded.homeToWorkWeekdays)
        assertEquals(AppConfig().workToHomeWeekdays, decoded.workToHomeWeekdays)
    }

    @Test
    fun encodeWritesOnlyCurrentWeekdaySchema() {
        val encoded =
            AppConfigJson.encode(
                AppConfig(
                    homeToWorkWeekdays = setOf(DayOfWeek.MONDAY),
                    workToHomeWeekdays = setOf(DayOfWeek.TUESDAY),
                ),
            )
        val keys = Json.parseToJsonElement(encoded).jsonObject.keys

        assertTrue("watchWeekdays" !in keys)
        assertTrue("homeToWorkWeekdays" in keys)
        assertTrue("workToHomeWeekdays" in keys)
    }

    @Test
    fun encodeWritesCurrentDirectionTargetSchema() {
        val encoded =
            AppConfigJson.encode(
                AppConfig(
                    homeToWorkDurationTargetMinutes = 25,
                    workToHomeDurationTargetMinutes = 35,
                ),
            )
        val keys = Json.parseToJsonElement(encoded).jsonObject.keys

        assertTrue("alertThresholdMinutes" !in keys)
        assertTrue("homeToWorkDurationTargetMinutes" in keys)
        assertTrue("workToHomeDurationTargetMinutes" in keys)
    }

    @ParameterizedTest
    @ValueSource(
        strings = [
            "",
            " ",
            "not json at all",
            "{",
            "{\"homeLocation\":}",
            // null in a non-nullable field — kotlinx.serialization rejects this.
            "{\"geofenceRadiusMeters\":null}",
        ],
    )
    fun trulyMalformedInputFallsBackToDefaults(broken: String) {
        // We treat catastrophic decode failure the same as "no blob yet" —
        // returning defaults is better than crashing the worker on every
        // launch. This branch only fires when the JSON is genuinely
        // unrecoverable (missing braces, garbage, type mismatch). Schema
        // drift (unknown keys, missing keys) hits the happy path above.
        assertEquals(AppConfig(), AppConfigJson.decode(broken))
    }

    @Test
    fun nullInputReturnsDefaults() {
        // Mirrors the DataStore "no persisted blob yet" case.
        assertEquals(AppConfig(), AppConfigJson.decode(null))
    }

    @Test
    fun encodeProducesParseableOutput() {
        // Sanity pin: whatever we write must round-trip through our own
        // decoder. Catches any future @Serializable annotation drift.
        val encoded = AppConfigJson.encode(AppConfig())
        val decoded = AppConfigJson.decode(encoded)
        assertNotNull(decoded)
        assertEquals(AppConfig(), decoded)
    }
}
