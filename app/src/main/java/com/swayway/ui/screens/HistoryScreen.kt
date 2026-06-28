package com.swayway.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.graphics.Color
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
    var showForecasts by rememberSaveable { mutableStateOf(false) }
    val visibleHistory = remember(history, showForecasts) { history.visibleForHistory(showForecasts) }
    val days = remember(visibleHistory) { visibleHistory.summaries() }
    val visibleSampleIds =
        remember(visibleHistory) {
            visibleHistory.samples
                .mapNotNull { it.id.takeIf { id -> id > 0 } }
                .toSet()
        }
    // Graph view draws one chart per interval; share a single axis across them
    // all (the minimal minimum to the maximal maximum) so the days are visually
    // comparable.
    val graphAxis =
        remember(days) {
            durationAxis(days.flatMap { day -> day.intervals.map { it.observedSamples } })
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
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "History",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f),
                    )
                    HistoryDefinitionsButton()
                }
                Text(
                    text = "Live route checks and manual tests.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                ForecastVisibilityToggle(
                    checked = showForecasts,
                    onCheckedChange = { showForecasts = it },
                    modifier = Modifier.padding(top = 4.dp),
                )
                HistoryViewTabs(
                    selectedView = selectedView,
                    onViewSelected = { selectedView = it },
                    modifier = Modifier.padding(top = 8.dp),
                )
            }

            if (days.isEmpty()) {
                item {
                    EmptyHistoryState(isFiltered = history.samples.isNotEmpty())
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
                                    if (interval.observedSamples.isEmpty()) {
                                        Text(
                                            text = "No live samples to graph.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(bottom = 8.dp),
                                        )
                                    } else {
                                        DurationChart(
                                            samples = interval.observedSamples,
                                            timeFormat = timeFormat,
                                            isFastest = interval::isFastest,
                                            isSlowest = interval::isSlowest,
                                            modifier = Modifier.padding(bottom = 8.dp),
                                            axis = graphAxis,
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
}

@Composable
private fun ForecastVisibilityToggle(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .toggleable(
                    value = checked,
                    role = Role.Checkbox,
                    onValueChange = onCheckedChange,
                ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(
            checked = checked,
            onCheckedChange = null,
        )
        Text(
            text = "With forecasts",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun HistoryDefinitionsButton() {
    var showInfo by remember { mutableStateOf(false) }
    val infoTitle = "History terms"

    IconButton(
        onClick = { showInfo = true },
        modifier = Modifier.size(32.dp),
    ) {
        Icon(
            imageVector = Icons.Rounded.Info,
            contentDescription = "About $infoTitle",
            modifier = Modifier.size(18.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }

    if (showInfo) {
        AlertDialog(
            onDismissRequest = { showInfo = false },
            title = { Text(infoTitle) },
            text = {
                Text(
                    "Live route checks are automatic checks inside a watch window. They count toward " +
                        "fastest, slowest, average, and charts.\n\n" +
                        "Forecast samples are future route estimates used to choose the go-out target. " +
                        "They do not count toward fastest, slowest, average, or charts.\n\n" +
                        "Test samples are manual one-shot checks from Route settings. They verify setup " +
                        "without waiting for a watch window.",
                )
            },
            confirmButton = {
                TextButton(onClick = { showInfo = false }) { Text("Got it") }
            },
        )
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
private fun EmptyHistoryState(isFiltered: Boolean) {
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
            text = if (isFiltered) "No visible samples." else "No samples yet.",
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
                        isFastest && !isSlowest -> fastestRouteColor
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
                        text = "FASTEST",
                        containerColor = fastestRouteContainerColor,
                        contentColor = fastestRouteContentColor,
                    )
                }
                if (isSlowest) {
                    HistoryLabel(
                        text = "SLOWEST",
                        containerColor = MaterialTheme.colorScheme.errorContainer,
                        contentColor = MaterialTheme.colorScheme.onErrorContainer,
                    )
                }
                if (sample.triggerSource == TriggerSource.Test) {
                    HistoryLabel(
                        text = "TEST",
                        containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                        contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                    )
                }
                if (sample.triggerSource == TriggerSource.Forecast) {
                    HistoryLabel(
                        text = "FORECAST",
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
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

internal fun History.visibleForHistory(showForecasts: Boolean): History =
    copy(samples = samples.filter { showForecasts || it.triggerSource != TriggerSource.Forecast })

private fun RouteSample.selectionKey(): Any =
    id.takeIf { it > 0 }
        ?: "$timestamp:$durationSeconds:$staticDurationSeconds:$distanceMeters:" +
        "$originName:$destinationName:$triggerSource:$direction"
