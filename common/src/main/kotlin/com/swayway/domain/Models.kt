package com.swayway.domain

import kotlinx.serialization.Serializable
import java.time.DayOfWeek
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes

@Serializable
data class Location(
    val latitude: Double,
    val longitude: Double,
    val name: String = "",
)

/**
 * Local-time interval [start, end). Both ends use minute-of-day precision
 * (24h, 0..1439). Used as a watch window for a commute direction. Stored as
 * minute-of-day rather than LocalTime to keep the type @Serializable without
 * a custom serializer — kotlinx.serialization supports primitives natively.
 */
@Serializable
data class TimeWindow(
    val startMinuteOfDay: Int,
    val endMinuteOfDay: Int,
) {
    init {
        require(startMinuteOfDay in 0..1439) {
            "startMinuteOfDay must be in 0..1439, was $startMinuteOfDay"
        }
        require(endMinuteOfDay in 0..1439) {
            "endMinuteOfDay must be in 0..1439, was $endMinuteOfDay"
        }
        require(startMinuteOfDay < endMinuteOfDay) {
            "endMinuteOfDay must be strictly after startMinuteOfDay (windows don't wrap midnight in v1)"
        }
    }

    val startHour: Int get() = startMinuteOfDay / 60
    val startMinute: Int get() = startMinuteOfDay % 60
    val endHour: Int get() = endMinuteOfDay / 60
    val endMinute: Int get() = endMinuteOfDay % 60

    companion object {
        /** Convenience for hour-aligned windows used in defaults. */
        fun ofHours(
            startHour: Int,
            endHour: Int,
        ): TimeWindow =
            TimeWindow(
                startMinuteOfDay = startHour * 60,
                endMinuteOfDay = endHour * 60,
            )
    }
}

/**
 * Direction of a commute. The brief's terminology — used for routing
 * (origin/destination) and for which window applies right now.
 */
enum class Direction { HomeToWork, WorkToHome }

val Direction.defaultWatchWindow: TimeWindow
    get() =
        when (this) {
            Direction.HomeToWork -> TimeWindow.ofHours(startHour = 8, endHour = 11)
            Direction.WorkToHome -> TimeWindow.ofHours(startHour = 16, endHour = 20)
        }

data class CommuteRoute(
    val origin: Location,
    val destination: Location,
)

const val ACTIVATION_RADIUS_MIN_METERS: Float = 2000f
const val ACTIVATION_RADIUS_MAX_METERS: Float = 5000f
const val ACTIVATION_RADIUS_STEP_METERS: Float = 500f
const val ACTIVATION_RADIUS_DEFAULT_METERS: Float = 3000f
const val MIN_CHECK_INTERVAL_LOWER_BOUND_MINUTES: Int = 1
const val MIN_CHECK_INTERVAL_UPPER_BOUND_MINUTES: Int = 5
const val MIN_CHECK_INTERVAL_DEFAULT_MINUTES: Int = 1
const val MAX_CHECK_INTERVAL_LOWER_BOUND_MINUTES: Int = MIN_CHECK_INTERVAL_UPPER_BOUND_MINUTES
const val MAX_CHECK_INTERVAL_UPPER_BOUND_MINUTES: Int = 20
const val MAX_CHECK_INTERVAL_DEFAULT_MINUTES: Int = 10
const val LEGACY_DURATION_TARGET_DEFAULT_MINUTES: Int = 30

/**
 * User-owned config. Every field here is set or modified by a UI surface
 * (or by the share/paste flows the user initiates). The worker reads this
 * but NEVER writes to it — write back would race with the user's draft and
 * silently discard in-progress edits. Worker-only bookkeeping lives in
 * [WorkerState] with its own DataStore.
 */
@Serializable
data class AppConfig(
    val homeLocation: Location? = null,
    val workLocation: Location? = null,
    // Maximum distance (meters) from a direction's origin location for the
    // worker to fire. Each tick checks the device's precise location —
    // outside this radius, the worker skips the Routes call. 3000m default
    // matches a comfortable "I'm in the neighborhood" threshold;
    // ConfigScreen exposes 2000-5000m.
    val activationRadiusMeters: Float = ACTIVATION_RADIUS_DEFAULT_METERS,
    val minCheckIntervalMinutes: Int = MIN_CHECK_INTERVAL_DEFAULT_MINUTES,
    val checkIntervalMinutes: Int = MAX_CHECK_INTERVAL_DEFAULT_MINUTES,
    val isMonitoringEnabled: Boolean = false,
    val telegramChatId: String? = null,
    // Compatibility-only fixed duration targets. Older persisted blobs used
    // one alertThresholdMinutes field; AppConfigJson migrates that value into
    // both direction slots on read. Runtime alerting now uses forecast-based
    // dynamic targets instead of these fields.
    val homeToWorkDurationTargetMinutes: Int = LEGACY_DURATION_TARGET_DEFAULT_MINUTES,
    val workToHomeDurationTargetMinutes: Int = LEGACY_DURATION_TARGET_DEFAULT_MINUTES,
    // Watch-window config (brief §7.1). Each direction owns its weekdays and
    // time range. Defaults mirror the brief: Sun-Thu, 08-11 home->work,
    // 16-20 work->home.
    val homeToWorkWeekdays: Set<DayOfWeek> = DEFAULT_WATCH_WEEKDAYS,
    val workToHomeWeekdays: Set<DayOfWeek> = DEFAULT_WATCH_WEEKDAYS,
    val homeToWorkWindow: TimeWindow? = Direction.HomeToWork.defaultWatchWindow,
    val workToHomeWindow: TimeWindow? = Direction.WorkToHome.defaultWatchWindow,
)

fun AppConfig.commuteRoute(direction: Direction): CommuteRoute? {
    val (origin, destination) =
        when (direction) {
            Direction.HomeToWork -> homeLocation to workLocation
            Direction.WorkToHome -> workLocation to homeLocation
        }
    if (origin == null || destination == null) return null
    return CommuteRoute(origin = origin, destination = destination)
}

internal fun AppConfig.weekdaysFor(direction: Direction): Set<DayOfWeek> =
    when (direction) {
        Direction.HomeToWork -> homeToWorkWeekdays
        Direction.WorkToHome -> workToHomeWeekdays
    }

internal fun AppConfig.windowFor(direction: Direction): TimeWindow? =
    when (direction) {
        Direction.HomeToWork -> homeToWorkWindow
        Direction.WorkToHome -> workToHomeWindow
    }

/**
 * The lower bound on organic adaptive checks — the user-configured
 * "Min Check Interval". When the live route is above the dynamic target by a
 * tiny amount, the worker still waits at least this long before trying again.
 */
fun AppConfig.minCheckDelay(): Duration =
    minCheckIntervalMinutes
        .coerceIn(MIN_CHECK_INTERVAL_LOWER_BOUND_MINUTES, MIN_CHECK_INTERVAL_UPPER_BOUND_MINUTES)
        .minutes

/**
 * The upper bound on the gap between two route checks — the user-configured
 * "Max Check Interval". The worker backs off to this when forecast data is
 * missing or the route is already good enough; the dashboard uses it to
 * project the next sample time.
 */
fun AppConfig.maxCheckDelay(): Duration =
    checkIntervalMinutes
        .coerceIn(MAX_CHECK_INTERVAL_LOWER_BOUND_MINUTES, MAX_CHECK_INTERVAL_UPPER_BOUND_MINUTES)
        .minutes

/**
 * Worker-owned bookkeeping persisted in its own DataStore. Split off from
 * [AppConfig] so the worker writing `lastLoudAtEpochMillis` after every
 * loud Telegram message doesn't churn the upstream `config` flow that
 * ConfigScreen's draft state depends on. Only the worker writes this; the
 * UI doesn't observe it.
 */
@Serializable
data class WorkerState(
    // Epoch millis of the most recent *loud* Telegram log message. Drives
    // the "loud once per window-day" rule — every check still sends a
    // message, but only the first one that crosses the dynamic go-out target
    // each window is loud. Silent log messages don't update this.
    val lastLoudAtEpochMillis: Long? = null,
)

data class Secrets(
    val googleRoutesApiKey: String? = null,
    val telegramBotToken: String? = null,
)

/**
 * Which configured place a user-supplied coordinate should be applied to.
 * Mirrors the brief's per-direction terminology so this folds cleanly into
 * the deferred sealed-ConfigChange work without a rename.
 */
enum class LocationTarget { Home, Work }

private val DEFAULT_WATCH_WEEKDAYS: Set<DayOfWeek> =
    setOf(
        DayOfWeek.SUNDAY,
        DayOfWeek.MONDAY,
        DayOfWeek.TUESDAY,
        DayOfWeek.WEDNESDAY,
        DayOfWeek.THURSDAY,
    )

fun String.trimToNull(): String? = trim().takeIf { it.isNotEmpty() }
