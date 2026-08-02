package com.swayway.ui.screens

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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Work
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.swayway.api.google.LatLng
import com.swayway.domain.AppConfig
import com.swayway.domain.Direction
import com.swayway.domain.Location
import com.swayway.domain.LocationTarget
import com.swayway.ui.viewmodel.PasteStatus
import com.swayway.ui.viewmodel.PendingLocation
import com.swayway.ui.viewmodel.TestStatus

@Composable
internal fun ConfigScreen(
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
            text = "Set the places and watch windows SwayWay uses for each direction.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(12.dp))
        SaveSettingsButton(hasUnsavedChanges = hasUnsavedChanges, onSave = ::saveDraft)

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

        SectionDivider()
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

        SectionDivider()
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

        SectionDivider()
        WatchWindowsSection(
            config = draftConfig,
            onConfigChanged = { draftConfig = it },
        )

        SectionDivider()
        AdvancedSettingsSection(
            config = draftConfig,
            testStatus = testStatus,
            onConfigChanged = { draftConfig = it },
            onRunDirectionTest = { direction ->
                if (hasUnsavedChanges) saveDraft()
                onRunDirectionTest(direction, draftConfig)
            },
            onDismissTestStatus = onDismissTestStatus,
        )

        Spacer(modifier = Modifier.height(24.dp))
        SaveSettingsButton(hasUnsavedChanges = hasUnsavedChanges, onSave = ::saveDraft)
    }
}

@Composable
private fun SectionDivider() {
    Spacer(modifier = Modifier.height(24.dp))
    HorizontalDivider()
    Spacer(modifier = Modifier.height(24.dp))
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
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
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
                        Button(onClick = { onApplyTo(LocationTarget.Home) }) { Text("Use as Home") }
                        Button(onClick = { onApplyTo(LocationTarget.Work) }) { Text("Use as Work") }
                        TextButton(onClick = onDismiss) { Text("Dismiss") }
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
