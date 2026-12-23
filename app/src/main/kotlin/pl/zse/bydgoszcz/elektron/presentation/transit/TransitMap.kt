package pl.zse.bydgoszcz.elektron.presentation.transit

import pl.zse.bydgoszcz.elektron.presentation.common.ElektronSheet
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.platform.LocalWindowInfo
import pl.zse.bydgoszcz.elektron.presentation.common.SafeUrls
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import org.osmdroid.config.Configuration
import org.osmdroid.tileprovider.tilesource.XYTileSource
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.CustomZoomButtonsController
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import pl.zse.bydgoszcz.elektron.BuildConfig
import pl.zse.bydgoszcz.elektron.domain.model.SchoolTransit
import pl.zse.bydgoszcz.elektron.domain.model.TransitDestination
import java.io.File
import java.util.concurrent.TimeUnit
import android.content.Context
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import pl.zse.bydgoszcz.elektron.presentation.common.rememberExpandedSheetState
import pl.zse.bydgoszcz.elektron.presentation.common.theme.LocalGlass
import pl.zse.bydgoszcz.elektron.presentation.common.ElektronButton

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TransitMap(stops: List<TransitDestination>, destination: TransitDestination?, saving: Boolean, onSelect: (TransitDestination) -> Unit) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val keyboard = LocalSoftwareKeyboardController.current
    val focus = LocalFocusManager.current
    var selected by remember { mutableStateOf<TransitDestination?>(null) }
    val latestSelect by rememberUpdatedState(onSelect)
    val latestSaving by rememberUpdatedState(saving)
    val density = LocalDensity.current
    val colors = MaterialTheme.colorScheme
    val titleMaxHeight = with(density) { (LocalWindowInfo.current.containerSize.height.toDp() * 0.35f).coerceIn(48.dp, 160.dp) }
    val stopOverlay = remember(density.density, density.fontScale) {
        TransitStopOverlay(density.density, 12 * density.density * density.fontScale) {
            if (!latestSaving) {
                focus.clearFocus(); keyboard?.hide()
                selected = it
            }
        }
    }
    val map = remember(context, owner) {
        createOsmMap(context, destination?.let { GeoPoint(it.latitude, it.longitude) } ?: GeoPoint(SchoolTransit.LATITUDE, SchoolTransit.LONGITUDE))
    }
    BindMapLifecycle(map)
    LaunchedEffect(stops) {
        if (stops.none { it.key == selected?.key }) selected = null
    }
    DisposableEffect(map, stopOverlay) {
        map.overlays.add(stopOverlay)
        onDispose { map.overlays.remove(stopOverlay) }
    }
    LaunchedEffect(map, stopOverlay, stops, selected?.key, colors.primary, colors.onPrimary, colors.surface, colors.onSurface) {
        stopOverlay.stops = stops
        stopOverlay.selectedKey = selected?.key
        stopOverlay.bottomInset = 0f
        stopOverlay.primary = colors.primary.toArgb()
        stopOverlay.foreground = colors.onPrimary.toArgb()
        stopOverlay.surface = colors.surface.toArgb()
        stopOverlay.textColor = colors.onSurface.toArgb()
        map.invalidate()
    }
    Column(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(16.dp))) {
        AndroidView(factory = { map }, modifier = Modifier.fillMaxSize())
        MapButtons(Modifier.align(Alignment.TopStart)) {
            IconButton(onClick = {
                map.controller.animateTo(GeoPoint(SchoolTransit.LATITUDE, SchoolTransit.LONGITUDE))
            }) { Icon(Icons.Filled.School, "Szkoła") }
        }
        MapButtons(Modifier.align(Alignment.TopEnd)) {
            Column {
                IconButton(onClick = { map.controller.zoomIn() }) { Icon(Icons.Filled.Add, "Przybliż mapę") }
                HorizontalDivider(Modifier.width(48.dp))
                IconButton(onClick = { map.controller.zoomOut() }) { Icon(Icons.Filled.Remove, "Oddal mapę") }
            }
        }
        Surface(Modifier.align(Alignment.BottomStart).padding(4.dp).clickable { SafeUrls.open(context, "https://www.openstreetmap.org/copyright") }, color = MaterialTheme.colorScheme.surface.copy(alpha = 0.95f)) {
            Text("© OpenStreetMap contributors", style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(4.dp))
        }
        }
    }
    // A separate sheet window is not constrained by the remaining map height.
    // Title scrolls if necessary; Close and Choose always keep their own touch space.
    selected?.let { stop ->
        ElektronSheet(onDismissRequest = { if (!latestSaving) selected = null },
            sheetState = rememberExpandedSheetState()) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 16.dp)) {
                Row(verticalAlignment = Alignment.Top) {
                    Column(Modifier.weight(1f).heightIn(max = titleMaxHeight).verticalScroll(rememberScrollState())) {
                        Text(stop.name, style = MaterialTheme.typography.titleLarge)
                    }
                    IconButton(onClick = { selected = null }, enabled = !saving) {
                        Icon(Icons.Filled.Close, "Anuluj wybór przystanku")
                    }
                }
                ElektronButton(onClick = { latestSelect(stop) }, enabled = !saving,
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
                    Text("Wybierz ten przystanek")
                }
            }
        }
    }
}

/** Przyciski nad mapą. Mapa jest zwykłym widokiem Androida, więc w motywie "Szkło" szyba jest nad nią bez rozmycia. */
@Composable
internal fun MapButtons(modifier: Modifier, content: @Composable () -> Unit) {
    val glass = LocalGlass.current
    Surface(modifier.padding(8.dp), shape = if (glass == null) RoundedCornerShape(12.dp) else RoundedCornerShape(24.dp),
        color = glass?.window?.tint?.copy(alpha = 0.94f) ?: MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface, border = glass?.cardBorder, shadowElevation = 2.dp, content = content)
}

/** Mapa OpenStreetMap z pamięcią podręczną kafelków (wybór przystanku i pozycja pojazdu). */
internal fun createOsmMap(context: Context, center: GeoPoint, zoom: Double = 14.0): MapView {
    Configuration.getInstance().apply {
        userAgentValue = "eLektron/${BuildConfig.VERSION_NAME} (+https://github.com/stasolejnik/elektron)"
        osmdroidBasePath = File(context.cacheDir, "transit_map")
        osmdroidTileCache = File(osmdroidBasePath, "tiles").apply { mkdirs() }
        tileFileSystemCacheMaxBytes = 30L * 1024 * 1024
        tileFileSystemCacheTrimBytes = 25L * 1024 * 1024
        expirationExtendedDuration = TimeUnit.DAYS.toMillis(7)
        tileDownloadThreads = 2
    }
    return MapView(context).apply {
        setTileSource(XYTileSource("OpenStreetMap", 0, 19, 256, ".png",
            arrayOf("https://tile.openstreetmap.org/"), "© OpenStreetMap contributors"))
        setDestroyMode(false) // Compose owns cleanup; avoid a second detach from the window.
        setMultiTouchControls(true)
        zoomController.setVisibility(CustomZoomButtonsController.Visibility.NEVER)
        minZoomLevel = 10.0; maxZoomLevel = 18.0
        controller.setZoom(zoom)
        controller.setCenter(center)
    }
}

/** Wznawianie i wstrzymywanie mapy razem z ekranem (bez pobierania kafelków w tle). */
@Composable
internal fun BindMapLifecycle(map: MapView) {
    val owner = LocalLifecycleOwner.current
    DisposableEffect(map, owner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) { map.setUseDataConnection(true); map.onResume(); map.invalidate() }
            if (event == Lifecycle.Event.ON_PAUSE) { map.setUseDataConnection(false); map.onPause() }
        }
        owner.lifecycle.addObserver(observer)
        if (owner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) map.onResume()
        onDispose { owner.lifecycle.removeObserver(observer); map.setUseDataConnection(false); map.onPause(); map.onDetach() }
    }
}
