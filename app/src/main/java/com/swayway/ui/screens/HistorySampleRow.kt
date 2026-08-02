package com.swayway.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.swayway.domain.RouteSample
import com.swayway.domain.TriggerSource
import com.swayway.domain.formatSampleDuration
import com.swayway.domain.spacedRouteEmojiLabel
import java.time.Instant
import java.time.format.DateTimeFormatter

@Composable
internal fun HistorySampleRow(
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
