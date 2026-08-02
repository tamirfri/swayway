package com.swayway.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessTimeFilled
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.fromHtml
import androidx.compose.ui.unit.dp
import com.swayway.R
import com.swayway.domain.DashboardCheckInterval
import com.swayway.domain.DashboardIntervalState
import com.swayway.domain.DashboardSampleSummary
import com.swayway.domain.DashboardSummary
import com.swayway.domain.RouteSample
import com.swayway.domain.TriggerSource
import com.swayway.domain.formatSampleDuration
import com.swayway.domain.spacedRouteEmojiLabel
import java.time.Duration
import java.time.Instant
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

@Composable
internal fun DashboardSummaryCard(
    summary: DashboardSummary,
    now: ZonedDateTime,
    isReady: Boolean,
    monitoringEnabled: Boolean,
) {
    val checkIntervalInfoTitle = stringResource(R.string.route_check_timing_info_title)
    val checkIntervalInfoBody = AnnotatedString.fromHtml(stringResource(R.string.route_check_timing_info_body))

    Card(
        modifier = Modifier.fillMaxWidth(),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            IntervalHeader(summary.interval)
            Spacer(modifier = Modifier.height(14.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                SummaryValue(
                    label = "Next Sample",
                    value = summary.nextSampleLabel(now, isReady, monitoringEnabled),
                    modifier = Modifier.weight(1f),
                )
                InfoSummaryValue(
                    label = "Check Interval",
                    value = summary.checkInterval.label(),
                    infoTitle = checkIntervalInfoTitle,
                    infoBody = checkIntervalInfoBody,
                    modifier = Modifier.weight(1f),
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            SummaryValue(
                label = summary.interval.boundaryLabel(),
                value = summary.interval.boundaryValue(now),
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(modifier = Modifier.height(16.dp))
            LastRouteSampleValue(sample = summary.latestRecorded, now = now)
            Spacer(modifier = Modifier.height(16.dp))
            CurrentIntervalSamples(samples = summary.samples, now = now)
        }
    }
}

@Composable
private fun IntervalHeader(interval: DashboardIntervalState) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Rounded.AccessTimeFilled, contentDescription = null)
        Spacer(modifier = Modifier.width(8.dp))
        Column {
            Text(
                text =
                    when (interval) {
                        is DashboardIntervalState.Inside -> "Current Interval"
                        is DashboardIntervalState.Outside -> if (interval.afterInterval) "Last Interval" else "Next Interval"
                    },
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = interval.intervalDetail(),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun CurrentIntervalSamples(
    samples: DashboardSampleSummary,
    now: ZonedDateTime,
) {
    RouteStatsHeader(count = samples.count)
    Spacer(modifier = Modifier.height(6.dp))

    if (samples.count == 0) {
        Text(
            text = "No samples in this interval yet.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        return
    }

    SummaryValueRow {
        SummaryValue(
            label = "Latest",
            value = samples.latest?.durationLabel(now).orEmpty(),
            modifier = Modifier.weight(1f),
        )
        SummaryValue(
            label = "Average",
            value = samples.averageDurationSeconds?.formatSampleDuration() ?: "Unknown",
            modifier = Modifier.weight(1f),
        )
    }
    Spacer(modifier = Modifier.height(10.dp))
    SummaryValueRow {
        SummaryValue(
            label = "Fastest",
            value = samples.fastest?.durationLabel(now).orEmpty(),
            modifier = Modifier.weight(1f),
        )
        SummaryValue(
            label = "Slowest",
            value = samples.slowest?.durationLabel(now).orEmpty(),
            modifier = Modifier.weight(1f),
        )
    }
    if (samples.latestFreeFlowSeconds != null || samples.latestTrafficDelaySeconds != null) {
        Spacer(modifier = Modifier.height(10.dp))
        SummaryValueRow {
            SummaryValue(
                label = "Free Flow",
                value = samples.latestFreeFlowSeconds?.formatSampleDuration() ?: "Unknown",
                modifier = Modifier.weight(1f),
            )
            SummaryValue(
                label = "Traffic Delay",
                value = samples.latestTrafficDelaySeconds?.trafficDelayLabel() ?: "Unknown",
                modifier = Modifier.weight(1f),
            )
        }
    }
    if (samples.count > 1) {
        val timeFormat = remember(now.zone) { CLOCK_FORMAT.withZone(now.zone) }
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = "Duration Trend",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(6.dp))
        DurationChart(
            samples = samples.samples,
            timeFormat = timeFormat,
            isFastest = samples::isFastest,
            isSlowest = samples::isSlowest,
            height = 96.dp,
        )
    }
}

@Composable
private fun SummaryValueRow(content: @Composable RowScope.() -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        content = content,
    )
}

@Composable
private fun RouteStatsHeader(count: Int) {
    var showInfo by remember { mutableStateOf(false) }
    val infoTitle = "Route stats"
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "Current Interval Samples ($count)",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        SmallInfoButton(
            contentDescription = "About $infoTitle",
            onClick = { showInfo = true },
        )
    }

    if (showInfo) {
        AlertDialog(
            onDismissRequest = { showInfo = false },
            title = { Text(infoTitle) },
            text = {
                Text(
                    "Current interval means the active watch window for one direction.\n\n" +
                        "Latest, Average, Fastest, and Slowest use live samples from that interval. " +
                        "Forecast and test checks are excluded.\n\n" +
                        "Free Flow is Google's no-traffic duration for the latest live route. " +
                        "Traffic Delay is the extra time above Free Flow.",
                )
            },
            confirmButton = {
                TextButton(onClick = { showInfo = false }) { Text("Got it") }
            },
        )
    }
}

@Composable
private fun LastRouteSampleValue(
    sample: RouteSample?,
    now: ZonedDateTime,
) {
    Text(
        text = "Last Route Sample",
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Spacer(modifier = Modifier.height(4.dp))
    Text(
        text = sample?.lastRouteSampleLabel(now) ?: "No samples yet",
        style = MaterialTheme.typography.bodyMedium,
        fontWeight = FontWeight.SemiBold,
    )
}

@Composable
private fun InfoSummaryValue(
    label: String,
    value: String,
    infoTitle: String,
    infoBody: AnnotatedString,
    modifier: Modifier = Modifier,
) {
    var showInfo by remember { mutableStateOf(false) }
    Column(modifier = modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            SmallInfoButton(
                contentDescription = "About $infoTitle",
                onClick = { showInfo = true },
            )
        }
        Text(
            text = value,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
        )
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
private fun SmallInfoButton(
    contentDescription: String,
    onClick: () -> Unit,
) {
    IconButton(
        onClick = onClick,
        modifier = Modifier.size(28.dp),
    ) {
        Icon(
            imageVector = Icons.Rounded.Info,
            contentDescription = contentDescription,
            modifier = Modifier.size(16.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun SummaryValue(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
        )
    }
}

private fun DashboardSummary.nextSampleLabel(
    now: ZonedDateTime,
    isReady: Boolean,
    monitoringEnabled: Boolean,
): String =
    when {
        !isReady -> "Setup Needed"
        !monitoringEnabled -> "Paused"
        else -> nextSampleAt?.relativeLabel(now) ?: "Not scheduled"
    }

private fun DashboardCheckInterval.label(): String = "${minDelay.inWholeMinutes}-${maxDelay.inWholeMinutes}m"

private fun DashboardIntervalState.boundaryLabel(): String =
    when (this) {
        is DashboardIntervalState.Inside -> "Current Interval Ends"
        is DashboardIntervalState.Outside -> "Next Interval"
    }

private fun DashboardIntervalState.boundaryValue(now: ZonedDateTime): String =
    when (this) {
        is DashboardIntervalState.Inside -> endAt.relativeLabel(now)
        is DashboardIntervalState.Outside -> nextStartAt?.relativeLabel(now) ?: "Not configured"
    }

private fun DashboardIntervalState.intervalDetail(): String =
    when (this) {
        is DashboardIntervalState.Inside -> {
            "Current ${direction.spacedRouteEmojiLabel()} ${startAt.clock()}-${endAt.clock()}"
        }

        is DashboardIntervalState.Outside -> {
            val startAt = nextStartAt
            val endAt = nextEndAt
            val direction = nextDirection
            if (startAt == null || endAt == null || direction == null) {
                "No intervals configured"
            } else {
                "Next ${direction.spacedRouteEmojiLabel()} ${startAt.clock()}-${endAt.clock()}"
            }
        }
    }

private fun RouteSample.durationLabel(now: ZonedDateTime): String = "${durationSeconds.formatSampleDuration()} at ${clock(now)}"

internal fun RouteSample.lastRouteSampleLabel(now: ZonedDateTime): String =
    "${direction.spacedRouteEmojiLabel()} ${durationSeconds.formatSampleDuration()} · " +
        lastTrafficDelayPart() +
        "${clock(now)} · ${triggerSource.dashboardLabel()}"

private fun RouteSample.lastTrafficDelayPart(): String =
    trafficDelaySeconds
        ?.let { delay ->
            if (delay == 0) "No traffic delay · " else "+${delay.formatSampleDuration()} traffic · "
        }.orEmpty()

private fun Int.trafficDelayLabel(): String = if (this == 0) "No delay" else "+${formatSampleDuration()}"

private fun TriggerSource.dashboardLabel(): String =
    when (this) {
        TriggerSource.Interval -> "Live"
        TriggerSource.Test -> "Test"
        TriggerSource.Forecast -> "Forecast"
    }

private fun RouteSample.clock(now: ZonedDateTime): String =
    Instant
        .ofEpochMilli(timestamp)
        .atZone(now.zone)
        .clock()

private fun ZonedDateTime.relativeLabel(now: ZonedDateTime): String {
    val relative = relativeUntil(target = this, now = now)
    return if (relative == "now") "now (${clock()})" else "$relative at ${clock()}"
}

private fun relativeUntil(
    target: ZonedDateTime,
    now: ZonedDateTime,
): String {
    val seconds = Duration.between(now, target).seconds
    if (seconds <= 0) return "now"
    val minutes = (seconds + 59) / 60
    if (minutes < MINUTES_PER_HOUR) return "in ${minutes}m"

    val hours = minutes / MINUTES_PER_HOUR
    val remainingMinutes = minutes % MINUTES_PER_HOUR
    return if (remainingMinutes == 0L) "in ${hours}h" else "in ${hours}h ${remainingMinutes}m"
}

private fun ZonedDateTime.clock(): String = CLOCK_FORMAT.format(this)

private val CLOCK_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")
private const val MINUTES_PER_HOUR = 60L
