package com.swayway.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.fromHtml
import androidx.compose.ui.unit.dp
import com.swayway.R
import com.swayway.domain.ACTIVATION_RADIUS_MAX_METERS
import com.swayway.domain.ACTIVATION_RADIUS_MIN_METERS
import com.swayway.domain.ACTIVATION_RADIUS_STEP_METERS
import com.swayway.domain.AppConfig
import com.swayway.domain.Direction
import com.swayway.domain.DirectionTestResult
import com.swayway.domain.MAX_CHECK_INTERVAL_LOWER_BOUND_MINUTES
import com.swayway.domain.MAX_CHECK_INTERVAL_UPPER_BOUND_MINUTES
import com.swayway.domain.MIN_CHECK_INTERVAL_LOWER_BOUND_MINUTES
import com.swayway.domain.MIN_CHECK_INTERVAL_UPPER_BOUND_MINUTES
import com.swayway.domain.compactRouteEmojiLabel
import com.swayway.domain.formatSampleDuration
import com.swayway.permissions.BackgroundAccess
import com.swayway.permissions.LocationPermissions
import com.swayway.ui.viewmodel.TestStatus
import java.util.Locale
import kotlin.math.roundToInt

@Composable
internal fun AdvancedSettingsSection(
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
            ACTIVATION_RADIUS_MIN_METERS,
            ACTIVATION_RADIUS_MAX_METERS,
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
        valueRange = ACTIVATION_RADIUS_MIN_METERS..ACTIVATION_RADIUS_MAX_METERS,
        steps =
            ((ACTIVATION_RADIUS_MAX_METERS - ACTIVATION_RADIUS_MIN_METERS) / ACTIVATION_RADIUS_STEP_METERS)
                .roundToInt() - 1,
    )

    Spacer(modifier = Modifier.height(16.dp))

    CheckIntervalSlider(
        labelRes = R.string.min_check_interval_slider_label,
        value = config.minCheckIntervalMinutes,
        lowerBound = MIN_CHECK_INTERVAL_LOWER_BOUND_MINUTES,
        upperBound = MIN_CHECK_INTERVAL_UPPER_BOUND_MINUTES,
        onValueChange = { onConfigChanged(config.copy(minCheckIntervalMinutes = it)) },
    )

    Spacer(modifier = Modifier.height(16.dp))

    CheckIntervalSlider(
        labelRes = R.string.max_check_interval_slider_label,
        value = config.checkIntervalMinutes,
        lowerBound = MAX_CHECK_INTERVAL_LOWER_BOUND_MINUTES,
        upperBound = MAX_CHECK_INTERVAL_UPPER_BOUND_MINUTES,
        onValueChange = { onConfigChanged(config.copy(checkIntervalMinutes = it)) },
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

@Composable
private fun CheckIntervalSlider(
    labelRes: Int,
    value: Int,
    lowerBound: Int,
    upperBound: Int,
    onValueChange: (Int) -> Unit,
) {
    val coerced = value.coerceIn(lowerBound, upperBound)
    SettingHeader(
        icon = Icons.Rounded.Timer,
        label = stringResource(labelRes, coerced),
        infoTitle = stringResource(R.string.route_check_timing_info_title),
        infoBody = stringResource(R.string.route_check_timing_info_body),
    )
    Slider(
        value = coerced.toFloat(),
        onValueChange = { onValueChange(it.toInt()) },
        valueRange = lowerBound.toFloat()..upperBound.toFloat(),
        steps = upperBound - lowerBound - 1,
    )
}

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
        color = if (backgroundReady) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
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
            tint = if (granted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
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

    DirectionTestStatusLine(Direction.HomeToWork, homeStatus, onDismissTestStatus)
    DirectionTestStatusLine(Direction.WorkToHome, workStatus, onDismissTestStatus)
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

@Composable
private fun SettingHeader(
    icon: ImageVector,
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
            text = { Text(AnnotatedString.fromHtml(infoBody)) },
            confirmButton = {
                TextButton(onClick = { showInfo = false }) { Text("Got it") }
            },
        )
    }
}

private const val METERS_PER_KILOMETER = 1_000
