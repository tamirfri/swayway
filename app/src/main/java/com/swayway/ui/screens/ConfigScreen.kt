package com.swayway.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.rounded.AccessTime
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material.icons.rounded.Work
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.swayway.domain.ACTIVATION_RADIUS_STEP_METERS
import com.swayway.domain.AppConfig
import com.swayway.domain.Direction
import com.swayway.domain.DirectionTestResult
import com.swayway.domain.Location
import com.swayway.domain.LocationTarget
import com.swayway.domain.MAX_ACTIVATION_RADIUS_METERS
import com.swayway.domain.MAX_CHECK_INTERVAL_MINUTES
import com.swayway.domain.MIN_ACTIVATION_RADIUS_METERS
import com.swayway.domain.MIN_CHECK_INTERVAL_MINUTES
import com.swayway.domain.TimeWindow
import com.swayway.permissions.BackgroundAccess
import com.swayway.ui.viewmodel.PasteStatus
import com.swayway.ui.viewmodel.PendingLocation
import com.swayway.ui.viewmodel.TestStatus
import java.time.DayOfWeek
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun ConfigScreen(
    config: AppConfig,
    pendingLocation: PendingLocation?,
    pasteStatus: Map<LocationTarget, PasteStatus>,
    testStatus: Map<Direction, TestStatus>,
    onConfigChanged: (AppConfig) -> Unit,
    onApplyPendingLocationTo: (LocationTarget) -> Unit,
    onDismissPendingLocation: () -> Unit,
    onPasteForTarget: (String, LocationTarget) -> Unit,
    onDismissPasteStatus: (LocationTarget) -> Unit,
    onRunDirectionTest: (Direction) -> Unit,
    onDismissTestStatus: (Direction) -> Unit,
) {
    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
    ) {
        Text(
            text = "Route",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
        )
        Text(
            text = "Set the places SwayWay watches and the threshold that should trigger an alert.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        // Global confirmation card — Sharesheet path only. The user shared a
        // location from outside the screen (Maps app → Share → SwayWay), so
        // we don't know whether they meant Home or Work; the card asks.
        // Paste-into-section bypasses this entirely.
        if (pendingLocation != null) {
            Spacer(modifier = Modifier.height(16.dp))
            PendingLocationCard(
                pending = pendingLocation,
                onApplyTo = onApplyPendingLocationTo,
                onDismiss = onDismissPendingLocation,
            )
        }

        Spacer(modifier = Modifier.height(24.dp))
        HorizontalDivider()
        Spacer(modifier = Modifier.height(24.dp))

        // One hint card for the whole Locations group (was duplicated per
        // LocationSection before — same content twice was noise).
        LocationsHintCard()

        Spacer(modifier = Modifier.height(16.dp))

        LocationSection(
            title = "Home Location",
            icon = Icons.Rounded.Home,
            target = LocationTarget.Home,
            location = config.homeLocation,
            pasteStatus = pasteStatus[LocationTarget.Home] ?: PasteStatus.Idle,
            onLocationChanged = { onConfigChanged(config.copy(homeLocation = it)) },
            onPasteForTarget = onPasteForTarget,
            onDismissPasteStatus = onDismissPasteStatus,
        )

        Spacer(modifier = Modifier.height(24.dp))
        HorizontalDivider()
        Spacer(modifier = Modifier.height(24.dp))

        LocationSection(
            title = "Work Location",
            icon = Icons.Rounded.Work,
            target = LocationTarget.Work,
            location = config.workLocation,
            pasteStatus = pasteStatus[LocationTarget.Work] ?: PasteStatus.Idle,
            onLocationChanged = { onConfigChanged(config.copy(workLocation = it)) },
            onPasteForTarget = onPasteForTarget,
            onDismissPasteStatus = onDismissPasteStatus,
        )

        Spacer(modifier = Modifier.height(24.dp))
        HorizontalDivider()
        Spacer(modifier = Modifier.height(24.dp))

        WatchWindowsSection(config = config, onConfigChanged = onConfigChanged)

        Spacer(modifier = Modifier.height(24.dp))
        HorizontalDivider()
        Spacer(modifier = Modifier.height(24.dp))

        Text(
            text = "Route timing",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
        )

        Spacer(modifier = Modifier.height(8.dp))

        SettingHeader(
            icon = Icons.Rounded.Timer,
            label = "Commute Duration Target: ${config.alertThresholdMinutes} min",
            infoTitle = "Commute duration target",
            infoBody =
                "When the live commute duration is at or below this target, the " +
                    "first Telegram log message in the current watch window " +
                    "uses a normal notification. Later checks in the same " +
                    "window are sent silently so the chat record stays " +
                    "complete without buzzing the phone again.",
        )
        Slider(
            value = config.alertThresholdMinutes.toFloat(),
            onValueChange = { onConfigChanged(config.copy(alertThresholdMinutes = it.toInt())) },
            valueRange = 1f..40f,
            steps = 39,
        )

        Spacer(modifier = Modifier.height(24.dp))
        HorizontalDivider()
        Spacer(modifier = Modifier.height(24.dp))

        // Advanced section — collapsed by default. Houses everything most
        // users won't need to touch on first setup.
        AdvancedSection(
            config = config,
            testStatus = testStatus,
            onConfigChanged = onConfigChanged,
            onRunDirectionTest = onRunDirectionTest,
            onDismissTestStatus = onDismissTestStatus,
        )
    }
}

@Composable
private fun AdvancedSection(
    config: AppConfig,
    testStatus: Map<Direction, TestStatus>,
    onConfigChanged: (AppConfig) -> Unit,
    onRunDirectionTest: (Direction) -> Unit,
    onDismissTestStatus: (Direction) -> Unit,
) {
    Text(
        text = "Advanced",
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp),
    )
    Text(
        text = "Optional tuning. Defaults work for most setups.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )

    Spacer(modifier = Modifier.height(16.dp))

    val activationRadiusMeters =
        config.activationRadiusMeters.coerceIn(
            MIN_ACTIVATION_RADIUS_METERS,
            MAX_ACTIVATION_RADIUS_METERS,
        )
    SettingHeader(
        icon = Icons.Rounded.Map,
        label = "Activation Radius: ${String.format(Locale.US, "%.1f", activationRadiusMeters / 1000f)} km",
        infoTitle = "Activation radius",
        infoBody =
            "Maximum distance from a direction's origin (Home for Home→Work, " +
                "Work for Work→Home) at which the worker fires. Each tick " +
                "checks the phone's approximate location: outside this radius, " +
                "SwayWay skips the API call and waits for the next tick. " +
                "Approximate location is accurate to about 1-3 km, so 2 km " +
                "is the smallest useful radius.",
    )
    Slider(
        value = activationRadiusMeters,
        onValueChange = {
            onConfigChanged(
                config.copy(
                    activationRadiusMeters =
                        (it / ACTIVATION_RADIUS_STEP_METERS).roundToInt() *
                            ACTIVATION_RADIUS_STEP_METERS,
                ),
            )
        },
        // 2000 m floor matches the typical confidence interval of
        // ACCESS_COARSE_LOCATION fixes (cell+wifi). 5000 m ceiling — beyond
        // that the gate provides no useful API-quota savings. 5 intermediate
        // steps × 500 m = 7 discrete positions: 2000, 2500, …, 5000.
        valueRange = MIN_ACTIVATION_RADIUS_METERS..MAX_ACTIVATION_RADIUS_METERS,
        steps = 5,
    )

    Spacer(modifier = Modifier.height(16.dp))

    val checkIntervalMinutes =
        config.checkIntervalMinutes.coerceIn(
            MIN_CHECK_INTERVAL_MINUTES,
            MAX_CHECK_INTERVAL_MINUTES,
        )
    SettingHeader(
        icon = Icons.Rounded.Timer,
        label = "Upper Check Interval: $checkIntervalMinutes min",
        infoTitle = "Upper check interval",
        infoBody =
            "Maximum time between two route checks. The adaptive sampler can " +
                "shorten this when traffic is close to the threshold, but never " +
                "extend it past this value.",
    )
    Slider(
        value = checkIntervalMinutes.toFloat(),
        onValueChange = { onConfigChanged(config.copy(checkIntervalMinutes = it.toInt())) },
        valueRange = MIN_CHECK_INTERVAL_MINUTES.toFloat()..MAX_CHECK_INTERVAL_MINUTES.toFloat(),
        steps = 18,
    )

    Spacer(modifier = Modifier.height(24.dp))

    BackgroundAccessRows()

    Spacer(modifier = Modifier.height(24.dp))

    DirectionTestRow(
        testStatus = testStatus,
        onRunDirectionTest = onRunDirectionTest,
        onDismissTestStatus = onDismissTestStatus,
    )
}

/**
 * Two device-level switches the worker depends on to run reliably while
 * SwayWay isn't in the foreground:
 *
 * 1. **Background location** ("Allow all the time"): without it,
 *    FusedLocationProviderClient returns null in the worker and we can't
 *    gate route checks on activation radius — the worker still works but
 *    fires Routes calls regardless of where the user is, wasting quota.
 *
 * 2. **Battery optimization opt-out**: without it, Doze and app-standby
 *    can defer "check in 15 min" requests to the next maintenance window,
 *    making the cadence unpredictable.
 *
 * Each row reads its own state from [BackgroundAccess] on every composition
 * (cheap PackageManager call) so coming back from system Settings reflects
 * the new state without a manual refresh.
 */
@Composable
private fun BackgroundAccessRows() {
    val context = LocalContext.current
    val bgLocationGranted = BackgroundAccess.isBackgroundLocationGranted(context)
    val batteryOptDisabled = BackgroundAccess.isBatteryOptimizationDisabled(context)
    val backgroundReady = bgLocationGranted && batteryOptDisabled

    Text(
        text = "Background access",
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.Bold,
    )
    Text(
        text =
            "SwayWay needs both grants to fire reliably while the app isn't " +
                "open. Tap a row to open the system Settings page.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Text(
        text =
            if (backgroundReady) {
                "Current state: Good. Background checks can run reliably."
            } else {
                "Current state: Needs setup. Background checks may be delayed or skipped."
            },
        style = MaterialTheme.typography.bodySmall,
        fontWeight = FontWeight.SemiBold,
        color =
            if (backgroundReady) {
                Color(0xFF1B5E20)
            } else {
                MaterialTheme.colorScheme.error
            },
    )

    Spacer(modifier = Modifier.height(8.dp))

    BackgroundAccessRow(
        title = "Background location",
        description =
            if (bgLocationGranted) {
                "Good: SwayWay can read approximate location while not open."
            } else {
                "Needs setup: open Settings → Permissions → Location → Allow all the time."
            },
        granted = bgLocationGranted,
        onAction = { BackgroundAccess.openAppLocationSettings(context) },
    )

    Spacer(modifier = Modifier.height(8.dp))

    BackgroundAccessRow(
        title = "Battery optimization",
        description =
            if (batteryOptDisabled) {
                "Good: Android is not optimizing SwayWay's background work."
            } else {
                "Needs setup: Android may delay checks. Choose Unrestricted or Don't optimize."
            },
        granted = batteryOptDisabled,
        onAction = { BackgroundAccess.requestIgnoreBatteryOptimizations(context) },
    )
}

@Composable
private fun BackgroundAccessRow(
    title: String,
    description: String,
    granted: Boolean,
    onAction: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = if (granted) Icons.Rounded.Check else Icons.Rounded.Warning,
            contentDescription = null,
            tint =
                if (granted) {
                    Color(0xFF1B5E20)
                } else {
                    MaterialTheme.colorScheme.error
                },
        )
        Spacer(modifier = Modifier.width(8.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        OutlinedButton(onClick = onAction) {
            Text(if (granted) "Recheck" else "Open")
        }
    }
}

/**
 * Two manual-test buttons (H→W, W→H) at the bottom of Advanced. Each runs
 * a one-shot route check that bypasses watch-window timing but still
 * respects monitoring-paused, missing-location, activation-radius, and
 * missing-secrets gates. Result lands inline below the buttons until the
 * user dismisses or runs another test. Buttons disable while in flight to
 * prevent double-tap quota burn.
 */
@Composable
private fun DirectionTestRow(
    testStatus: Map<Direction, TestStatus>,
    onRunDirectionTest: (Direction) -> Unit,
    onDismissTestStatus: (Direction) -> Unit,
) {
    Text(
        text = "Test route",
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.Bold,
    )
    Text(
        text =
            "Run a one-shot check now, regardless of weekday/time. " +
                "Still requires monitoring on, locations set, secrets saved, " +
                "and the phone within the activation radius.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )

    Spacer(modifier = Modifier.height(8.dp))

    val homeStatus = testStatus[Direction.HomeToWork] ?: TestStatus.Idle
    val workStatus = testStatus[Direction.WorkToHome] ?: TestStatus.Idle

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(
            onClick = { onRunDirectionTest(Direction.HomeToWork) },
            enabled = homeStatus !is TestStatus.InFlight,
            modifier = Modifier.weight(1f),
        ) { Text("Test 🏠→🏢") }
        OutlinedButton(
            onClick = { onRunDirectionTest(Direction.WorkToHome) },
            enabled = workStatus !is TestStatus.InFlight,
            modifier = Modifier.weight(1f),
        ) { Text("Test 🏢→🏠") }
    }

    DirectionTestStatusLine(
        direction = Direction.HomeToWork,
        status = homeStatus,
        onDismiss = onDismissTestStatus,
    )
    DirectionTestStatusLine(
        direction = Direction.WorkToHome,
        status = workStatus,
        onDismiss = onDismissTestStatus,
    )
}

@Composable
private fun DirectionTestStatusLine(
    direction: Direction,
    status: TestStatus,
    onDismiss: (Direction) -> Unit,
) {
    when (status) {
        is TestStatus.Idle -> {
            Unit
        }

        is TestStatus.InFlight -> {
            Spacer(modifier = Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(modifier = Modifier.height(16.dp), strokeWidth = 2.dp)
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Testing ${direction.label()}…",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }

        is TestStatus.Completed -> {
            Spacer(modifier = Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "${direction.label()}: ${status.result.userMessage()}",
                    style = MaterialTheme.typography.bodySmall,
                    color =
                        if (status.result is DirectionTestResult.Success) {
                            MaterialTheme.colorScheme.onSurface
                        } else {
                            MaterialTheme.colorScheme.error
                        },
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = { onDismiss(direction) }) { Text("Dismiss") }
            }
        }
    }
}

private fun Direction.label(): String =
    when (this) {
        Direction.HomeToWork -> "🏠→🏢"
        Direction.WorkToHome -> "🏢→🏠"
    }

private fun DirectionTestResult.userMessage(): String =
    when (this) {
        is DirectionTestResult.MonitoringPaused -> {
            "Monitoring is paused. Enable it on the Dashboard."
        }

        is DirectionTestResult.MissingLocation -> {
            "Set Home and Work locations first."
        }

        is DirectionTestResult.LocationUnavailable -> {
            "Couldn't read the phone's location. Check location permission."
        }

        is DirectionTestResult.OutsideRadius -> {
            "${distanceMeters}m from $originName (radius ${radiusMeters}m). Get closer to test."
        }

        is DirectionTestResult.MissingSecrets -> {
            "Save Routes API key, Telegram bot token, and chat ID first."
        }

        is DirectionTestResult.RouteFailure -> {
            "Routes API failed: $cause"
        }

        is DirectionTestResult.Success -> {
            "$durationMinutes min ✅"
        }
    }

@Composable
private fun PendingLocationCard(
    pending: PendingLocation,
    onApplyTo: (LocationTarget) -> Unit,
    onDismiss: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors =
            CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.primaryContainer,
            ),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.LocationOn, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Got a location from Google Maps",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            when (pending) {
                is PendingLocation.Resolved -> {
                    if (!pending.name.isNullOrBlank()) {
                        Text(
                            text = pending.name,
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                    }
                    Text(
                        text = "%.6f, %.6f".format(pending.latLng.latitude, pending.latLng.longitude),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { onApplyTo(LocationTarget.Home) }) {
                            Text("Use as Home")
                        }
                        Button(onClick = { onApplyTo(LocationTarget.Work) }) {
                            Text("Use as Work")
                        }
                        TextButton(onClick = onDismiss) {
                            Text("Dismiss")
                        }
                    }
                }

                is PendingLocation.Unparseable -> {
                    Text(
                        text =
                            "Couldn't read coordinates from that share. Try long-pressing on the " +
                                "map and tapping the coordinates strip before sharing.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    TextButton(onClick = onDismiss) { Text("Dismiss") }
                }
            }
        }
    }
}

/**
 * One-line setting header with an inline info button. Keeping the API tiny
 * (label + info body) makes it cheap to add wherever a term might confuse a
 * user. The dialog is the conventional Material 3 pattern for "tap to learn
 * more"; tooltips on hover don't fit Android's tap model.
 */
@Composable
private fun SettingHeader(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    infoTitle: String,
    infoBody: String,
) {
    var showInfo by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null)
        Spacer(modifier = Modifier.width(8.dp))
        Text(text = label, modifier = Modifier.weight(1f))
        IconButton(onClick = { showInfo = true }) {
            Icon(
                imageVector = Icons.Outlined.Info,
                contentDescription = "About $infoTitle",
            )
        }
    }

    if (showInfo) {
        AlertDialog(
            onDismissRequest = { showInfo = false },
            title = { Text(infoTitle) },
            text = { Text(infoBody) },
            confirmButton = {
                TextButton(onClick = { showInfo = false }) { Text("Got it") }
            },
        )
    }
}

/**
 * One-time-shown hint card for the whole Locations group. Two primary
 * options ((1) Maps + (2) Paste) match the compact-row CTAs below; manual
 * entry is the implicit fallback offered by the Name/Lat/Lon fields.
 */
@Composable
private fun LocationsHintCard() {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors =
            CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.secondaryContainer,
            ),
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                text = "Setting a location — two options:",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text =
                    "1. Tap Maps¹ — long-press to drop a pin, tap Share, pick " +
                        "SwayWay. The card that pops up applies the location to " +
                        "Home or Work.\n" +
                        "2. Paste a Maps link or \"lat, lon\" pair into the field² — " +
                        "this section fills in.",
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

/**
 * Watch-windows editor: a weekday chip row plus one time-range row per
 * direction. The shared weekday set applies to both directions — the brief
 * frames "watch on these days" as one user concept, and exposing per-direction
 * weekdays would 2× the controls without a real-world commute pattern that
 * needs them. Each direction's window is independently nullable via the
 * Switch — toggling off means "don't ever watch this direction".
 */
@Composable
private fun WatchWindowsSection(
    config: AppConfig,
    onConfigChanged: (AppConfig) -> Unit,
) {
    Text(
        text = "Watch windows",
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
    )
    Text(
        text =
            "Days and times when SwayWay checks the route. Outside windows the " +
                "worker sleeps until the next start — no API quota burned.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )

    Spacer(modifier = Modifier.height(12.dp))

    SettingHeader(
        icon = Icons.Rounded.CalendarMonth,
        label = "Weekdays",
        infoTitle = "Watch weekdays",
        infoBody =
            "Days SwayWay watches your commute. Tap a chip to toggle. The " +
                "same set applies to both directions.",
    )
    WeekdayChipRow(
        selected = config.watchWeekdays,
        onChanged = { onConfigChanged(config.copy(watchWeekdays = it)) },
    )

    Spacer(modifier = Modifier.height(16.dp))

    DirectionWindowRow(
        title = "Home → Work",
        direction = Direction.HomeToWork,
        window = config.homeToWorkWindow,
        onWindowChanged = { onConfigChanged(config.copy(homeToWorkWindow = it)) },
    )

    Spacer(modifier = Modifier.height(12.dp))

    DirectionWindowRow(
        title = "Work → Home",
        direction = Direction.WorkToHome,
        window = config.workToHomeWindow,
        onWindowChanged = { onConfigChanged(config.copy(workToHomeWindow = it)) },
    )
}

/**
 * Sun-Sat chips. Sun-first matches the app's Sun-Thu default workweek and the
 * region's calendar convention. The underlying [DayOfWeek] is ISO (Mon=1),
 * so [WeekdayDisplayOrder] explicitly lists the presentation order.
 */
@Composable
private fun WeekdayChipRow(
    selected: Set<DayOfWeek>,
    onChanged: (Set<DayOfWeek>) -> Unit,
) {
    // Read locale through LocalLocale so a system-locale change recomposes
    // the chip labels rather than baking in stale defaults.
    val locale = LocalLocale.current.platformLocale
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        WeekdayDisplayOrder.forEach { day ->
            val isSelected = day in selected
            FilterChip(
                selected = isSelected,
                onClick = {
                    onChanged(if (isSelected) selected - day else selected + day)
                },
                label = { Text(day.shortLabel(locale)) },
            )
        }
    }
}

// Sun-first ordering matches the app's Sun-Thu workweek default and the
// region's calendar convention; ISO DayOfWeek.values() starts on Monday.
private val WeekdayDisplayOrder: List<DayOfWeek> =
    listOf(
        DayOfWeek.SUNDAY,
        DayOfWeek.MONDAY,
        DayOfWeek.TUESDAY,
        DayOfWeek.WEDNESDAY,
        DayOfWeek.THURSDAY,
        DayOfWeek.FRIDAY,
        DayOfWeek.SATURDAY,
    )

private fun DayOfWeek.shortLabel(locale: Locale): String = getDisplayName(TextStyle.SHORT, locale)

/**
 * One direction's row: a Switch toggles whether the direction is watched at
 * all (null window = never), and two time pills open Material 3 TimePicker
 * dialogs for start/end. Disabling a direction preserves the user's last
 * configured times — re-enabling restores them rather than snapping to a
 * default the user might not want.
 */
@Composable
private fun DirectionWindowRow(
    title: String,
    direction: Direction,
    window: TimeWindow?,
    onWindowChanged: (TimeWindow?) -> Unit,
) {
    // Remember the last non-null window per direction so toggling the switch
    // off and on again restores the user's choice instead of snapping back to
    // a hardcoded default. Keyed by direction so each row keeps its own.
    var lastWindow by remember(direction) {
        mutableStateOf(window ?: defaultWindowFor(direction))
    }
    if (window != null && window != lastWindow) {
        lastWindow = window
    }
    val enabled = window != null

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.AccessTime, contentDescription = null)
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.weight(1f),
        )
        Switch(
            checked = enabled,
            onCheckedChange = { checked ->
                onWindowChanged(if (checked) lastWindow else null)
            },
        )
    }

    if (window != null) {
        Spacer(modifier = Modifier.height(4.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            TimePill(
                label = "Start",
                hour = window.startHour,
                minute = window.startMinute,
                onChange = { newHour, newMinute ->
                    val newStart = newHour * 60 + newMinute
                    // Reject starts that don't precede the current end —
                    // TimeWindow's invariant rejects equal/inverted ranges.
                    if (newStart < window.endMinuteOfDay) {
                        onWindowChanged(window.copy(startMinuteOfDay = newStart))
                    }
                },
            )
            TimePill(
                label = "End",
                hour = window.endHour,
                minute = window.endMinute,
                onChange = { newHour, newMinute ->
                    val newEnd = newHour * 60 + newMinute
                    if (newEnd > window.startMinuteOfDay) {
                        onWindowChanged(window.copy(endMinuteOfDay = newEnd))
                    }
                },
            )
        }
    }
}

private fun defaultWindowFor(direction: Direction): TimeWindow =
    when (direction) {
        Direction.HomeToWork -> TimeWindow.ofHours(startHour = 8, endHour = 11)
        Direction.WorkToHome -> TimeWindow.ofHours(startHour = 16, endHour = 20)
    }

/**
 * A small button that displays a HH:MM label and opens a Material 3
 * TimePicker dialog on tap. Locale's 24h preference drives the picker mode
 * so users in 12h locales see AM/PM and 24h locales don't.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimePill(
    label: String,
    hour: Int,
    minute: Int,
    onChange: (hour: Int, minute: Int) -> Unit,
) {
    var showPicker by remember { mutableStateOf(false) }

    OutlinedButton(onClick = { showPicker = true }) {
        Text("$label  ${"%02d:%02d".format(hour, minute)}")
    }

    if (showPicker) {
        val pickerState =
            rememberTimePickerState(
                initialHour = hour,
                initialMinute = minute,
                is24Hour = true,
            )
        AlertDialog(
            onDismissRequest = { showPicker = false },
            title = { Text("$label time") },
            text = { TimePicker(state = pickerState) },
            confirmButton = {
                TextButton(onClick = {
                    onChange(pickerState.hour, pickerState.minute)
                    showPicker = false
                }) { Text("OK") }
            },
            dismissButton = {
                TextButton(onClick = { showPicker = false }) { Text("Cancel") }
            },
        )
    }
}

@Composable
fun LocationSection(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    target: LocationTarget,
    location: Location?,
    pasteStatus: PasteStatus,
    onLocationChanged: (Location) -> Unit,
    onPasteForTarget: (String, LocationTarget) -> Unit,
    onDismissPasteStatus: (LocationTarget) -> Unit,
) {
    val context = LocalContext.current

    // Hold raw text for each field locally so the user can type intermediate
    // values like "-", "34.", or "-33.85" without the field snapping back to
    // the last fully-parsed double. We only emit a domain Location when all
    // three fields are complete and parse cleanly — partial states stay here,
    // never flowing into AppConfig (which couldn't represent NaN coords
    // anyway, since kotlinx.serialization Json rejects special floats).
    var nameText by remember(location) { mutableStateOf(location?.name.orEmpty()) }
    var latText by remember(location) { mutableStateOf(location?.latitude?.toString().orEmpty()) }
    var lonText by remember(location) { mutableStateOf(location?.longitude?.toString().orEmpty()) }
    var pasteText by remember { mutableStateOf("") }

    fun emitIfComplete() {
        val lat = latText.toDoubleOrNull() ?: return
        val lon = lonText.toDoubleOrNull() ?: return
        if (nameText.isBlank()) return
        onLocationChanged(Location(latitude = lat, longitude = lon, name = nameText))
    }

    fun openInMaps() {
        // Center on the existing place if we have one; otherwise just open Maps.
        val uri =
            if (location != null && !location.latitude.isNaN() && !location.longitude.isNaN()) {
                val label = location.name.takeIf { it.isNotBlank() } ?: "SwayWay"
                Uri.parse("geo:${location.latitude},${location.longitude}?q=${location.latitude},${location.longitude}($label)")
            } else {
                Uri.parse("geo:0,0?q=")
            }
        val intent = Intent(Intent.ACTION_VIEW, uri)
        context.startActivity(Intent.createChooser(intent, "Open Google Maps"))
    }

    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null)
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        // (1) Maps button + (2) Paste field share one row to keep the section
        // compact. Numbering matches LocationsHintCard above. 2:1 weight
        // favors the paste field because it's typing-driven (long Maps URLs),
        // while the button only needs to show "(1) Maps". verticalAlignment=
        // Bottom aligns the button with the bottom of the OutlinedTextField
        // (taller because of its label slot).
        Row(verticalAlignment = Alignment.Bottom) {
            OutlinedButton(
                onClick = ::openInMaps,
                modifier = Modifier.weight(1f),
            ) {
                Icon(Icons.Rounded.Map, contentDescription = null)
                Spacer(modifier = Modifier.width(4.dp))
                Text("Maps¹")
            }
            Spacer(modifier = Modifier.width(8.dp))
            // Paste path: typed target → auto-applies to this section's slot
            // on success, surfaces a per-section Failure inline on parse
            // error. No global card, no Home/Work picker — the user already
            // told us which slot they meant by pasting here.
            OutlinedTextField(
                value = pasteText,
                onValueChange = { pasteText = it },
                label = { Text("Paste Maps link²") },
                placeholder = { Text("e.g. 32.0853, 34.7818") },
                modifier = Modifier.weight(2f),
                singleLine = true,
                enabled = pasteStatus !is PasteStatus.InFlight,
                trailingIcon = {
                    if (pasteText.isNotBlank() && pasteStatus !is PasteStatus.InFlight) {
                        TextButton(
                            onClick = {
                                onPasteForTarget(pasteText, target)
                                pasteText = ""
                            },
                        ) {
                            Text("Resolve")
                        }
                    }
                },
            )
        }

        PasteStatusLine(
            status = pasteStatus,
            onDismiss = { onDismissPasteStatus(target) },
        )

        Spacer(modifier = Modifier.height(16.dp))

        OutlinedTextField(
            value = nameText,
            onValueChange = {
                nameText = it
                emitIfComplete()
            },
            label = { Text("Name") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
        )

        Spacer(modifier = Modifier.height(8.dp))

        Row {
            OutlinedTextField(
                value = latText,
                onValueChange = {
                    latText = it
                    emitIfComplete()
                },
                label = { Text("Latitude") },
                modifier = Modifier.weight(1f),
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            )
            Spacer(modifier = Modifier.width(8.dp))
            OutlinedTextField(
                value = lonText,
                onValueChange = {
                    lonText = it
                    emitIfComplete()
                },
                label = { Text("Longitude") },
                modifier = Modifier.weight(1f),
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            )
        }
    }
}

/**
 * Inline feedback for the section's paste flow. Hidden in the Idle state;
 * shows a small spinner while resolving and an error line on failure with
 * a Dismiss button that resets the status.
 */
@Composable
private fun PasteStatusLine(
    status: PasteStatus,
    onDismiss: () -> Unit,
) {
    when (status) {
        is PasteStatus.Idle -> {
            Unit
        }

        is PasteStatus.InFlight -> {
            Spacer(modifier = Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(
                    modifier = Modifier.height(16.dp),
                    strokeWidth = 2.dp,
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Resolving…",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }

        is PasteStatus.Failure -> {
            Spacer(modifier = Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Couldn't read coordinates from that input.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = onDismiss) { Text("Dismiss") }
            }
        }
    }
}
