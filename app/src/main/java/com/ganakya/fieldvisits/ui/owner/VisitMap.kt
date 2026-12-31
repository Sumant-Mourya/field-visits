package com.ganakya.fieldvisits.ui.owner

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.ganakya.fieldvisits.team.Place
import com.ganakya.fieldvisits.team.TeamVisit
import com.ganakya.fieldvisits.ui.common.formatTime
import kotlin.math.PI
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.log2
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sinh
import kotlin.math.tan

/**
 * The map's projection (Web Mercator), as every tile server uses it: the whole world is a square
 * from 0 to 1, and each zoom level doubles its size.
 */
internal data class WorldPoint(val x: Double, val y: Double)

internal fun Place.toWorld(): WorldPoint {
    val lat = Math.toRadians(latitude.coerceIn(-85.0, 85.0))
    return WorldPoint((longitude + 180) / 360, (1 - ln(tan(lat) + 1 / cos(lat)) / PI) / 2)
}

internal fun WorldPoint.toPlace() = Place(Math.toDegrees(atan(sinh(PI * (1 - 2 * y)))), x * 360 - 180)

/** Where the map is looking. */
@Stable
internal class Camera(centerX: Double, centerY: Double, zoom: Double) {
    var centerX by mutableDoubleStateOf(centerX)
        private set
    var centerY by mutableDoubleStateOf(centerY)
        private set
    var zoom by mutableDoubleStateOf(zoom)
        private set

    fun worldPx(tilePx: Float): Double = tilePx * 2.0.pow(zoom)

    /** Drags by [pan] and zooms by [factor], keeping what is under the fingers where it is. */
    fun move(fromCenter: Offset, pan: Offset, factor: Float, tilePx: Float) {
        val before = worldPx(tilePx)
        val x = centerX + fromCenter.x / before
        val y = centerY + fromCenter.y / before
        zoom = (zoom + log2(factor.toDouble())).coerceIn(MIN_ZOOM, MAX_ZOOM)
        val after = worldPx(tilePx)
        centerX = (x - (fromCenter.x + pan.x) / after).coerceIn(0.0, 1.0)
        centerY = (y - (fromCenter.y + pan.y) / after).coerceIn(0.0, 1.0)
    }

    companion object {
        const val MIN_ZOOM = 2.0
        const val MAX_ZOOM = 18.0

        /** Shows all of [points], with a margin, and no closer than street level. */
        fun showing(points: List<WorldPoint>, widthPx: Float, heightPx: Float, tilePx: Float): Camera {
            if (points.isEmpty()) return Camera(0.5, 0.4, MIN_ZOOM)
            val left = points.minOf { it.x }
            val right = points.maxOf { it.x }
            val top = points.minOf { it.y }
            val bottom = points.maxOf { it.y }
            fun zoomFor(span: Double, px: Float) = if (span <= 0) MAX_ZOOM else log2(px * 0.7 / (span * tilePx))
            val zoom = min(zoomFor(right - left, widthPx), zoomFor(bottom - top, heightPx))
            return Camera((left + right) / 2, (top + bottom) / 2, zoom.coerceIn(MIN_ZOOM, 16.0))
        }
    }
}

/**
 * Where the visits were logged. For a single day each agent's stops are numbered and joined in the
 * order they were made.
 *
 * It draws OpenStreetMap's tiles itself. A map library would be many times the size of this app,
 * and Google's needs a paid account. [fitKey] is what the list is of: a new one frames the map again.
 */
@Composable
fun VisitMap(
    visits: List<TeamVisit>,
    oneDay: Boolean,
    fitKey: Any,
    onOpen: (TeamVisit) -> Unit,
    modifier: Modifier = Modifier,
) {
    val shown = remember(visits) { visits.take(MAX_MARKERS) }
    val points = remember(shown) { shown.associate { it.id to it.place.toWorld() } }
    val agentIds = remember(shown) { shown.map { it.agentId }.distinct().sorted() }
    val routes = remember(shown) { shown.groupBy { it.agentId }.mapValues { (_, own) -> own.sortedBy { it.loggedAt } } }
    val context = LocalContext.current

    BoxWithConstraints(
        modifier
            .clipToBounds()
            .background(MaterialTheme.colorScheme.surfaceContainerHigh),
    ) {
        val width = constraints.maxWidth.toFloat()
        val height = constraints.maxHeight.toFloat()
        val tilePx = with(LocalDensity.current) { TILE_DP.dp.toPx() }
        val camera = remember(fitKey, shown.isEmpty(), width, height) {
            Camera.showing(points.values.toList(), width, height, tilePx)
        }

        fun onScreen(point: WorldPoint): Offset {
            val world = camera.worldPx(tilePx)
            return Offset(
                ((point.x - camera.centerX) * world + width / 2).toFloat(),
                ((point.y - camera.centerY) * world + height / 2).toFloat(),
            )
        }

        Box(
            Modifier
                .fillMaxSize()
                .pointerInput(camera) {
                    detectTransformGestures { centroid, pan, zoom, _ ->
                        camera.move(centroid - Offset(width / 2, height / 2), pan, zoom, tilePx)
                    }
                },
        ) {
            Tiles(camera, width, height, tilePx)
            if (oneDay) {
                Canvas(Modifier.fillMaxSize()) {
                    routes.forEach { (agentId, own) ->
                        val path = Path()
                        own.forEachIndexed { index, visit ->
                            val at = onScreen(points.getValue(visit.id))
                            if (index == 0) path.moveTo(at.x, at.y) else path.lineTo(at.x, at.y)
                        }
                        drawPath(
                            path,
                            agentColor(agentIds.indexOf(agentId)).copy(alpha = 0.7f),
                            style = Stroke(3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                        )
                    }
                }
            }
            routes.forEach { (agentId, own) ->
                own.forEachIndexed { index, visit ->
                    key(visit.id) {
                        Marker(
                            text = if (oneDay) "${index + 1}" else "",
                            description = "${visit.shopName}, ${visit.agentName}, ${formatTime(visit.loggedAt)}",
                            color = agentColor(agentIds.indexOf(agentId)),
                            onClick = { onOpen(visit) },
                            modifier = Modifier.offset {
                                val at = onScreen(points.getValue(visit.id))
                                val half = (MARKER_DP.dp.toPx() / 2)
                                IntOffset((at.x - half).roundToInt(), (at.y - half).roundToInt())
                            },
                        )
                    }
                }
            }
        }

        Column(
            verticalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 12.dp, bottom = 36.dp),
        ) {
            SmallFloatingActionButton(onClick = { camera.move(Offset.Zero, Offset.Zero, 2f, tilePx) }) {
                Icon(Icons.Rounded.Add, contentDescription = "Zoom in")
            }
            SmallFloatingActionButton(onClick = { camera.move(Offset.Zero, Offset.Zero, 0.5f, tilePx) }) {
                Icon(Icons.Rounded.Remove, contentDescription = "Zoom out")
            }
        }
        if (oneDay && agentIds.size > 1) {
            AgentKey(agentIds.map { id -> routes.getValue(id).first().agentName }, Modifier.align(Alignment.TopStart).padding(12.dp))
        }
        // OpenStreetMap asks for this on every map made from its data.
        Surface(color = Color.White.copy(alpha = 0.85f), contentColor = Color(0xFF1F2937), modifier = Modifier.align(Alignment.BottomStart)) {
            Text(
                "© OpenStreetMap contributors" + if (visits.size > MAX_MARKERS) "  ·  latest $MAX_MARKERS visits" else "",
                style = MaterialTheme.typography.labelSmall,
                modifier = Modifier
                    .clickable {
                        runCatching {
                            context.startActivity(Intent(Intent.ACTION_VIEW, "https://www.openstreetmap.org/copyright".toUri()))
                        }
                    }
                    .padding(horizontal = 8.dp, vertical = 6.dp),
            )
        }
    }
}

@Composable
private fun Tiles(camera: Camera, width: Float, height: Float, tilePx: Float) {
    val context = LocalContext.current
    val level = floor(camera.zoom).toInt()
    val count = 1 shl level
    val world = camera.worldPx(tilePx)
    val left = camera.centerX * world - width / 2
    val top = camera.centerY * world - height / 2
    val size = world / count
    for (x in max(0, floor(left / size).toInt())..min(count - 1, floor((left + width) / size).toInt())) {
        for (y in max(0, floor(top / size).toInt())..min(count - 1, floor((top + height) / size).toInt())) {
            key(level, x, y) {
                // Rounded edges, not rounded sizes, so that neighbouring tiles always touch.
                val x0 = (x * size - left).roundToInt()
                val y0 = (y * size - top).roundToInt()
                val x1 = ((x + 1) * size - left).roundToInt()
                val y1 = ((y + 1) * size - top).roundToInt()
                AsyncImage(
                    model = remember(level, x, y) {
                        ImageRequest.Builder(context)
                            .data("$TILE_SERVER/$level/$x/$y.png")
                            .setHeader("User-Agent", TILE_USER_AGENT)
                            .crossfade(true)
                            .build()
                    },
                    contentDescription = null,
                    contentScale = ContentScale.FillBounds,
                    modifier = Modifier.layout { measurable, _ ->
                        val tile = measurable.measure(Constraints.fixed(x1 - x0, y1 - y0))
                        layout(tile.width, tile.height) { tile.place(x0, y0) }
                    },
                )
            }
        }
    }
}

@Composable
private fun Marker(text: String, description: String, color: Color, onClick: () -> Unit, modifier: Modifier) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(MARKER_DP.dp)
            .clickable(onClick = onClick)
            .semantics { contentDescription = description },
    ) {
        Surface(
            shape = CircleShape,
            color = color,
            contentColor = Color.White,
            border = BorderStroke(2.dp, Color.White),
            shadowElevation = 3.dp,
            modifier = Modifier.size(if (text.isEmpty()) 18.dp else 30.dp),
        ) {
            Box(contentAlignment = Alignment.Center) { Text(text, style = MaterialTheme.typography.labelMedium) }
        }
    }
}

@Composable
private fun AgentKey(names: List<String>, modifier: Modifier) {
    Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f), modifier = modifier) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
            names.forEachIndexed { index, name ->
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(10.dp).background(agentColor(index), CircleShape))
                    Text(name, style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }
}

private val agentColors = listOf(
    Color(0xFF17614E),
    Color(0xFF1D4ED8),
    Color(0xFFB45309),
    Color(0xFF9D174D),
    Color(0xFF6D28D9),
    Color(0xFF0E7490),
)

private fun agentColor(index: Int): Color = agentColors[index.coerceAtLeast(0) % agentColors.size]

/** OpenStreetMap's own server: free for light use like this. A busy app should use a paid one. */
private const val TILE_SERVER = "https://tile.openstreetmap.org"
private const val TILE_USER_AGENT = "VisitMap/2.0 (Android)"

/** Tiles are 256 px. Drawn at this size their labels are readable without being too blurred. */
private const val TILE_DP = 192
private const val MARKER_DP = 48
private const val MAX_MARKERS = 200
