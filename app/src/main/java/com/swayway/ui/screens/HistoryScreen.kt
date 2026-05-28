package com.swayway.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.History
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.swayway.domain.History
import com.swayway.domain.RouteSample
import com.swayway.domain.TriggerSource
import com.swayway.domain.formatSampleDuration
import com.swayway.domain.spacedRouteEmojiLabel
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Composable
fun HistoryScreen(
    history: History,
    onExportRequested: () -> Unit,
    onDeleteRequested: (Set<Long>) -> Unit,
) {
    val days = remember(history) { history.summaries() }
    val visibleSampleIds =
        remember(history) {
            history.samples.mapNotNull { it.id.takeIf { id -> id > 0 } }.toSet()
        }
    var selectedIds by remember { mutableStateOf(emptySet<Long>()) }
    var deleteConfirmationIds by remember { mutableStateOf(emptySet<Long>()) }
    var selectedView by rememberSaveable { mutableStateOf(HistoryViewMode.Table) }
    // Read locale through LocalLocale so a system-locale change recomposes the
    // formatter rather than baking in stale defaults (Compose's
    // NonObservableLocale rule).
    val locale = LocalLocale.current.platformLocale
    val timeFormat = remember(locale) { DateTimeFormatter.ofPattern("HH:mm", locale).withZone(ZoneId.systemDefault()) }

    LaunchedEffect(visibleSampleIds) {
        selectedIds = selectedIds.intersect(visibleSampleIds)
        deleteConfirmationIds = deleteConfirmationIds.intersect(visibleSampleIds)
    }

    if (deleteConfirmationIds.isNotEmpty()) {
        DeleteHistoryDialog(
            count = deleteConfirmationIds.size,
            onDismiss = { deleteConfirmationIds = emptySet() },
            onConfirm = {
                val idsToDelete = deleteConfirmationIds
                selectedIds = selectedIds - idsToDelete
                deleteConfirmationIds = emptySet()
                onDeleteRequested(idsToDelete)
            },
        )
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        floatingActionButton = {
            FloatingActionButton(onClick = onExportRequested) {
                Icon(Icons.Rounded.FileDownload, contentDescription = "Export JSONL")
            }
        },
    ) { innerPadding ->
        LazyColumn(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
        ) {
            item {
                Text(
                    text = "History",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = "Captured route checks and test runs.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                HistoryViewTabs(
                    selectedView = selectedView,
                    onViewSelected = { selectedView = it },
                    modifier = Modifier.padding(top = 8.dp),
                )
            }

            if (days.isEmpty()) {
                item {
                    EmptyHistoryState()
                }
            } else {
                if (selectedIds.isNotEmpty()) {
                    item {
                        HistorySelectionBar(
                            selectedCount = selectedIds.size,
                            onDelete = { deleteConfirmationIds = selectedIds },
                        )
                    }
                }
                days.forEach { day ->
                    item {
                        Text(
                            text = day.date.format(DateTimeFormatter.ISO_LOCAL_DATE),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(top = 10.dp, bottom = 2.dp),
                        )
                    }

                    day.intervals.forEach { interval ->
                        item {
                            Text(
                                text =
                                    interval.samples
                                        .firstOrNull()
                                        ?.direction
                                        ?.spacedRouteEmojiLabel() ?: interval.label,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 4.dp, bottom = 2.dp),
                            )
                        }
                        when (selectedView) {
                            HistoryViewMode.Table -> {
                                item {
                                    HistoryTableHeader()
                                }
                                itemsIndexed(
                                    items = interval.samples,
                                    key = { _, sample -> sample.selectionKey() },
                                ) { index, sample ->
                                    SampleItem(
                                        sample = sample,
                                        timeFormat = timeFormat,
                                        isStriped = index % 2 == 1,
                                        isFastest = interval.isFastest(sample),
                                        isSlowest = interval.isSlowest(sample),
                                        isSelected = sample.id in selectedIds,
                                        onSelectedChange = { selected ->
                                            selectedIds =
                                                if (selected) {
                                                    selectedIds + sample.id
                                                } else {
                                                    selectedIds - sample.id
                                                }
                                        },
                                    )
                                }
                            }

                            HistoryViewMode.Graph -> {
                                item {
                                    HistoryDurationChart(
                                        samples = interval.samples,
                                        timeFormat = timeFormat,
                                        isFastest = interval::isFastest,
                                        isSlowest = interval::isSlowest,
                                        modifier = Modifier.padding(bottom = 8.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HistoryViewTabs(
    selectedView: HistoryViewMode,
    onViewSelected: (HistoryViewMode) -> Unit,
    modifier: Modifier = Modifier,
) {
    SecondaryTabRow(
        selectedTabIndex = selectedView.ordinal,
        modifier = modifier.fillMaxWidth(),
    ) {
        HistoryViewMode.entries.forEach { view ->
            Tab(
                selected = selectedView == view,
                onClick = { onViewSelected(view) },
                text = { Text(view.label) },
            )
        }
    }
}

private enum class HistoryViewMode(
    val label: String,
) {
    Table("Table"),
    Graph("Graph"),
}

@Composable
private fun HistoryTableHeader() {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.28f),
    ) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Spacer(modifier = Modifier.width(20.dp))
            HistoryHeaderCell(text = "Time", modifier = Modifier.width(46.dp))
            HistoryHeaderCell(text = "Duration", modifier = Modifier.width(76.dp))
            HistoryHeaderCell(text = "Route", modifier = Modifier.width(64.dp))
            HistoryHeaderCell(text = "Tags", modifier = Modifier.weight(1f))
        }
    }
}

@Composable
private fun HistoryDurationChart(
    samples: List<RouteSample>,
    timeFormat: DateTimeFormatter,
    isFastest: (RouteSample) -> Boolean,
    isSlowest: (RouteSample) -> Boolean,
    modifier: Modifier = Modifier,
) {
    if (samples.isEmpty()) {
        return
    }

    val chartModel = remember(samples) { durationChartModel(samples) } ?: return
    val startTime = timeFormat.format(Instant.ofEpochMilli(chartModel.minTimestamp))
    val endTime = timeFormat.format(Instant.ofEpochMilli(chartModel.maxTimestamp))

    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.16f),
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 8.dp),
        ) {
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .height(150.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Column(
                    modifier =
                        Modifier
                            .width(44.dp)
                            .fillMaxHeight(),
                    verticalArrangement = Arrangement.SpaceBetween,
                ) {
                    AxisLabel(chartModel.maxDurationSeconds.formatSampleDuration())
                    AxisLabel(chartModel.minDurationSeconds.formatSampleDuration())
                }
                DurationChartCanvas(
                    chartModel = chartModel,
                    isFastest = isFastest,
                    isSlowest = isSlowest,
                    modifier =
                        Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                )
            }
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(start = 50.dp, top = 4.dp),
            ) {
                AxisLabel(startTime)
                Spacer(modifier = Modifier.weight(1f))
                AxisLabel(endTime)
            }
        }
    }
}

@Composable
private fun DurationChartCanvas(
    chartModel: DurationChartModel,
    isFastest: (RouteSample) -> Boolean,
    isSlowest: (RouteSample) -> Boolean,
    modifier: Modifier = Modifier,
) {
    val axisColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.42f)
    val gridColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.16f)
    val lineColor = MaterialTheme.colorScheme.primary
    val pointColor = MaterialTheme.colorScheme.onSurface
    val fastestColor = MaterialTheme.colorScheme.primary
    val slowestColor = MaterialTheme.colorScheme.error
    val tiedColor = MaterialTheme.colorScheme.tertiary

    Canvas(modifier = modifier) {
        val top = 8.dp.toPx()
        val bottom = size.height - 14.dp.toPx()
        val width = size.width
        val height = bottom - top

        drawLine(
            color = axisColor,
            start = Offset(0f, bottom),
            end = Offset(width, bottom),
            strokeWidth = 1.dp.toPx(),
        )
        drawLine(
            color = axisColor,
            start = Offset(0f, top),
            end = Offset(0f, bottom),
            strokeWidth = 1.dp.toPx(),
        )
        drawLine(
            color = gridColor,
            start = Offset(0f, top + height / 2f),
            end = Offset(width, top + height / 2f),
            strokeWidth = 1.dp.toPx(),
        )

        val points =
            chartModel.points.map { point ->
                point.sample to
                    Offset(
                        point.xFraction * width,
                        bottom - point.yFraction * height,
                    )
            }
        points.zipWithNext { (_, start), (_, end) ->
            drawLine(
                color = lineColor,
                start = start,
                end = end,
                strokeWidth = 2.dp.toPx(),
                cap = StrokeCap.Round,
            )
        }
        points.forEach { (sample, point) ->
            val isFastestPoint = isFastest(sample)
            val isSlowestPoint = isSlowest(sample)
            drawCircle(
                color =
                    when {
                        isFastestPoint && isSlowestPoint -> tiedColor
                        isFastestPoint -> fastestColor
                        isSlowestPoint -> slowestColor
                        else -> pointColor
                    },
                radius = 3.5.dp.toPx(),
                center = point,
            )
        }
    }
}

@Composable
private fun AxisLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Clip,
    )
}

@Composable
private fun HistoryHeaderCell(
    text: String,
    modifier: Modifier = Modifier,
) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        fontWeight = FontWeight.Bold,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier,
    )
}

@Composable
private fun HistorySelectionBar(
    selectedCount: Int,
    onDelete: () -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = "$selectedCount selected",
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.weight(1f),
        )
        Button(
            onClick = onDelete,
            colors =
                ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError,
                ),
        ) {
            Icon(Icons.Rounded.Delete, contentDescription = null)
            Spacer(modifier = Modifier.width(6.dp))
            Text("Delete")
        }
    }
}

@Composable
private fun DeleteHistoryDialog(
    count: Int,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.Delete, contentDescription = null) },
        title = { Text("Delete history records?") },
        text = {
            Text("Delete $count selected ${"record".plural(count)}? This can't be undone.")
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors =
                    ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
            ) {
                Text("Delete")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

@Composable
private fun EmptyHistoryState() {
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(top = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            Icons.Rounded.History,
            contentDescription = null,
            modifier = Modifier.padding(bottom = 16.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = "No samples yet.",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
fun SampleItem(
    sample: RouteSample,
    timeFormat: DateTimeFormatter,
    isStriped: Boolean = false,
    isFastest: Boolean = false,
    isSlowest: Boolean = false,
    isSelected: Boolean = false,
    onSelectedChange: (Boolean) -> Unit = {},
) {
    val isDelayed = sample.delaySeconds > 300 // More than 5 mins
    val canSelect = sample.id > 0
    val toggleModifier =
        if (canSelect) {
            Modifier.toggleable(
                value = isSelected,
                role = Role.Checkbox,
                onValueChange = onSelectedChange,
            )
        } else {
            Modifier
        }

    Surface(
        modifier =
            Modifier
                .fillMaxWidth()
                .then(toggleModifier),
        color =
            if (isSelected) {
                MaterialTheme.colorScheme.primaryContainer
            } else if (isStriped) {
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.28f)
            } else {
                MaterialTheme.colorScheme.surface
            },
    ) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (isSelected) {
                Icon(
                    Icons.Rounded.CheckCircle,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                    tint = MaterialTheme.colorScheme.primary,
                )
            } else {
                Spacer(modifier = Modifier.width(16.dp))
            }
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = timeFormat.format(Instant.ofEpochMilli(sample.timestamp)),
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Clip,
                modifier = Modifier.width(46.dp),
            )
            Text(
                text = sample.durationSeconds.formatSampleDuration(),
                style = MaterialTheme.typography.bodyMedium,
                color =
                    when {
                        isFastest && !isSlowest -> MaterialTheme.colorScheme.primary
                        isSlowest && !isFastest -> MaterialTheme.colorScheme.error
                        else -> MaterialTheme.colorScheme.onSurface
                    },
                fontWeight = if (isFastest || isSlowest) FontWeight.Black else FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Clip,
                modifier = Modifier.width(76.dp),
            )
            Text(
                text = sample.direction.spacedRouteEmojiLabel(),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Clip,
                modifier = Modifier.width(64.dp),
            )
            FlowRow(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(3.dp),
                verticalArrangement = Arrangement.spacedBy(1.dp),
            ) {
                if (isFastest) {
                    HistoryLabel(
                        text = "FAST",
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }
                if (isSlowest) {
                    HistoryLabel(
                        text = "SLOW",
                        containerColor = MaterialTheme.colorScheme.errorContainer,
                        contentColor = MaterialTheme.colorScheme.onErrorContainer,
                    )
                }
                if (isDelayed) {
                    HistoryLabel(
                        text = "DELAY",
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    )
                }
                if (sample.triggerSource == TriggerSource.Test) {
                    HistoryLabel(
                        text = "TEST",
                        containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                        contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                    )
                }
            }
        }
    }
}

@Composable
private fun HistoryLabel(
    text: String,
    containerColor: Color,
    contentColor: Color,
) {
    Surface(
        color = containerColor,
        contentColor = contentColor,
        shape = MaterialTheme.shapes.small,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            modifier = Modifier.padding(horizontal = 3.dp),
        )
    }
}

private fun String.plural(count: Int): String = if (count == 1) this else "${this}s"

private fun RouteSample.selectionKey(): Any =
    id.takeIf { it > 0 }
        ?: "$timestamp:$durationSeconds:$staticDurationSeconds:$distanceMeters:" +
        "$originName:$destinationName:$triggerSource:$direction"
