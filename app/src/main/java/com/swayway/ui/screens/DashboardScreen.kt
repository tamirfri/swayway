package com.swayway.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.swayway.domain.AppConfig
import com.swayway.domain.History
import com.swayway.domain.Location
import com.swayway.domain.RouteSample
import com.swayway.domain.Secrets
import com.swayway.domain.SetupRequirement
import com.swayway.domain.missingSetupRequirements

@Composable
fun DashboardScreen(
    config: AppConfig,
    secrets: Secrets,
    history: History,
    onMonitoringToggled: (Boolean) -> Unit,
    onOpenKeys: () -> Unit,
    onOpenRoute: () -> Unit,
) {
    val lastSample = remember(history) { history.samples.maxByOrNull { it.timestamp } }
    val missingItems = remember(config, secrets) { config.missingSetupRequirements(secrets) }
    val isReady = missingItems.isEmpty()
    val canToggleMonitoring = isReady || config.isMonitoringEnabled

    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
    ) {
        Text(
            text = "SwayWay",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
        )
        Text(
            text = if (isReady) "Ready to watch your commute." else "Finish setup to start monitoring.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Spacer(modifier = Modifier.height(16.dp))

        if (!isReady) {
            SetupCard(
                missingItems = missingItems,
                onOpenKeys = onOpenKeys,
                onOpenRoute = onOpenRoute,
            )

            Spacer(modifier = Modifier.height(16.dp))
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            colors =
                CardDefaults.cardColors(
                    containerColor =
                        if (isReady) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant
                        },
                ),
        ) {
            Row(
                modifier =
                    Modifier
                        .padding(16.dp)
                        .fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = if (config.isMonitoringEnabled) Icons.Rounded.NotificationsActive else Icons.Rounded.NotificationsOff,
                    contentDescription = null,
                    modifier = Modifier.size(32.dp),
                )
                Spacer(modifier = Modifier.width(16.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (config.isMonitoringEnabled) "Monitoring Active" else "Monitoring Paused",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                    )
                    if (!isReady) {
                        Text(
                            text = "Complete setup before turning it on.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Switch(
                    checked = config.isMonitoringEnabled,
                    modifier = Modifier.testTag("monitoring-switch"),
                    enabled = canToggleMonitoring,
                    onCheckedChange = onMonitoringToggled,
                )
            }
        }

        Spacer(modifier = Modifier.height(24.dp))

        Text(
            text = "Last Check Result",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.secondary,
        )

        Spacer(modifier = Modifier.height(8.dp))

        Card(
            modifier = Modifier.fillMaxWidth(),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                if (lastSample != null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.DirectionsCar, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "${lastSample.durationSeconds / 60} min",
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Black,
                        )
                    }
                    if (lastSample.delaySeconds > 0) {
                        Text(
                            text = "+${lastSample.delaySeconds / 60} min delay",
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "From: ${lastSample.originName}",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Text(
                        text = "To: ${lastSample.destinationName}",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Info, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text =
                                if (isReady) {
                                    "No checks recorded yet."
                                } else {
                                    "History will appear after setup is complete."
                                },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SetupCard(
    missingItems: List<SetupRequirement>,
    onOpenKeys: () -> Unit,
    onOpenRoute: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Warning, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Setup needed",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            missingItems.forEach { item ->
                SetupRow(item)
            }

            Spacer(modifier = Modifier.height(12.dp))

            Row {
                Button(
                    onClick = onOpenKeys,
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Rounded.Key, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Keys")
                }
                Spacer(modifier = Modifier.width(12.dp))
                OutlinedButton(
                    onClick = onOpenRoute,
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Rounded.Map, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Route")
                }
            }
        }
    }
}

@Composable
private fun SetupRow(item: SetupRequirement) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            imageVector = Icons.Rounded.Info,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onErrorContainer,
            modifier = Modifier.size(18.dp),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = item.label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onErrorContainer,
        )
    }
    Spacer(modifier = Modifier.height(6.dp))
}

@Preview(showBackground = true)
@Composable
fun DashboardPreview() {
    MaterialTheme {
        DashboardScreen(
            config =
                AppConfig(
                    homeLocation = Location(32.0, 34.0, "Home"),
                    workLocation = Location(32.1, 34.1, "Work"),
                    telegramChatId = "123456789",
                    isMonitoringEnabled = true,
                ),
            secrets = Secrets("key", "token"),
            history =
                History(
                    samples =
                        listOf(
                            RouteSample(
                                timestamp = System.currentTimeMillis(),
                                durationSeconds = 1500,
                                staticDurationSeconds = 1200,
                                originName = "Home",
                                destinationName = "Work",
                            ),
                        ),
                ),
            onMonitoringToggled = {},
            onOpenKeys = {},
            onOpenRoute = {},
        )
    }
}
