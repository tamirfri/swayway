package com.swayway.ui.screens

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import com.swayway.domain.Location
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.net.URL
import java.util.Locale
import kotlin.math.PI
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.sinh
import kotlin.math.tan
import android.graphics.Color as AndroidColor

@Composable
internal fun LocationMapPreview(
    location: Location?,
    onLocationChanged: (Location) -> Unit,
) {
    if (location == null) return
    if (location.latitude !in -90.0..90.0 || location.longitude !in -180.0..180.0) return

    val cachedMapImage = remember(location) { MapPreviewCache.get(location) }
    val mapImage by produceState<MapPreviewImage>(initialValue = cachedMapImage ?: MapPreviewImage.Loading, key1 = location) {
        if (cachedMapImage == null) {
            val rendered =
                withContext(Dispatchers.IO) {
                    location
                        .renderMapPreviewImage()
                        ?.let(MapPreviewImage::Loaded)
                        ?: MapPreviewImage.Unavailable
                }
            if (rendered is MapPreviewImage.Loaded) {
                MapPreviewCache.put(location, rendered)
            }
            value = rendered
        }
    }

    Spacer(modifier = Modifier.height(8.dp))
    Text(
        text = "%.6f, %.6f".format(Locale.US, location.latitude, location.longitude),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Spacer(modifier = Modifier.height(4.dp))
    Box(
        modifier =
            Modifier
                .fillMaxWidth()
                .height(MAP_PREVIEW_HEIGHT)
                .clip(MAP_PREVIEW_SHAPE)
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MAP_PREVIEW_SHAPE)
                .pointerInput(location) {
                    detectTapGestures { offset ->
                        adjustedLocationForMapTap(
                            location = location,
                            tapX = offset.x,
                            tapY = offset.y,
                            widthPx = size.width,
                            heightPx = size.height,
                        )?.let(onLocationChanged)
                    }
                },
        contentAlignment = Alignment.Center,
    ) {
        when (val image = mapImage) {
            MapPreviewImage.Loading -> {
                Text(
                    text = "Loading map...",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            MapPreviewImage.Unavailable -> {
                Text(
                    text = "Map unavailable",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            is MapPreviewImage.Loaded -> {
                Image(
                    bitmap = image.bitmap,
                    contentDescription = null,
                    contentScale = ContentScale.FillBounds,
                    modifier = Modifier.fillMaxSize(),
                )
                Text(
                    text = "© OpenStreetMap",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White,
                    modifier =
                        Modifier
                            .align(Alignment.BottomEnd)
                            .background(Color.Black.copy(alpha = 0.55f))
                            .padding(horizontal = 4.dp, vertical = 2.dp),
                )
            }
        }
    }
}

private sealed interface MapPreviewImage {
    data object Loading : MapPreviewImage

    data object Unavailable : MapPreviewImage

    data class Loaded(
        val bitmap: ImageBitmap,
    ) : MapPreviewImage
}

private object MapPreviewCache {
    private const val MAX_IMAGES = 8

    private val images =
        object : LinkedHashMap<Location, MapPreviewImage>(MAX_IMAGES, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Location, MapPreviewImage>?): Boolean = size > MAX_IMAGES
        }

    @Synchronized
    fun get(location: Location): MapPreviewImage? = images[location]

    @Synchronized
    fun put(
        location: Location,
        image: MapPreviewImage,
    ) {
        images[location] = image
    }
}

private suspend fun Location.renderMapPreviewImage(): ImageBitmap? {
    val center = slippyPixel(latitude = latitude, longitude = longitude, zoom = MAP_TILE_ZOOM)
    val left = center.x - MAP_PREVIEW_PIXEL_WIDTH / 2.0
    val top = center.y - MAP_PREVIEW_PIXEL_HEIGHT / 2.0
    val firstTileX = floor(left / MAP_TILE_SIZE).toInt()
    val lastTileX = floor((left + MAP_PREVIEW_PIXEL_WIDTH) / MAP_TILE_SIZE).toInt()
    val firstTileY = floor(top / MAP_TILE_SIZE).toInt()
    val lastTileY = floor((top + MAP_PREVIEW_PIXEL_HEIGHT) / MAP_TILE_SIZE).toInt()
    val bitmap = Bitmap.createBitmap(MAP_PREVIEW_PIXEL_WIDTH, MAP_PREVIEW_PIXEL_HEIGHT, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    canvas.drawColor(AndroidColor.rgb(54, 55, 58))

    for (tileY in firstTileY..lastTileY) {
        for (tileX in firstTileX..lastTileX) {
            currentCoroutineContext().ensureActive()
            val tile = fetchMapTile(tileX = tileX, tileY = tileY, zoom = MAP_TILE_ZOOM) ?: continue
            val x = (tileX * MAP_TILE_SIZE - left).toFloat()
            val y = (tileY * MAP_TILE_SIZE - top).toFloat()
            canvas.drawBitmap(tile, x, y, null)
        }
    }

    drawMapMarker(canvas)
    return bitmap.asImageBitmap()
}

private fun fetchMapTile(
    tileX: Int,
    tileY: Int,
    zoom: Int,
): Bitmap? {
    val tileCount = 1 shl zoom
    if (tileY !in 0 until tileCount) return null
    val wrappedTileX = ((tileX % tileCount) + tileCount) % tileCount
    val connection =
        URL("https://tile.openstreetmap.org/$zoom/$wrappedTileX/$tileY.png")
            .openConnection()
    connection.setRequestProperty("User-Agent", MAP_TILE_USER_AGENT)
    connection.connectTimeout = MAP_TILE_TIMEOUT_MILLIS
    connection.readTimeout = MAP_TILE_TIMEOUT_MILLIS
    return runCatching {
        connection.getInputStream().use(BitmapFactory::decodeStream)
    }.getOrNull()
}

private fun drawMapMarker(canvas: Canvas) {
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    val x = MAP_PREVIEW_PIXEL_WIDTH / 2f
    val y = MAP_PREVIEW_PIXEL_HEIGHT / 2f
    paint.color = AndroidColor.WHITE
    canvas.drawCircle(x, y, 15f, paint)
    paint.color = AndroidColor.rgb(220, 38, 38)
    canvas.drawCircle(x, y, 11f, paint)
    paint.color = AndroidColor.WHITE
    canvas.drawCircle(x, y, 4f, paint)
}

internal fun adjustedLocationForMapTap(
    location: Location,
    tapX: Float,
    tapY: Float,
    widthPx: Int,
    heightPx: Int,
): Location? {
    if (widthPx <= 0 || heightPx <= 0) return null
    val center = slippyPixel(latitude = location.latitude, longitude = location.longitude, zoom = MAP_TILE_ZOOM)
    val x =
        center.x +
            tapX.coerceIn(0f, widthPx.toFloat()) / widthPx * MAP_PREVIEW_PIXEL_WIDTH -
            MAP_PREVIEW_PIXEL_WIDTH / 2.0
    val y =
        center.y +
            tapY.coerceIn(0f, heightPx.toFloat()) / heightPx * MAP_PREVIEW_PIXEL_HEIGHT -
            MAP_PREVIEW_PIXEL_HEIGHT / 2.0
    val coordinate = coordinateFromSlippyPixel(MapPixel(x = x, y = y), MAP_TILE_ZOOM)
    return location.copy(latitude = coordinate.latitude, longitude = coordinate.longitude)
}

private fun slippyPixel(
    latitude: Double,
    longitude: Double,
    zoom: Int,
): MapPixel {
    val sinProjection =
        ln(
            tan(latitude * PI / 180.0) +
                1.0 / cos(latitude * PI / 180.0),
        )
    val scale = (1 shl zoom) * MAP_TILE_SIZE
    return MapPixel(
        x = (longitude + 180.0) / 360.0 * scale,
        y = (1.0 - sinProjection / PI) / 2.0 * scale,
    )
}

private fun coordinateFromSlippyPixel(
    pixel: MapPixel,
    zoom: Int,
): MapCoordinate {
    val scale = (1 shl zoom) * MAP_TILE_SIZE
    val longitude = pixel.x / scale * 360.0 - 180.0
    val mercator = PI - 2.0 * PI * pixel.y / scale
    val latitude = 180.0 / PI * atan(sinh(mercator))
    return MapCoordinate(latitude = latitude, longitude = longitude)
}

private data class MapPixel(
    val x: Double,
    val y: Double,
)

private data class MapCoordinate(
    val latitude: Double,
    val longitude: Double,
)

private val MAP_PREVIEW_HEIGHT = 120.dp
private val MAP_PREVIEW_SHAPE = RoundedCornerShape(8.dp)
private const val MAP_PREVIEW_PIXEL_WIDTH = 600
private const val MAP_PREVIEW_PIXEL_HEIGHT = 240
private const val MAP_TILE_SIZE = 256
private const val MAP_TILE_ZOOM = 16
private const val MAP_TILE_TIMEOUT_MILLIS = 5_000
private const val MAP_TILE_USER_AGENT = "SwayWay Android map preview"
