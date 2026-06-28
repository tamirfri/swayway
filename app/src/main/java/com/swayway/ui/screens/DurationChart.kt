package com.swayway.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.swayway.domain.RouteSample
import com.swayway.domain.formatDurationMinutes
import java.time.Instant
import java.time.format.DateTimeFormatter

@Composable
internal fun DurationChart(
    samples: List<RouteSample>,
    timeFormat: DateTimeFormatter,
    isFastest: (RouteSample) -> Boolean,
    isSlowest: (RouteSample) -> Boolean,
    modifier: Modifier = Modifier,
    height: Dp = 150.dp,
    axis: DurationAxis? = null,
) {
    // A null axis means this chart stands alone, so anchor its own samples at
    // zero; callers showing several charts together pass a shared axis instead.
    val chartModel =
        remember(samples, axis) {
            (axis ?: durationAxis(listOf(samples)))?.let { durationChartModel(samples, it) }
        } ?: return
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
                        .height(height),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Column(
                    modifier =
                        Modifier
                            .width(44.dp)
                            .fillMaxHeight(),
                    verticalArrangement = Arrangement.SpaceBetween,
                ) {
                    DurationChartAxisLabel(chartModel.maxDurationMinutes.formatDurationMinutes())
                    DurationChartAxisLabel(chartModel.minDurationMinutes.formatDurationMinutes())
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
                DurationChartAxisLabel(startTime)
                Spacer(modifier = Modifier.weight(1f))
                DurationChartAxisLabel(endTime)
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
    val fastestColor = fastestRouteColor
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
private fun DurationChartAxisLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Clip,
    )
}

internal val fastestRouteColor = Color(0xFF81C784)
internal val fastestRouteContainerColor = Color(0xFFC8E6C9)
internal val fastestRouteContentColor = Color(0xFF1B5E20)
