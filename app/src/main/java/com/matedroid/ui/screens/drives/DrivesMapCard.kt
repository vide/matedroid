package com.matedroid.ui.screens.drives

import android.graphics.Paint
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.matedroid.R
import com.matedroid.ui.components.MapCornerButton
import com.matedroid.ui.components.MapGestureMode
import com.matedroid.ui.components.MapOverlayChip
import com.matedroid.ui.components.RouteMapView
import com.matedroid.ui.components.boundingBoxOf
import com.matedroid.ui.theme.CarColorPalette
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Polyline

/** Translucent, so the roads driven most often stand out where the routes overlap. */
private const val ROUTE_ALPHA = 0.65f
private const val ROUTE_STROKE_WIDTH = 8f

/**
 * Map with the routes of all the listed drives. [onShown] fires when the card is first composed:
 * routes cost one request per drive, so nothing is downloaded until the map is on screen.
 */
@Composable
internal fun DrivesMapCard(
    state: DrivesMapUiState,
    palette: CarColorPalette,
    onShown: () -> Unit,
    modifier: Modifier = Modifier
) {
    LaunchedEffect(Unit) { onShown() }

    var isFullscreen by rememberSaveable { mutableStateOf(false) }

    DrivesMapContent(
        state = state,
        palette = palette,
        gestureMode = MapGestureMode.TWO_FINGER_PAN,
        modifier = modifier
            .fillMaxWidth()
            .height(300.dp)
            .clip(RoundedCornerShape(12.dp))
    ) {
        MapCornerButton(
            icon = Icons.Default.Fullscreen,
            contentDescription = stringResource(R.string.fullscreen),
            onClick = { isFullscreen = true }
        )
    }

    if (isFullscreen) {
        Dialog(
            onDismissRequest = { isFullscreen = false },
            properties = DialogProperties(
                dismissOnClickOutside = false,
                usePlatformDefaultWidth = false,
                decorFitsSystemWindows = false
            )
        ) {
            DrivesMapContent(
                state = state,
                palette = palette,
                gestureMode = MapGestureMode.FULL,
                overlayInsets = WindowInsets.systemBars,
                modifier = Modifier.fillMaxSize()
            ) {
                MapCornerButton(
                    icon = Icons.Default.FullscreenExit,
                    contentDescription = stringResource(R.string.exit_fullscreen),
                    onClick = { isFullscreen = false }
                )
            }
        }
    }
}

@Composable
private fun DrivesMapContent(
    state: DrivesMapUiState,
    palette: CarColorPalette,
    gestureMode: MapGestureMode,
    modifier: Modifier = Modifier,
    overlayInsets: WindowInsets = WindowInsets(0, 0, 0, 0),
    cornerButton: @Composable BoxScope.() -> Unit
) {
    val routeColor = palette.accent.copy(alpha = ROUTE_ALPHA).toArgb()
    // Unrelated update passes must not rebuild the overlays or take the camera from the user.
    val lastApplied = remember { arrayOfNulls<Any>(2) }

    Box(modifier = modifier.background(MaterialTheme.colorScheme.surface)) {
        RouteMapView(
            gestureMode = gestureMode,
            dimTiles = true,
            deferMount = true,
            update = { mapView ->
                val routesChanged = lastApplied[0] != state.routes
                if (routesChanged || lastApplied[1] != routeColor) {
                    lastApplied[0] = state.routes
                    lastApplied[1] = routeColor
                    drawRoutes(mapView, state.routes, routeColor)
                    if (routesChanged) fitCamera(mapView, state.routes)
                }
            },
            modifier = Modifier.fillMaxSize()
        )

        // Covers osmdroid's world view until there is something to draw.
        if (state.routes.isEmpty()) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center
            ) {
                if (state.isLoading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(32.dp),
                        color = palette.accent
                    )
                } else {
                    Text(
                        text = stringResource(R.string.drives_map_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(32.dp)
                    )
                }
            }
        }

        Box(
            modifier = Modifier
                .matchParentSize()
                .windowInsetsPadding(overlayInsets)
        ) {
            // Only when the map is not showing every listed drive: still loading, over the
            // limit, failed, or recorded without GPS.
            val count = if (state.isLoading) state.processedCount else state.routes.size
            if ((state.isLoading && state.requestedCount > 0) || count in 1 until state.driveCount) {
                MapOverlayChip(
                    text = stringResource(
                        R.string.drives_map_partial,
                        count,
                        if (state.isLoading) state.requestedCount else state.driveCount
                    ),
                    palette = palette,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(12.dp)
                )
            }
            cornerButton()
        }
    }
}

private fun drawRoutes(mapView: MapView, routes: List<List<GeoPoint>>, color: Int) {
    mapView.overlays.clear()
    routes.forEach { points ->
        mapView.overlays.add(
            Polyline().apply {
                setPoints(points)
                outlinePaint.color = color
                outlinePaint.strokeWidth = ROUTE_STROKE_WIDTH
                outlinePaint.strokeCap = Paint.Cap.ROUND
                outlinePaint.strokeJoin = Paint.Join.ROUND
            }
        )
    }
    mapView.invalidate()
}

private fun fitCamera(mapView: MapView, routes: List<List<GeoPoint>>) {
    if (routes.isEmpty()) return
    val boundingBox = boundingBoxOf(routes.flatten())
    // osmdroid can only work out the zoom level once the view has a size.
    if (mapView.isLayoutOccurred) {
        mapView.zoomToBoundingBox(boundingBox, false)
    } else {
        mapView.addOnFirstLayoutListener { _, _, _, _, _ ->
            mapView.zoomToBoundingBox(boundingBox, false)
        }
    }
}
