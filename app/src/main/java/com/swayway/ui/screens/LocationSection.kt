package com.swayway.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.swayway.domain.Location
import com.swayway.domain.LocationTarget
import com.swayway.ui.viewmodel.PasteStatus

@Composable
internal fun LocationsHintCard() {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors =
            CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.secondaryContainer,
            ),
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                text = "Setting a location — two options:",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text =
                    "1. Tap Maps¹ — long-press to drop a pin, tap Share, pick " +
                        "SwayWay. The card that pops up applies the location to " +
                        "Home or Work.\n" +
                        "2. Paste a Maps link or \"lat, lon\" pair into the field², " +
                        "then tap Resolve.",
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

@Composable
internal fun LocationSection(
    title: String,
    icon: ImageVector,
    target: LocationTarget,
    location: Location?,
    pasteStatus: PasteStatus,
    onLocationChanged: (Location) -> Unit,
    onPasteForTarget: (String, LocationTarget) -> Unit,
    onDismissPasteStatus: () -> Unit,
) {
    val context = LocalContext.current

    var nameText by remember(location) { mutableStateOf(location?.name.orEmpty()) }
    var latText by remember(location) { mutableStateOf(location?.latitude?.toString().orEmpty()) }
    var lonText by remember(location) { mutableStateOf(location?.longitude?.toString().orEmpty()) }
    var pasteText by remember(target) { mutableStateOf("") }

    LaunchedEffect(pasteStatus) {
        if (pasteStatus is PasteStatus.Success) {
            pasteText = ""
        }
    }

    fun emitIfComplete() {
        val lat = latText.toDoubleOrNull() ?: return
        val lon = lonText.toDoubleOrNull() ?: return
        if (nameText.isBlank()) return
        onLocationChanged(Location(latitude = lat, longitude = lon, name = nameText))
    }

    fun openInMaps() {
        val uri =
            if (location != null && !location.latitude.isNaN() && !location.longitude.isNaN()) {
                val label = location.name.takeIf { it.isNotBlank() } ?: "SwayWay"
                Uri.parse("geo:${location.latitude},${location.longitude}?q=${location.latitude},${location.longitude}($label)")
            } else {
                Uri.parse("geo:0,0?q=")
            }
        val intent = Intent(Intent.ACTION_VIEW, uri)
        context.startActivity(Intent.createChooser(intent, "Open Google Maps"))
    }

    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null)
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedButton(
                onClick = ::openInMaps,
                modifier = Modifier.height(COMPACT_CONTROL_HEIGHT),
            ) {
                Icon(Icons.Rounded.Map, contentDescription = null)
                Spacer(modifier = Modifier.width(4.dp))
                Text("Maps¹")
            }
            Spacer(modifier = Modifier.width(8.dp))
            CompactPasteField(
                value = pasteText,
                onValueChange = { pasteText = it },
                status = pasteStatus,
                onResolve = { onPasteForTarget(pasteText, target) },
                modifier = Modifier.weight(1f),
            )
        }

        PasteStatusLine(
            status = pasteStatus,
            onDismiss = onDismissPasteStatus,
        )

        LocationMapPreview(
            location = location,
            onLocationChanged = onLocationChanged,
        )

        Spacer(modifier = Modifier.height(16.dp))

        OutlinedTextField(
            value = nameText,
            onValueChange = {
                nameText = it
                emitIfComplete()
            },
            label = { Text("Name") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
        )

        Spacer(modifier = Modifier.height(8.dp))

        Row {
            OutlinedTextField(
                value = latText,
                onValueChange = {
                    latText = it
                    emitIfComplete()
                },
                label = { Text("Latitude") },
                modifier = Modifier.weight(1f),
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            )
            Spacer(modifier = Modifier.width(8.dp))
            OutlinedTextField(
                value = lonText,
                onValueChange = {
                    lonText = it
                    emitIfComplete()
                },
                label = { Text("Longitude") },
                modifier = Modifier.weight(1f),
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            )
        }
    }
}

@Composable
private fun CompactPasteField(
    value: String,
    onValueChange: (String) -> Unit,
    status: PasteStatus,
    onResolve: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isResolving = status is PasteStatus.InFlight
    val colors = MaterialTheme.colorScheme
    val textStyle = MaterialTheme.typography.bodySmall.copy(color = colors.onSurface)

    Row(
        modifier =
            modifier
                .height(COMPACT_CONTROL_HEIGHT)
                .border(
                    width = 1.dp,
                    color = colors.outline,
                    shape = RoundedCornerShape(COMPACT_CONTROL_HEIGHT / 2),
                ).padding(start = 12.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(modifier = Modifier.weight(1f)) {
            if (value.isBlank()) {
                Text(
                    text = "Paste Maps link²",
                    style = textStyle,
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                )
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                modifier = Modifier.fillMaxWidth(),
                textStyle = textStyle,
                singleLine = true,
                enabled = !isResolving,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
            )
        }
        Spacer(modifier = Modifier.width(4.dp))
        if (isResolving) {
            CircularProgressIndicator(
                modifier = Modifier.height(16.dp),
                strokeWidth = 2.dp,
            )
        } else {
            TextButton(
                onClick = onResolve,
                enabled = value.isNotBlank(),
                contentPadding = PaddingValues(horizontal = 8.dp),
                modifier = Modifier.height(COMPACT_CONTROL_HEIGHT),
            ) {
                Text("Resolve")
            }
        }
    }
}

@Composable
private fun PasteStatusLine(
    status: PasteStatus,
    onDismiss: () -> Unit,
) {
    when (status) {
        is PasteStatus.Idle,
        is PasteStatus.Success,
        -> {
            Unit
        }

        is PasteStatus.InFlight -> {
            Spacer(modifier = Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(
                    modifier = Modifier.height(16.dp),
                    strokeWidth = 2.dp,
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Resolving…",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }

        is PasteStatus.Failure -> {
            Spacer(modifier = Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Couldn't read coordinates from that input.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = onDismiss) { Text("Dismiss") }
            }
        }
    }
}

private val COMPACT_CONTROL_HEIGHT = 40.dp
