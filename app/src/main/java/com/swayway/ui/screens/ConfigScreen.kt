package com.swayway.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Work
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.swayway.domain.AppConfig
import com.swayway.domain.Location
import com.swayway.domain.LocationTarget
import com.swayway.ui.viewmodel.PendingLocation

@Composable
fun ConfigScreen(
    config: AppConfig,
    pendingLocation: PendingLocation?,
    onConfigChanged: (AppConfig) -> Unit,
    onApplyPendingLocationTo: (LocationTarget) -> Unit,
    onDismissPendingLocation: () -> Unit,
    onPasteSharedText: (String) -> Unit,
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

        // Pending-location confirmation card. Surfaces at the top of the
        // screen when the user has just shared a location into SwayWay,
        // before any of the static config sections.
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

        LocationSection(
            title = "Home Location",
            icon = Icons.Rounded.Home,
            location = config.homeLocation,
            onLocationChanged = { onConfigChanged(config.copy(homeLocation = it)) },
            onPasteSharedText = onPasteSharedText,
        )

        Spacer(modifier = Modifier.height(24.dp))
        HorizontalDivider()
        Spacer(modifier = Modifier.height(24.dp))

        LocationSection(
            title = "Work Location",
            icon = Icons.Rounded.Work,
            location = config.workLocation,
            onLocationChanged = { onConfigChanged(config.copy(workLocation = it)) },
            onPasteSharedText = onPasteSharedText,
        )

        Spacer(modifier = Modifier.height(24.dp))
        HorizontalDivider()
        Spacer(modifier = Modifier.height(24.dp))

        Text(
            text = "Thresholds",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
        )

        Spacer(modifier = Modifier.height(8.dp))

        SettingHeader(
            icon = Icons.Rounded.Timer,
            label = "Alert Threshold: ${config.alertThresholdMinutes} min",
            infoTitle = "Alert threshold",
            infoBody =
                "If the live commute duration is at or below this value, " +
                    "SwayWay sends a Telegram alert. Cooldown still applies " +
                    "to suppress repeats within the same window.",
        )
        Slider(
            value = config.alertThresholdMinutes.toFloat(),
            onValueChange = { onConfigChanged(config.copy(alertThresholdMinutes = it.toInt())) },
            valueRange = 1f..30f,
            steps = 29,
        )

        Spacer(modifier = Modifier.height(24.dp))
        HorizontalDivider()
        Spacer(modifier = Modifier.height(24.dp))

        // Advanced section — collapsed by default. Houses everything most
        // users won't need to touch on first setup.
        AdvancedSection(config = config, onConfigChanged = onConfigChanged)
    }
}

@Composable
private fun AdvancedSection(
    config: AppConfig,
    onConfigChanged: (AppConfig) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }

    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "Advanced",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.weight(1f),
        )
        IconButton(onClick = { expanded = !expanded }) {
            Icon(
                imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                contentDescription = if (expanded) "Collapse Advanced" else "Expand Advanced",
            )
        }
    }
    Text(
        text = "Optional tuning. Defaults work for most setups.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )

    if (!expanded) return

    Spacer(modifier = Modifier.height(16.dp))

    SettingHeader(
        icon = Icons.Rounded.Map,
        label = "Geofence Radius: ${config.geofenceRadiusMeters.toInt()} m",
        infoTitle = "Geofence radius",
        infoBody =
            "How close to home or work the phone must be before SwayWay starts " +
                "checking the commute. Smaller is more precise but more sensitive " +
                "to GPS jitter; larger is forgiving but may start checks early.",
    )
    Slider(
        value = config.geofenceRadiusMeters,
        onValueChange = { onConfigChanged(config.copy(geofenceRadiusMeters = it)) },
        // 50 m floor avoids GPS-jitter false positives; 1500 m ceiling matches
        // the user's configured cap.
        valueRange = 50f..1500f,
        steps = 28,
    )

    Spacer(modifier = Modifier.height(16.dp))

    SettingHeader(
        icon = Icons.Rounded.Timer,
        label = "Check Interval: ${config.checkIntervalMinutes} min",
        infoTitle = "Check interval",
        infoBody =
            "How often the worker re-checks the route in the absence of traffic " +
                "data. The adaptive sampler can shorten this when traffic is close " +
                "to the threshold; this is the upper bound.",
    )
    Slider(
        value = config.checkIntervalMinutes.toFloat(),
        onValueChange = { onConfigChanged(config.copy(checkIntervalMinutes = it.toInt())) },
        // 1 min floor to keep cadence tight; 120 min ceiling per the request.
        valueRange = 1f..120f,
        steps = 118,
    )

    Spacer(modifier = Modifier.height(16.dp))

    SettingHeader(
        icon = Icons.Rounded.Timer,
        label = "Alert Cooldown: ${config.alertCooldownMinutes} min",
        infoTitle = "Alert cooldown",
        infoBody =
            "Minimum time between two Telegram alerts. Prevents the same " +
                "threshold-crossing from firing repeatedly across consecutive " +
                "samples in the same window.",
    )
    Slider(
        value = config.alertCooldownMinutes.toFloat(),
        onValueChange = { onConfigChanged(config.copy(alertCooldownMinutes = it.toInt())) },
        valueRange = 5f..120f,
        steps = 115,
    )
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

@Composable
fun LocationSection(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    location: Location?,
    onLocationChanged: (Location) -> Unit,
    onPasteSharedText: (String) -> Unit,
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

        // Honest hint card explaining why this is a multi-step flow. Maps has
        // no "pick a place and return" mode, so we tell the user what to do
        // instead of pretending the button does something it doesn't.
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors =
                CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                ),
        ) {
            Column(modifier = Modifier.padding(12.dp)) {
                Text(
                    text = "Three ways to set this location:",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text =
                        "1. Open Google Maps below, long-press to drop a pin, " +
                            "tap Share, pick SwayWay.\n" +
                            "2. Paste a Maps share link or coordinate pair below.\n" +
                            "3. Type Name + Latitude + Longitude manually.",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        OutlinedButton(
            onClick = ::openInMaps,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Icon(Icons.Rounded.Map, contentDescription = null)
            Spacer(modifier = Modifier.width(8.dp))
            Text("Open Google Maps")
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Paste path: lets the user share into the clipboard and submit here
        // rather than re-launching SwayWay via the system Sharesheet. Same
        // resolveSharedLocation pipeline, same confirmation card.
        OutlinedTextField(
            value = pasteText,
            onValueChange = { pasteText = it },
            label = { Text("Paste Maps link or coordinates") },
            placeholder = { Text("e.g. 32.0853, 34.7818") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            trailingIcon = {
                if (pasteText.isNotBlank()) {
                    TextButton(
                        onClick = {
                            onPasteSharedText(pasteText)
                            pasteText = ""
                        },
                    ) {
                        Text("Resolve")
                    }
                }
            },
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
