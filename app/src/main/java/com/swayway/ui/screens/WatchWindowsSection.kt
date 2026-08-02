package com.swayway.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessTime
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MultiChoiceSegmentedButtonRow
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.swayway.domain.AppConfig
import com.swayway.domain.Direction
import com.swayway.domain.TimeWindow
import com.swayway.domain.defaultWatchWindow
import java.time.DayOfWeek
import java.time.format.TextStyle
import java.util.Locale

@Composable
internal fun WatchWindowsSection(
    config: AppConfig,
    onConfigChanged: (AppConfig) -> Unit,
) {
    Text(
        text = "Watch windows",
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
    )
    Text(
        text =
            "Days and times when SwayWay checks the route. Outside windows the " +
                "worker sleeps until the next start — no API quota burned.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )

    Spacer(modifier = Modifier.height(12.dp))

    DirectionWindowRow(
        title = "Home → Work",
        direction = Direction.HomeToWork,
        weekdays = config.homeToWorkWeekdays,
        window = config.homeToWorkWindow,
        onWeekdaysChanged = { onConfigChanged(config.copy(homeToWorkWeekdays = it)) },
        onWindowChanged = { onConfigChanged(config.copy(homeToWorkWindow = it)) },
    )

    Spacer(modifier = Modifier.height(12.dp))

    DirectionWindowRow(
        title = "Work → Home",
        direction = Direction.WorkToHome,
        weekdays = config.workToHomeWeekdays,
        window = config.workToHomeWindow,
        onWeekdaysChanged = { onConfigChanged(config.copy(workToHomeWeekdays = it)) },
        onWindowChanged = { onConfigChanged(config.copy(workToHomeWindow = it)) },
    )
}

@Composable
private fun WeekdayButtonGroup(
    selected: Set<DayOfWeek>,
    onChanged: (Set<DayOfWeek>) -> Unit,
) {
    val locale = LocalLocale.current.platformLocale
    MultiChoiceSegmentedButtonRow(
        modifier = Modifier.fillMaxWidth(),
        space = 0.dp,
    ) {
        WeekdayDisplayOrder.forEachIndexed { index, day ->
            val isSelected = day in selected
            SegmentedButton(
                checked = isSelected,
                onCheckedChange = { checked ->
                    onChanged(if (checked) selected + day else selected - day)
                },
                shape = SegmentedButtonDefaults.itemShape(index = index, count = WeekdayDisplayOrder.size),
                modifier =
                    Modifier
                        .weight(1f)
                        .semantics { contentDescription = day.fullLabel(locale) },
                contentPadding = PaddingValues(horizontal = 0.dp),
                icon = {},
                label = {
                    Text(
                        text = day.narrowLabel(locale),
                        maxLines = 1,
                    )
                },
            )
        }
    }
}

private val WeekdayDisplayOrder: List<DayOfWeek> =
    listOf(
        DayOfWeek.SUNDAY,
        DayOfWeek.MONDAY,
        DayOfWeek.TUESDAY,
        DayOfWeek.WEDNESDAY,
        DayOfWeek.THURSDAY,
        DayOfWeek.FRIDAY,
        DayOfWeek.SATURDAY,
    )

private fun DayOfWeek.narrowLabel(locale: Locale): String = getDisplayName(TextStyle.NARROW, locale)

private fun DayOfWeek.fullLabel(locale: Locale): String = getDisplayName(TextStyle.FULL, locale)

@Composable
private fun DirectionWindowRow(
    title: String,
    direction: Direction,
    weekdays: Set<DayOfWeek>,
    window: TimeWindow?,
    onWeekdaysChanged: (Set<DayOfWeek>) -> Unit,
    onWindowChanged: (TimeWindow?) -> Unit,
) {
    var lastWindow by remember(direction) {
        mutableStateOf(window ?: direction.defaultWatchWindow)
    }
    if (window != null && window != lastWindow) {
        lastWindow = window
    }
    val enabled = window != null

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.AccessTime, contentDescription = null)
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.weight(1f),
        )
        Switch(
            checked = enabled,
            onCheckedChange = { checked ->
                onWindowChanged(if (checked) lastWindow else null)
            },
        )
    }

    if (window != null) {
        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.CalendarMonth, contentDescription = null)
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "Days",
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f),
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
        WeekdayButtonGroup(
            selected = weekdays,
            onChanged = onWeekdaysChanged,
        )
        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            TimePill(
                label = "Start",
                hour = window.startHour,
                minute = window.startMinute,
                onChange = { newHour, newMinute ->
                    val newStart = newHour * 60 + newMinute
                    if (newStart < window.endMinuteOfDay) {
                        onWindowChanged(window.copy(startMinuteOfDay = newStart))
                    }
                },
            )
            TimePill(
                label = "End",
                hour = window.endHour,
                minute = window.endMinute,
                onChange = { newHour, newMinute ->
                    val newEnd = newHour * 60 + newMinute
                    if (newEnd > window.startMinuteOfDay) {
                        onWindowChanged(window.copy(endMinuteOfDay = newEnd))
                    }
                },
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimePill(
    label: String,
    hour: Int,
    minute: Int,
    onChange: (hour: Int, minute: Int) -> Unit,
) {
    val context = LocalContext.current
    val use24Hour =
        android.text.format.DateFormat
            .is24HourFormat(context)
    var showPicker by remember { mutableStateOf(false) }

    OutlinedButton(onClick = { showPicker = true }) {
        Text("$label  ${String.format(Locale.ROOT, "%02d:%02d", hour, minute)}")
    }

    if (showPicker) {
        val pickerState =
            rememberTimePickerState(
                initialHour = hour,
                initialMinute = minute,
                is24Hour = use24Hour,
            )
        AlertDialog(
            onDismissRequest = { showPicker = false },
            title = { Text("$label time") },
            text = { TimePicker(state = pickerState) },
            confirmButton = {
                TextButton(onClick = {
                    onChange(pickerState.hour, pickerState.minute)
                    showPicker = false
                }) { Text("OK") }
            },
            dismissButton = {
                TextButton(onClick = { showPicker = false }) { Text("Cancel") }
            },
        )
    }
}
