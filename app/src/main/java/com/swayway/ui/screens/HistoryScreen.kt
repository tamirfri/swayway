package com.swayway.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.History
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.text.font.FontWeight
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
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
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
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(vertical = 8.dp),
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
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 4.dp, bottom = 4.dp),
                            )
                        }
                        items(
                            items = interval.samples,
                            key = { sample -> sample.selectionKey() },
                        ) { sample ->
                            SampleItem(
                                sample = sample,
                                timeFormat = timeFormat,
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
                }
            }
        }
    }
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
                .padding(top = 8.dp, bottom = 4.dp),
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
    isFastest: Boolean = false,
    isSlowest: Boolean = false,
    isSelected: Boolean = false,
    onSelectedChange: (Boolean) -> Unit = {},
) {
    val isDelayed = sample.delaySeconds > 300 // More than 5 mins
    val canSelect = sample.id > 0

    Card(
        modifier =
            Modifier
                .fillMaxWidth()
                .clickable(enabled = canSelect) { onSelectedChange(!isSelected) },
    ) {
        Row(
            modifier =
                Modifier
                    .padding(start = 4.dp, end = 10.dp, top = 6.dp, bottom = 6.dp)
                    .fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Checkbox(
                checked = isSelected,
                onCheckedChange = onSelectedChange,
                enabled = canSelect,
            )
            Text(
                text = timeFormat.format(Instant.ofEpochMilli(sample.timestamp)),
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Bold,
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = sample.durationSeconds.formatSampleDuration(),
                style = MaterialTheme.typography.titleSmall,
                color =
                    when {
                        isFastest && !isSlowest -> MaterialTheme.colorScheme.primary
                        isSlowest && !isFastest -> MaterialTheme.colorScheme.error
                        else -> MaterialTheme.colorScheme.onSurface
                    },
                fontWeight = if (isFastest || isSlowest) FontWeight.Black else FontWeight.Bold,
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = sample.direction.spacedRouteEmojiLabel(),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.width(8.dp))
            FlowRow(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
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
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp),
        )
    }
}

private fun String.plural(count: Int): String = if (count == 1) this else "${this}s"

private fun RouteSample.selectionKey(): Any =
    id.takeIf { it > 0 }
        ?: "$timestamp:$durationSeconds:$staticDurationSeconds:$distanceMeters:" +
        "$originName:$destinationName:$triggerSource:$direction"
