package com.swayway.ui.screens

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MultiChoiceSegmentedButtonRow
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.fromHtml
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.swayway.R
import com.swayway.api.google.LatLng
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
import com.swayway.domain.compactRouteEmojiLabel
import com.swayway.domain.formatSampleDuration
import com.swayway.permissions.BackgroundAccess
import com.swayway.permissions.LocationPermissions
import com.swayway.ui.viewmodel.PasteStatus
import com.swayway.ui.viewmodel.PendingLocation
import com.swayway.ui.viewmodel.TestStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.net.URL
import java.time.DayOfWeek
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.PI
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.roundToInt
import kotlin.math.sinh
import kotlin.math.tan
import android.graphics.Color as AndroidColor

@Composable
fun ConfigScreen(
    config: AppConfig,
    pendingLocation: PendingLocation?,
    pasteStatus: PasteStatus,
    testStatus: Map<Direction, TestStatus>,
    onConfigChanged: (AppConfig) -> Unit,
    onUnsavedChangesChanged: (Boolean) -> Unit,
    onDismissPendingLocation: () -> Unit,
    onPasteForTarget: (String, LocationTarget) -> Unit,
    onDismissPasteStatus: () -> Unit,
    onRunDirectionTest: (Direction, AppConfig) -> Unit,
    onDismissTestStatus: (Direction) -> Unit,
) {
    // Initialize draft once; do not key on `config` so background writes (e.g.
    // chat-id discovery) don't reset user's in-progress edits. Absorb upstream
    // updates only when there are no unsaved changes — a write-collision
    // protection that keeps the user in control of their draft.
    var draftConfig by remember { mutableStateOf(config) }
    val hasUnsavedChanges = draftConfig != config

    LaunchedEffect(config) {
        if (!hasUnsavedChanges) draftConfig = config
    }

    fun saveDraft() {
        onConfigChanged(draftConfig)
        onUnsavedChangesChanged(false)
    }

    LaunchedEffect(hasUnsavedChanges) {
        onUnsavedChangesChanged(hasUnsavedChanges)
    }

    LaunchedEffect(pasteStatus) {
        if (pasteStatus is PasteStatus.Success) {
            draftConfig =
                draftConfig.withResolvedLocation(
                    target = pasteStatus.target,
                    latLng = pasteStatus.latLng,
                    sharedName = pasteStatus.name,
                )
            onDismissPasteStatus()
        }
    }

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
            text = "Set the places SwayWay watches and each direction's commute target.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(12.dp))
        SaveSettingsButton(
            hasUnsavedChanges = hasUnsavedChanges,
            onSave = ::saveDraft,
        )

        // Global confirmation card for Sharesheet input, where the target is
        // unknown until the user chooses.
        if (pendingLocation != null) {
            Spacer(modifier = Modifier.height(16.dp))
            PendingLocationCard(
                pending = pendingLocation,
                onApplyTo = { target ->
                    if (pendingLocation is PendingLocation.Resolved) {
                        draftConfig =
                            draftConfig.withResolvedLocation(
                                target = target,
                                latLng = pendingLocation.latLng,
                                sharedName = pendingLocation.name,
                            )
                    }
                    onDismissPendingLocation()
                },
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
            location = draftConfig.homeLocation,
            pasteStatus = pasteStatus.forTarget(LocationTarget.Home),
            onLocationChanged = { draftConfig = draftConfig.copy(homeLocation = it) },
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
            location = draftConfig.workLocation,
            pasteStatus = pasteStatus.forTarget(LocationTarget.Work),
            onLocationChanged = { draftConfig = draftConfig.copy(workLocation = it) },
            onPasteForTarget = onPasteForTarget,
            onDismissPasteStatus = onDismissPasteStatus,
        )

        Spacer(modifier = Modifier.height(24.dp))
        HorizontalDivider()
        Spacer(modifier = Modifier.height(24.dp))

        WatchWindowsSection(
            config = draftConfig,
            onConfigChanged = { draftConfig = it },
        )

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
            label = stringResource(R.string.commute_duration_targets_label),
            infoTitle = stringResource(R.string.commute_duration_target_info_title),
            infoBody = stringResource(R.string.commute_duration_target_info_body),
        )

        Spacer(modifier = Modifier.height(8.dp))

        DirectionDurationTargetSlider(
            title = "Home → Work",
            targetMinutes = draftConfig.homeToWorkDurationTargetMinutes,
            onTargetMinutesChanged = {
                draftConfig = draftConfig.copy(homeToWorkDurationTargetMinutes = it)
            },
        )

        Spacer(modifier = Modifier.height(8.dp))

        DirectionDurationTargetSlider(
            title = "Work → Home",
            targetMinutes = draftConfig.workToHomeDurationTargetMinutes,
            onTargetMinutesChanged = {
                draftConfig = draftConfig.copy(workToHomeDurationTargetMinutes = it)
            },
        )

        Spacer(modifier = Modifier.height(24.dp))
        HorizontalDivider()
        Spacer(modifier = Modifier.height(24.dp))

        // Advanced section — collapsed by default. Houses everything most
        // users won't need to touch on first setup.
        AdvancedSection(
            config = draftConfig,
            testStatus = testStatus,
            onConfigChanged = { draftConfig = it },
            onRunDirectionTest = { direction ->
                // Test buttons commit the user's draft first so the test
                // exercises what's on screen, not the last persisted snapshot.
                if (hasUnsavedChanges) saveDraft()
                onRunDirectionTest(direction, draftConfig)
            },
            onDismissTestStatus = onDismissTestStatus,
        )

        Spacer(modifier = Modifier.height(24.dp))
        SaveSettingsButton(
            hasUnsavedChanges = hasUnsavedChanges,
            onSave = ::saveDraft,
        )
    }
}

@Composable
private fun SaveSettingsButton(
    hasUnsavedChanges: Boolean,
    onSave: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.End,
    ) {
        Button(
            onClick = onSave,
            enabled = hasUnsavedChanges,
        ) {
            Text(if (hasUnsavedChanges) "Save settings" else "Settings saved")
        }
    }
}

@Composable
private fun DirectionDurationTargetSlider(
    title: String,
    targetMinutes: Int,
    onTargetMinutesChanged: (Int) -> Unit,
) {
    Text(
        text = "$title target: $targetMinutes min",
        style = MaterialTheme.typography.bodyMedium,
        fontWeight = FontWeight.SemiBold,
    )
    Slider(
        value = targetMinutes.toFloat(),
        onValueChange = { onTargetMinutesChanged(it.roundToInt()) },
        valueRange = 1f..40f,
        steps = 38,
    )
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
        label =
            stringResource(
                R.string.activation_radius_slider_label,
                activationRadiusMeters.roundToInt().formatDistance(),
            ),
        infoTitle = stringResource(R.string.activation_radius_info_title),
        infoBody = stringResource(R.string.activation_radius_info_body),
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
        // 2000 m floor still gives a little room for GPS jitter and office
        // campuses. 5000 m ceiling — beyond that the gate provides no useful
        // API-quota savings. 5 intermediate steps × 500 m = 7 positions.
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
        label = stringResource(R.string.max_check_interval_slider_label, checkIntervalMinutes),
        infoTitle = stringResource(R.string.adaptive_sampling_info_title),
        infoBody = stringResource(R.string.adaptive_sampling_info_body),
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
 * Device-level switches the worker depends on to run reliably while
 * SwayWay isn't in the foreground:
 *
 * 1. **Precise location**: without it, the activation-radius gate can reject
 *    valid checks because approximate fixes may point outside the 2-5km
 *    radius even when the phone is at the configured place.
 *
 * 2. **Background location** ("Allow all the time"): without it,
 *    FusedLocationProviderClient returns null in the worker and we can't
 *    gate route checks on activation radius.
 *
 * 3. **Battery optimization opt-out**: without it, Doze and app-standby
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
    val preciseLocationGranted = LocationPermissions.isPreciseForegroundGranted(context)
    val bgLocationGranted = BackgroundAccess.isBackgroundLocationGranted(context)
    val batteryOptDisabled = BackgroundAccess.isBatteryOptimizationDisabled(context)
    val backgroundReady = preciseLocationGranted && bgLocationGranted && batteryOptDisabled

    Text(
        text = "Background access",
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.Bold,
    )
    Text(
        text =
            "SwayWay needs these grants to fire reliably while the app isn't " +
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
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.error
            },
    )

    Spacer(modifier = Modifier.height(8.dp))

    BackgroundAccessRow(
        title = "Precise location",
        description =
            if (preciseLocationGranted) {
                "Good: SwayWay can compare the phone to your activation radius."
            } else {
                "Needs setup: choose Location → Allow all the time → Use precise location."
            },
        granted = preciseLocationGranted,
        onAction = { BackgroundAccess.openAppLocationSettings(context) },
    )

    Spacer(modifier = Modifier.height(8.dp))

    BackgroundAccessRow(
        title = "Background location",
        description =
            if (bgLocationGranted) {
                "Good: SwayWay can read location while not open."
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
                    MaterialTheme.colorScheme.primary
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
        ) { Text("Test ${Direction.HomeToWork.compactRouteEmojiLabel()}") }
        OutlinedButton(
            onClick = { onRunDirectionTest(Direction.WorkToHome) },
            enabled = workStatus !is TestStatus.InFlight,
            modifier = Modifier.weight(1f),
        ) { Text("Test ${Direction.WorkToHome.compactRouteEmojiLabel()}") }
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
                    text = "Testing ${direction.compactRouteEmojiLabel()}…",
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
                    text = "${direction.compactRouteEmojiLabel()}: ${status.result.userMessage(direction)}",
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

internal fun DirectionTestResult.userMessage(direction: Direction): String =
    when (this) {
        is DirectionTestResult.MonitoringPaused -> {
            "Monitoring is paused. Enable it on the Dashboard."
        }

        is DirectionTestResult.MissingLocation -> {
            "Set Home and Work locations first."
        }

        is DirectionTestResult.LocationUnavailable -> {
            "Couldn't read precise phone location. Check Location permission."
        }

        is DirectionTestResult.OutsideRadius -> {
            val originLabel = direction.originLabel()
            "${distanceMeters.formatDistance()} from $originLabel " +
                "(radius ${radiusMeters.formatDistance()}). Get closer to $originLabel."
        }

        is DirectionTestResult.MissingSecrets -> {
            "Save Routes API key, Telegram bot token, and chat ID first."
        }

        is DirectionTestResult.RouteFailure -> {
            "Routes API failed: $cause"
        }

        is DirectionTestResult.Success -> {
            "${durationSeconds.formatSampleDuration()} ✅"
        }
    }

internal fun Int.formatDistance(): String =
    if (this >= METERS_PER_KILOMETER) {
        val kilometers =
            String
                .format(Locale.US, "%.1f", this / METERS_PER_KILOMETER.toDouble())
                .removeSuffix(".0")
        "$kilometers km"
    } else {
        "$this m"
    }

private fun Direction.originLabel(): String =
    when (this) {
        Direction.HomeToWork -> "Home"
        Direction.WorkToHome -> "Work"
    }

private const val METERS_PER_KILOMETER = 1_000

private fun PasteStatus.forTarget(target: LocationTarget): PasteStatus =
    when (this) {
        PasteStatus.Idle -> PasteStatus.Idle
        is PasteStatus.InFlight -> if (this.target == target) this else PasteStatus.Idle
        is PasteStatus.Failure -> if (this.target == target) this else PasteStatus.Idle
        is PasteStatus.Success -> if (this.target == target) this else PasteStatus.Idle
    }

private fun AppConfig.withResolvedLocation(
    target: LocationTarget,
    latLng: LatLng,
    sharedName: String?,
): AppConfig {
    val name =
        sharedName?.takeIf { it.isNotBlank() }
            ?: when (target) {
                LocationTarget.Home -> homeLocation?.name?.takeIf { it.isNotBlank() } ?: "Home"
                LocationTarget.Work -> workLocation?.name?.takeIf { it.isNotBlank() } ?: "Work"
            }
    val location =
        Location(
            latitude = latLng.latitude,
            longitude = latLng.longitude,
            name = name,
        )
    return when (target) {
        LocationTarget.Home -> copy(homeLocation = location)
        LocationTarget.Work -> copy(workLocation = location)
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
            // fromHtml renders <b>/<i> tags; on tag-free strings it returns
            // a plain AnnotatedString, so plain-text callers don't pay any
            // price for going through it.
            text = { Text(AnnotatedString.fromHtml(infoBody)) },
            confirmButton = {
                TextButton(onClick = { showInfo = false }) { Text("Got it") }
            },
        )
    }
}

/**
 * One-time-shown hint card for the whole Locations group. Two primary
 * options ((1) Maps + (2) Paste) match the CTAs below; manual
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
                        "2. Paste a Maps link or \"lat, lon\" pair into the field², " +
                        "then tap Resolve.",
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

/**
 * Watch-windows editor: one weekday chip row and one time-range row per
 * direction. A direction with no selected days or no time window has no watch
 * window.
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

    DirectionWindowRow(
        title = "Home → Work",
        direction = Direction.HomeToWork,
        weekdays = config.homeToWorkWeekdays,
        window = config.homeToWorkWindow,
        onWeekdaysChanged = { onConfigChanged(config.copy(homeToWorkWeekdays = it)) },
        onWindowChanged = { onConfigChanged(config.copy(homeToWorkWindow = it)) },
    )

    Spacer(modifier = Modifier.height(12.dp))

    DirectionWindowRow(
        title = "Work → Home",
        direction = Direction.WorkToHome,
        weekdays = config.workToHomeWeekdays,
        window = config.workToHomeWindow,
        onWeekdaysChanged = { onConfigChanged(config.copy(workToHomeWeekdays = it)) },
        onWindowChanged = { onConfigChanged(config.copy(workToHomeWindow = it)) },
    )
}

/**
 * Sun-Sat button group. Sun-first matches the app's Sun-Thu default workweek and the
 * region's calendar convention. The underlying [DayOfWeek] is ISO (Mon=1),
 * so [WeekdayDisplayOrder] explicitly lists the presentation order.
 */
@Composable
private fun WeekdayButtonGroup(
    selected: Set<DayOfWeek>,
    onChanged: (Set<DayOfWeek>) -> Unit,
) {
    val locale = LocalLocale.current.platformLocale
    MultiChoiceSegmentedButtonRow(
        modifier = Modifier.fillMaxWidth(),
        space = 0.dp,
    ) {
        WeekdayDisplayOrder.forEachIndexed { index, day ->
            val isSelected = day in selected
            SegmentedButton(
                checked = isSelected,
                onCheckedChange = { checked ->
                    onChanged(if (checked) selected + day else selected - day)
                },
                shape = SegmentedButtonDefaults.itemShape(index = index, count = WeekdayDisplayOrder.size),
                modifier =
                    Modifier
                        .weight(1f)
                        .semantics { contentDescription = day.fullLabel(locale) },
                contentPadding = PaddingValues(horizontal = 0.dp),
                icon = {},
                label = {
                    Text(
                        text = day.narrowLabel(locale),
                        maxLines = 1,
                    )
                },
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

private fun DayOfWeek.narrowLabel(locale: Locale): String = getDisplayName(TextStyle.NARROW, locale)

private fun DayOfWeek.fullLabel(locale: Locale): String = getDisplayName(TextStyle.FULL, locale)

/**
 * One direction's row: the weekday button group chooses the active days, a
 * Switch toggles whether the direction has a time window, and two time pills
 * open Material 3 TimePicker dialogs for start/end. Disabling the window
 * preserves the user's last configured times — re-enabling restores them
 * rather than snapping to a default the user might not want.
 */
@Composable
private fun DirectionWindowRow(
    title: String,
    direction: Direction,
    weekdays: Set<DayOfWeek>,
    window: TimeWindow?,
    onWeekdaysChanged: (Set<DayOfWeek>) -> Unit,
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
        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.CalendarMonth, contentDescription = null)
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "Days",
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f),
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
        WeekdayButtonGroup(
            selected = weekdays,
            onChanged = onWeekdaysChanged,
        )
        Spacer(modifier = Modifier.height(8.dp))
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
 * TimePicker dialog on tap. The user's system clock-format preference
 * (Settings → Display → Use 24-hour format) drives the picker mode so 12h
 * users see AM/PM and 24h users see 0-23.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimePill(
    label: String,
    hour: Int,
    minute: Int,
    onChange: (hour: Int, minute: Int) -> Unit,
) {
    val context = LocalContext.current
    val use24Hour =
        android.text.format.DateFormat
            .is24HourFormat(context)
    var showPicker by remember { mutableStateOf(false) }

    OutlinedButton(onClick = { showPicker = true }) {
        // Locale.ROOT keeps Western digits even on Arabic/Persian/Hindi devices.
        Text("$label  ${String.format(Locale.ROOT, "%02d:%02d", hour, minute)}")
    }

    if (showPicker) {
        val pickerState =
            rememberTimePickerState(
                initialHour = hour,
                initialMinute = minute,
                is24Hour = use24Hour,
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
    onDismissPasteStatus: () -> Unit,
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
    var pasteText by remember(target) { mutableStateOf("") }

    // Clear the input only on terminal Success. Synchronously clearing on
    // Resolve tap loses the input on Failure — the user couldn't see what
    // they pasted to retry. We deliberately do NOT clear on Idle/Failure —
    // user can edit the failed input in place and tap Resolve again.
    LaunchedEffect(pasteStatus) {
        if (pasteStatus is PasteStatus.Success) {
            pasteText = ""
        }
    }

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

        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedButton(
                onClick = ::openInMaps,
                modifier = Modifier.height(COMPACT_CONTROL_HEIGHT),
            ) {
                Icon(Icons.Rounded.Map, contentDescription = null)
                Spacer(modifier = Modifier.width(4.dp))
                Text("Maps¹")
            }
            Spacer(modifier = Modifier.width(8.dp))
            CompactPasteField(
                value = pasteText,
                onValueChange = { pasteText = it },
                status = pasteStatus,
                onResolve = { onPasteForTarget(pasteText, target) },
                modifier = Modifier.weight(1f),
            )
        }

        PasteStatusLine(
            status = pasteStatus,
            onDismiss = onDismissPasteStatus,
        )

        LocationMapPreview(
            location = location,
            onLocationChanged = onLocationChanged,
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

@Composable
private fun CompactPasteField(
    value: String,
    onValueChange: (String) -> Unit,
    status: PasteStatus,
    onResolve: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isResolving = status is PasteStatus.InFlight
    val colors = MaterialTheme.colorScheme
    val textStyle = MaterialTheme.typography.bodySmall.copy(color = colors.onSurface)

    Row(
        modifier =
            modifier
                .height(COMPACT_CONTROL_HEIGHT)
                .border(
                    width = 1.dp,
                    color = colors.outline,
                    shape = RoundedCornerShape(COMPACT_CONTROL_HEIGHT / 2),
                ).padding(start = 12.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(modifier = Modifier.weight(1f)) {
            if (value.isBlank()) {
                Text(
                    text = "Paste Maps link²",
                    style = textStyle,
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                )
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                modifier = Modifier.fillMaxWidth(),
                textStyle = textStyle,
                singleLine = true,
                enabled = !isResolving,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
            )
        }
        Spacer(modifier = Modifier.width(4.dp))
        if (isResolving) {
            CircularProgressIndicator(
                modifier = Modifier.height(16.dp),
                strokeWidth = 2.dp,
            )
        } else {
            TextButton(
                onClick = onResolve,
                enabled = value.isNotBlank(),
                contentPadding = PaddingValues(horizontal = 8.dp),
                modifier = Modifier.height(COMPACT_CONTROL_HEIGHT),
            ) {
                Text("Resolve")
            }
        }
    }
}

@Composable
private fun LocationMapPreview(
    location: Location?,
    onLocationChanged: (Location) -> Unit,
) {
    if (location == null) return
    if (location.latitude !in -90.0..90.0 || location.longitude !in -180.0..180.0) return

    val cachedMapImage = remember(location) { MapPreviewCache.get(location) }
    val mapImage by produceState<MapPreviewImage>(initialValue = cachedMapImage ?: MapPreviewImage.Loading, key1 = location) {
        if (cachedMapImage == null) {
            val rendered =
                withContext(Dispatchers.IO) {
                    location
                        .renderMapPreviewImage()
                        ?.let(MapPreviewImage::Loaded)
                        ?: MapPreviewImage.Unavailable
                }
            // Only cache successes — caching Unavailable would preserve a transient
            // tile-fetch failure for the lifetime of the process.
            if (rendered is MapPreviewImage.Loaded) {
                MapPreviewCache.put(location, rendered)
            }
            value = rendered
        }
    }

    Spacer(modifier = Modifier.height(8.dp))
    Text(
        text = "%.6f, %.6f".format(Locale.US, location.latitude, location.longitude),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Spacer(modifier = Modifier.height(4.dp))
    Box(
        modifier =
            Modifier
                .fillMaxWidth()
                .height(MAP_PREVIEW_HEIGHT)
                .clip(MAP_PREVIEW_SHAPE)
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MAP_PREVIEW_SHAPE)
                .pointerInput(location) {
                    detectTapGestures { offset ->
                        adjustedLocationForMapTap(
                            location = location,
                            tapX = offset.x,
                            tapY = offset.y,
                            widthPx = size.width,
                            heightPx = size.height,
                        )?.let(onLocationChanged)
                    }
                },
        contentAlignment = Alignment.Center,
    ) {
        when (val image = mapImage) {
            MapPreviewImage.Loading -> {
                Text(
                    text = "Loading map...",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            MapPreviewImage.Unavailable -> {
                Text(
                    text = "Map unavailable",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            is MapPreviewImage.Loaded -> {
                Image(
                    bitmap = image.bitmap,
                    contentDescription = null,
                    contentScale = ContentScale.FillBounds,
                    modifier = Modifier.fillMaxSize(),
                )
                Text(
                    text = "© OpenStreetMap",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White,
                    modifier =
                        Modifier
                            .align(Alignment.BottomEnd)
                            .background(Color.Black.copy(alpha = 0.55f))
                            .padding(horizontal = 4.dp, vertical = 2.dp),
                )
            }
        }
    }
}

private sealed interface MapPreviewImage {
    data object Loading : MapPreviewImage

    data object Unavailable : MapPreviewImage

    data class Loaded(
        val bitmap: ImageBitmap,
    ) : MapPreviewImage
}

private object MapPreviewCache {
    private const val MAX_IMAGES = 8

    private val images =
        object : LinkedHashMap<Location, MapPreviewImage>(MAX_IMAGES, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Location, MapPreviewImage>?): Boolean = size > MAX_IMAGES
        }

    @Synchronized
    fun get(location: Location): MapPreviewImage? = images[location]

    @Synchronized
    fun put(
        location: Location,
        image: MapPreviewImage,
    ) {
        images[location] = image
    }
}

// suspend so the loop is cooperatively cancellable: every tile fetch is
// preceded by ensureActive(), so when the user taps the map quickly and
// produceState cancels the in-flight producer, the loop exits at the next
// tile boundary instead of running through up to 8 blocking fetches × 5s.
private suspend fun Location.renderMapPreviewImage(): ImageBitmap? {
    val center = slippyPixel(latitude = latitude, longitude = longitude, zoom = MAP_TILE_ZOOM)
    val left = center.x - MAP_PREVIEW_PIXEL_WIDTH / 2.0
    val top = center.y - MAP_PREVIEW_PIXEL_HEIGHT / 2.0
    val firstTileX = floor(left / MAP_TILE_SIZE).toInt()
    val lastTileX = floor((left + MAP_PREVIEW_PIXEL_WIDTH) / MAP_TILE_SIZE).toInt()
    val firstTileY = floor(top / MAP_TILE_SIZE).toInt()
    val lastTileY = floor((top + MAP_PREVIEW_PIXEL_HEIGHT) / MAP_TILE_SIZE).toInt()
    val bitmap = Bitmap.createBitmap(MAP_PREVIEW_PIXEL_WIDTH, MAP_PREVIEW_PIXEL_HEIGHT, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    canvas.drawColor(AndroidColor.rgb(54, 55, 58))

    for (tileY in firstTileY..lastTileY) {
        for (tileX in firstTileX..lastTileX) {
            currentCoroutineContext().ensureActive()
            val tile = fetchMapTile(tileX = tileX, tileY = tileY, zoom = MAP_TILE_ZOOM) ?: continue
            val x = (tileX * MAP_TILE_SIZE - left).toFloat()
            val y = (tileY * MAP_TILE_SIZE - top).toFloat()
            canvas.drawBitmap(tile, x, y, null)
        }
    }

    drawMapMarker(canvas)
    return bitmap.asImageBitmap()
}

private fun fetchMapTile(
    tileX: Int,
    tileY: Int,
    zoom: Int,
): Bitmap? {
    val tileCount = 1 shl zoom
    if (tileY !in 0 until tileCount) return null
    val wrappedTileX = ((tileX % tileCount) + tileCount) % tileCount
    val connection =
        URL("https://tile.openstreetmap.org/$zoom/$wrappedTileX/$tileY.png")
            .openConnection()
    connection.setRequestProperty("User-Agent", MAP_TILE_USER_AGENT)
    connection.connectTimeout = MAP_TILE_TIMEOUT_MILLIS
    connection.readTimeout = MAP_TILE_TIMEOUT_MILLIS
    return runCatching {
        connection.getInputStream().use(BitmapFactory::decodeStream)
    }.getOrNull()
}

private fun drawMapMarker(canvas: Canvas) {
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    val x = MAP_PREVIEW_PIXEL_WIDTH / 2f
    val y = MAP_PREVIEW_PIXEL_HEIGHT / 2f
    paint.color = AndroidColor.WHITE
    canvas.drawCircle(x, y, 15f, paint)
    paint.color = AndroidColor.rgb(220, 38, 38)
    canvas.drawCircle(x, y, 11f, paint)
    paint.color = AndroidColor.WHITE
    canvas.drawCircle(x, y, 4f, paint)
}

internal fun adjustedLocationForMapTap(
    location: Location,
    tapX: Float,
    tapY: Float,
    widthPx: Int,
    heightPx: Int,
): Location? {
    if (widthPx <= 0 || heightPx <= 0) return null
    val center = slippyPixel(latitude = location.latitude, longitude = location.longitude, zoom = MAP_TILE_ZOOM)
    val x =
        center.x +
            tapX.coerceIn(0f, widthPx.toFloat()) / widthPx * MAP_PREVIEW_PIXEL_WIDTH -
            MAP_PREVIEW_PIXEL_WIDTH / 2.0
    val y =
        center.y +
            tapY.coerceIn(0f, heightPx.toFloat()) / heightPx * MAP_PREVIEW_PIXEL_HEIGHT -
            MAP_PREVIEW_PIXEL_HEIGHT / 2.0
    val coordinate = coordinateFromSlippyPixel(MapPixel(x = x, y = y), MAP_TILE_ZOOM)
    return location.copy(latitude = coordinate.latitude, longitude = coordinate.longitude)
}

private fun slippyPixel(
    latitude: Double,
    longitude: Double,
    zoom: Int,
): MapPixel {
    val sinProjection =
        ln(
            tan(latitude * PI / 180.0) +
                1.0 / cos(latitude * PI / 180.0),
        )
    val scale = (1 shl zoom) * MAP_TILE_SIZE
    return MapPixel(
        x = (longitude + 180.0) / 360.0 * scale,
        y = (1.0 - sinProjection / PI) / 2.0 * scale,
    )
}

private fun coordinateFromSlippyPixel(
    pixel: MapPixel,
    zoom: Int,
): MapCoordinate {
    val scale = (1 shl zoom) * MAP_TILE_SIZE
    val longitude = pixel.x / scale * 360.0 - 180.0
    val mercator = PI - 2.0 * PI * pixel.y / scale
    val latitude = 180.0 / PI * atan(sinh(mercator))
    return MapCoordinate(latitude = latitude, longitude = longitude)
}

private data class MapPixel(
    val x: Double,
    val y: Double,
)

private data class MapCoordinate(
    val latitude: Double,
    val longitude: Double,
)

private val COMPACT_CONTROL_HEIGHT = 40.dp
private val MAP_PREVIEW_HEIGHT = 120.dp
private val MAP_PREVIEW_SHAPE = RoundedCornerShape(8.dp)
private const val MAP_PREVIEW_PIXEL_WIDTH = 600
private const val MAP_PREVIEW_PIXEL_HEIGHT = 240
private const val MAP_TILE_SIZE = 256
private const val MAP_TILE_ZOOM = 16
private const val MAP_TILE_TIMEOUT_MILLIS = 5_000
private const val MAP_TILE_USER_AGENT = "SwayWay Android map preview"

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

        is PasteStatus.Success -> {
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
