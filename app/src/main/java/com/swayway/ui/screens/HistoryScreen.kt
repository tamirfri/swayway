package com.swayway.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Login
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.History
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.swayway.domain.History
import com.swayway.domain.RouteHistoryInterval
import com.swayway.domain.RouteSample
import com.swayway.domain.TriggerSource
import java.text.SimpleDateFormat
import java.time.format.DateTimeFormatter
import java.util.Date

@Composable
fun HistoryScreen(
    history: History,
    onExportRequested: () -> Unit,
) {
    val days = history.summaries()
    // Read locale through LocalLocale so a system-locale change recomposes the
    // formatter rather than baking in stale defaults (Compose's
    // NonObservableLocale rule).
    val locale = LocalLocale.current.platformLocale
    val timeFormat = SimpleDateFormat("HH:mm", locale)

    Scaffold(
        floatingActionButton = {
            FloatingActionButton(onClick = onExportRequested) {
                Icon(Icons.Rounded.FileDownload, contentDescription = "Export JSONL")
            }
        },
    ) { innerPadding ->
        if (days.isEmpty()) {
            Column(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Spacer(modifier = Modifier.height(64.dp))
                Icon(
                    Icons.Rounded.History,
                    contentDescription = null,
                    modifier = Modifier.padding(bottom = 16.dp),
                    tint = MaterialTheme.colorScheme.outline,
                )
                Text(
                    text = "No samples yet.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.outline,
                )
            }
        } else {
            LazyColumn(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                contentPadding = PaddingValues(16.dp),
            ) {
                days.forEach { day ->
                    item {
                        Text(
                            text = day.date.format(DateTimeFormatter.ISO_LOCAL_DATE),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(vertical = 8.dp),
                        )
                    }

                    day.intervals.forEach { interval ->
                        item {
                            Text(
                                text = interval.label,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 4.dp, bottom = 8.dp),
                            )
                        }
                        item {
                            IntervalSummary(
                                interval = interval,
                                timeFormat = timeFormat,
                            )
                        }
                        items(interval.samples) { sample ->
                            SampleItem(
                                sample = sample,
                                timeFormat = timeFormat,
                                isFastest = interval.isFastest(sample),
                                isSlowest = interval.isSlowest(sample),
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun IntervalSummary(
    interval: RouteHistoryInterval,
    timeFormat: SimpleDateFormat,
) {
    // When every sample shares one duration (or there is exactly one sample),
    // every fastest entry is also a slowest entry. Spec: show both labels
    // rather than collapsing to a single color.
    val durationsCollapse =
        interval.fastestSamples.isNotEmpty() &&
            interval.fastestSamples == interval.slowestSamples
    val fastestColor = Color(0xFF1B5E20)
    val slowestColor = MaterialTheme.colorScheme.error

    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(bottom = 8.dp),
    ) {
        if (durationsCollapse) {
            interval.fastestSamples.forEach { sample ->
                IntervalExtremeText(
                    sample = sample,
                    timeFormat = timeFormat,
                    label = "Fastest + Slowest",
                    color = fastestColor,
                )
            }
        } else {
            interval.fastestSamples.forEach { sample ->
                IntervalExtremeText(
                    sample = sample,
                    timeFormat = timeFormat,
                    label = "Fastest",
                    color = fastestColor,
                )
            }
            interval.slowestSamples.forEach { sample ->
                IntervalExtremeText(
                    sample = sample,
                    timeFormat = timeFormat,
                    label = "Slowest",
                    color = slowestColor,
                )
            }
        }
    }
}

@Composable
fun IntervalExtremeText(
    sample: RouteSample,
    timeFormat: SimpleDateFormat,
    label: String,
    color: Color,
) {
    Text(
        text = "$label · ${timeFormat.format(Date(sample.timestamp))} · ${sample.durationSeconds.formatDuration()}",
        modifier = Modifier.fillMaxWidth(),
        style = MaterialTheme.typography.bodyMedium,
        color = color,
        fontWeight = FontWeight.Bold,
    )
}

@Composable
fun SampleItem(
    sample: RouteSample,
    timeFormat: SimpleDateFormat,
    isFastest: Boolean = false,
    isSlowest: Boolean = false,
) {
    val isDelayed = sample.delaySeconds > 300 // More than 5 mins
    // When a sample is both fastest and slowest in its interval (single sample
    // or all-tied), keep the green tint and let the row label carry the dual
    // designation — the spec calls for visible duality, not a neutral color.
    val highlightColor =
        when {
            isFastest -> Color(0xFFE8F5E9)
            isSlowest -> Color(0xFFFFEBEE)
            else -> MaterialTheme.colorScheme.surfaceVariant
        }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors =
            CardDefaults.cardColors(
                containerColor = highlightColor,
            ),
    ) {
        Row(
            modifier =
                Modifier
                    .padding(12.dp)
                    .fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = timeFormat.format(Date(sample.timestamp)),
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Bold,
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = sample.durationSeconds.formatDuration(),
                        style = MaterialTheme.typography.titleMedium,
                        color =
                            when {
                                isFastest && !isSlowest -> Color(0xFF1B5E20)
                                isSlowest && !isFastest -> MaterialTheme.colorScheme.error
                                else -> MaterialTheme.colorScheme.onSurface
                            },
                        fontWeight = if (isFastest || isSlowest) FontWeight.Black else FontWeight.Bold,
                    )
                    if (isDelayed) {
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "DELAYED",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                            modifier =
                                Modifier
                                    .background(MaterialTheme.colorScheme.error, MaterialTheme.shapes.small)
                                    .padding(horizontal = 4.dp, vertical = 2.dp),
                        )
                    }
                    if (sample.triggerSource == TriggerSource.Test) {
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "TEST",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier =
                                Modifier
                                    .background(
                                        MaterialTheme.colorScheme.tertiaryContainer,
                                        MaterialTheme.shapes.small,
                                    ).padding(horizontal = 4.dp, vertical = 2.dp),
                        )
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Logout,
                        contentDescription = null,
                        modifier = Modifier.padding(end = 4.dp).padding(4.dp),
                        tint = MaterialTheme.colorScheme.outline,
                    )
                    Text(
                        text = sample.originName,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Login,
                        contentDescription = null,
                        modifier = Modifier.padding(end = 4.dp).padding(4.dp),
                        tint = MaterialTheme.colorScheme.outline,
                    )
                    Text(
                        text = sample.destinationName,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

private fun Int.formatDuration(): String {
    val minutes = this / 60
    val seconds = this % 60
    return if (seconds == 0) {
        "${minutes}m"
    } else {
        "${minutes}m ${seconds}s"
    }
}
