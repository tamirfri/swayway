package com.swayway.worker

import com.swayway.domain.AppConfig
import com.swayway.domain.Location
import com.swayway.domain.TimeWindow
import kotlinx.coroutines.flow.asFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import java.time.DayOfWeek
import kotlin.test.assertEquals

class CommuteWorkSchedulerTest {
    @ParameterizedTest
    @CsvSource(
        // monitoring, home, work, weekdays, h2w, w2h, expected
        "false, false, false, default, default, default, Cancel",
        "false, true,  true,  default, default, default, Cancel",
        "false, true,  false, default, morning, evening, Cancel",
        "false, false, true,  default, morning, evening, Cancel",
        "false, true,  true,  empty,   morning, evening, Cancel",
        "false, true,  true,  sunday,  none,    evening, Cancel",
        "false, true,  true,  sunday,  morning, none,    Cancel",
        "false, true,  true,  sunday,  none,    none,    Cancel",
        "true,  false, false, default, default, default, EnqueueImmediate",
        "true,  true,  true,  default, default, default, EnqueueImmediate",
        "true,  true,  false, default, morning, evening, EnqueueImmediate",
        "true,  false, true,  default, morning, evening, EnqueueImmediate",
        "true,  true,  true,  empty,   morning, evening, EnqueueImmediate",
        "true,  true,  true,  sunday,  none,    evening, EnqueueImmediate",
        "true,  true,  true,  sunday,  morning, none,    EnqueueImmediate",
        "true,  true,  true,  sunday,  none,    none,    EnqueueImmediate",
    )
    fun commuteWorkActionOnlyDependsOnMonitoring(
        monitoring: Boolean,
        hasHome: Boolean,
        hasWork: Boolean,
        weekdays: String,
        homeWindow: String,
        workWindow: String,
        expected: String,
    ) {
        val config =
            AppConfig(
                homeLocation = if (hasHome) Location(32.0, 34.0, "Home") else null,
                workLocation = if (hasWork) Location(32.1, 34.1, "Work") else null,
                isMonitoringEnabled = monitoring,
                homeToWorkWeekdays = weekdays(weekdays),
                workToHomeWeekdays = weekdays(weekdays),
                homeToWorkWindow = window(homeWindow),
                workToHomeWindow = window(workWindow),
            )

        assertEquals(expected, config.commuteWorkAction().name)
    }

    @Test
    fun syncCommuteWorkToPushesInitialSavedConfig() =
        runTest {
            val scheduler = RecordingCommuteWorkScheduler()
            val config = AppConfig(isMonitoringEnabled = true)

            listOf(config)
                .asFlow()
                .syncCommuteWorkTo(scheduler)
                .collect()

            assertEquals(listOf(config), scheduler.configs)
            assertEquals(listOf(CommuteWorkAction.EnqueueImmediate), scheduler.actions)
        }

    @Test
    fun syncCommuteWorkToSkipsIdenticalConfigs() =
        runTest {
            val scheduler = RecordingCommuteWorkScheduler()
            val off = AppConfig(isMonitoringEnabled = false)
            val on = off.copy(isMonitoringEnabled = true)

            listOf(off, off, on, on, off)
                .asFlow()
                .syncCommuteWorkTo(scheduler)
                .collect()

            assertEquals(listOf(off, on, off), scheduler.configs)
            assertEquals(
                listOf(
                    CommuteWorkAction.Cancel,
                    CommuteWorkAction.EnqueueImmediate,
                    CommuteWorkAction.Cancel,
                ),
                scheduler.actions,
            )
        }

    @Test
    fun syncCommuteWorkToReEnqueuesWhenRouteSettingsChangeWhileMonitoringIsOn() =
        runTest {
            val scheduler = RecordingCommuteWorkScheduler()
            val original =
                AppConfig(
                    isMonitoringEnabled = true,
                    homeToWorkWindow = TimeWindow.ofHours(8, 11),
                    workToHomeWindow = TimeWindow.ofHours(16, 20),
                )
            val changedHomeToWork = original.copy(homeToWorkWindow = TimeWindow.ofHours(10, 13))
            val changedWeekdays = changedHomeToWork.copy(homeToWorkWeekdays = setOf(DayOfWeek.SUNDAY))

            listOf(original, changedHomeToWork, changedWeekdays)
                .asFlow()
                .syncCommuteWorkTo(scheduler)
                .collect()

            assertEquals(listOf(original, changedHomeToWork, changedWeekdays), scheduler.configs)
            assertEquals(
                listOf(
                    CommuteWorkAction.EnqueueImmediate,
                    CommuteWorkAction.EnqueueImmediate,
                    CommuteWorkAction.EnqueueImmediate,
                ),
                scheduler.actions,
            )
        }

    @Test
    fun syncCommuteWorkToCancelsWhenMonitoringTurnsOffAfterSettingsChange() =
        runTest {
            val scheduler = RecordingCommuteWorkScheduler()
            val monitoring = AppConfig(isMonitoringEnabled = true)
            val changedWindow = monitoring.copy(homeToWorkWindow = TimeWindow.ofHours(10, 13))
            val paused = changedWindow.copy(isMonitoringEnabled = false)

            listOf(monitoring, changedWindow, paused)
                .asFlow()
                .syncCommuteWorkTo(scheduler)
                .collect()

            assertEquals(
                listOf(
                    CommuteWorkAction.EnqueueImmediate,
                    CommuteWorkAction.EnqueueImmediate,
                    CommuteWorkAction.Cancel,
                ),
                scheduler.actions,
            )
        }

    @Test
    fun syncCommuteWorkToRestartsAfterMonitoringTurnsBackOn() =
        runTest {
            val scheduler = RecordingCommuteWorkScheduler()
            val off = AppConfig(isMonitoringEnabled = false)
            val on = off.copy(isMonitoringEnabled = true)

            listOf(off, on, off, on)
                .asFlow()
                .syncCommuteWorkTo(scheduler)
                .collect()

            assertEquals(
                listOf(
                    CommuteWorkAction.Cancel,
                    CommuteWorkAction.EnqueueImmediate,
                    CommuteWorkAction.Cancel,
                    CommuteWorkAction.EnqueueImmediate,
                ),
                scheduler.actions,
            )
        }

    private fun weekdays(value: String): Set<DayOfWeek> =
        when (value) {
            "default" -> {
                setOf(
                    DayOfWeek.SUNDAY,
                    DayOfWeek.MONDAY,
                    DayOfWeek.TUESDAY,
                    DayOfWeek.WEDNESDAY,
                    DayOfWeek.THURSDAY,
                )
            }

            "empty" -> {
                emptySet()
            }

            "sunday" -> {
                setOf(DayOfWeek.SUNDAY)
            }

            else -> {
                error("unknown weekdays value: $value")
            }
        }

    private fun window(value: String): TimeWindow? =
        when (value) {
            "default" -> TimeWindow.ofHours(8, 11)
            "morning" -> TimeWindow.ofHours(10, 13)
            "evening" -> TimeWindow.ofHours(16, 20)
            "none" -> null
            else -> error("unknown window value: $value")
        }
}

private class RecordingCommuteWorkScheduler : CommuteWorkScheduler {
    val configs = mutableListOf<AppConfig>()
    val actions = mutableListOf<CommuteWorkAction>()

    override fun sync(config: AppConfig) {
        configs += config
        actions += config.commuteWorkAction()
    }
}
