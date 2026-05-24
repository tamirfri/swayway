package com.swayway.ui.screens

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
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Work
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.swayway.domain.AppConfig
import com.swayway.domain.Location

@Composable
fun ConfigScreen(
    config: AppConfig,
    onConfigChanged: (AppConfig) -> Unit,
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

        Spacer(modifier = Modifier.height(24.dp))
        HorizontalDivider()
        Spacer(modifier = Modifier.height(24.dp))

        // Home Location
        LocationSection(
            title = "Home Location",
            icon = Icons.Rounded.Home,
            location = config.homeLocation,
            onLocationChanged = { onConfigChanged(config.copy(homeLocation = it)) },
        )

        Spacer(modifier = Modifier.height(24.dp))
        HorizontalDivider()
        Spacer(modifier = Modifier.height(24.dp))

        // Work Location
        LocationSection(
            title = "Work Location",
            icon = Icons.Rounded.Work,
            location = config.workLocation,
            onLocationChanged = { onConfigChanged(config.copy(workLocation = it)) },
        )

        Spacer(modifier = Modifier.height(24.dp))
        HorizontalDivider()
        Spacer(modifier = Modifier.height(24.dp))

        // Thresholds and Settings
        Text(
            text = "Thresholds",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
        )

        Spacer(modifier = Modifier.height(8.dp))

        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Timer, contentDescription = null)
            Spacer(modifier = Modifier.width(8.dp))
            Text(text = "Alert Threshold: ${config.alertThresholdMinutes} min")
        }
        Slider(
            value = config.alertThresholdMinutes.toFloat(),
            onValueChange = { onConfigChanged(config.copy(alertThresholdMinutes = it.toInt())) },
            valueRange = 1f..30f,
            steps = 29,
        )

        Spacer(modifier = Modifier.height(16.dp))

        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Map, contentDescription = null)
            Spacer(modifier = Modifier.width(8.dp))
            Text(text = "Geofence Radius: ${config.geofenceRadiusMeters.toInt()}m")
        }
        Slider(
            value = config.geofenceRadiusMeters,
            onValueChange = { onConfigChanged(config.copy(geofenceRadiusMeters = it)) },
            valueRange = 50f..500f,
            steps = 45,
        )
    }
}

@Composable
fun LocationSection(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    location: Location?,
    onLocationChanged: (Location) -> Unit,
) {
    // Hold raw text for each field locally so the user can type intermediate
    // values like "-", "34.", or "-33.85" without the field snapping back to
    // the last fully-parsed double. We only emit a domain Location when all
    // three fields are complete and parse cleanly — partial states stay here,
    // never flowing into AppConfig (which couldn't represent NaN coords
    // anyway, since kotlinx.serialization Json rejects special floats).
    var nameText by remember(location) { mutableStateOf(location?.name.orEmpty()) }
    var latText by remember(location) { mutableStateOf(location?.latitude?.toString().orEmpty()) }
    var lonText by remember(location) { mutableStateOf(location?.longitude?.toString().orEmpty()) }

    fun emitIfComplete() {
        val lat = latText.toDoubleOrNull() ?: return
        val lon = lonText.toDoubleOrNull() ?: return
        if (nameText.isBlank()) return
        onLocationChanged(Location(latitude = lat, longitude = lon, name = nameText))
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
