package com.swayway.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Work
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.swayway.domain.AppConfig
import com.swayway.domain.Location
import com.swayway.domain.trimToNull

@Composable
fun ConfigScreen(
    config: AppConfig,
    onConfigChanged: (AppConfig) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .padding(16.dp)
            .verticalScroll(rememberScrollState())
    ) {
        Text(
            text = "Route Configuration",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold
        )

        Spacer(modifier = Modifier.height(24.dp))

        // Telegram Chat ID
        OutlinedTextField(
            value = config.telegramChatId ?: "",
            onValueChange = { onConfigChanged(config.copy(telegramChatId = it.trimToNull())) },
            label = { Text("Telegram Chat ID") },
            modifier = Modifier.fillMaxWidth(),
            leadingIcon = { Icon(Icons.Rounded.Notifications, contentDescription = null) },
            singleLine = true
        )

        Spacer(modifier = Modifier.height(24.dp))
        HorizontalDivider()
        Spacer(modifier = Modifier.height(24.dp))

        // Home Location
        LocationSection(
            title = "Home Location",
            icon = Icons.Rounded.Home,
            location = config.homeLocation,
            onLocationChanged = { onConfigChanged(config.copy(homeLocation = it)) }
        )

        Spacer(modifier = Modifier.height(24.dp))
        HorizontalDivider()
        Spacer(modifier = Modifier.height(24.dp))

        // Work Location
        LocationSection(
            title = "Work Location",
            icon = Icons.Rounded.Work,
            location = config.workLocation,
            onLocationChanged = { onConfigChanged(config.copy(workLocation = it)) }
        )

        Spacer(modifier = Modifier.height(24.dp))
        HorizontalDivider()
        Spacer(modifier = Modifier.height(24.dp))

        // Thresholds and Settings
        Text(
            text = "Thresholds",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold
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
            steps = 29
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
            steps = 45
        )
    }
}

@Composable
fun LocationSection(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    location: Location?,
    onLocationChanged: (Location) -> Unit
) {
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null)
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        }
        
        Spacer(modifier = Modifier.height(8.dp))

        OutlinedTextField(
            value = location?.name ?: "",
            onValueChange = { onLocationChanged(location?.copy(name = it) ?: Location(0.0, 0.0, it)) },
            label = { Text("Name") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true
        )

        Spacer(modifier = Modifier.height(8.dp))

        Row {
            OutlinedTextField(
                value = location?.latitude?.toString() ?: "",
                onValueChange = { 
                    it.toDoubleOrNull()?.let { lat ->
                        onLocationChanged(location?.copy(latitude = lat) ?: Location(lat, 0.0))
                    }
                },
                label = { Text("Latitude") },
                modifier = Modifier.weight(1f),
                singleLine = true
            )
            Spacer(modifier = Modifier.width(8.dp))
            OutlinedTextField(
                value = location?.longitude?.toString() ?: "",
                onValueChange = { 
                    it.toDoubleOrNull()?.let { lon ->
                        onLocationChanged(location?.copy(longitude = lon) ?: Location(0.0, lon))
                    }
                },
                label = { Text("Longitude") },
                modifier = Modifier.weight(1f),
                singleLine = true
            )
        }
    }
}
