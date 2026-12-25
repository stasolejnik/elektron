package pl.zse.bydgoszcz.elektron.presentation.common

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.DirectionsTransit
import androidx.compose.material.icons.filled.EventBusy
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Campaign
import androidx.compose.material.icons.outlined.DirectionsTransit
import androidx.compose.material.icons.outlined.EventBusy
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBarDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.isSpecified
import androidx.compose.ui.unit.toSize
import androidx.compose.ui.zIndex
import kotlinx.coroutines.delay
import pl.zse.bydgoszcz.elektron.domain.model.MoreMenu
import pl.zse.bydgoszcz.elektron.domain.model.NavigationOrder
import pl.zse.bydgoszcz.elektron.presentation.navigation.ElektronRoutes
import kotlin.math.roundToInt
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.TextUnit
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.rememberScrollState
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.material3.NavigationRailDefaults
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.ui.graphics.Color
import pl.zse.bydgoszcz.elektron.presentation.common.glass.GlassBackdrop
import pl.zse.bydgoszcz.elektron.presentation.common.glass.GlassBar
import pl.zse.bydgoszcz.elektron.presentation.common.glass.GlassOptics
import pl.zse.bydgoszcz.elektron.presentation.common.glass.GlassPill
import pl.zse.bydgoszcz.elektron.presentation.common.glass.glass
import pl.zse.bydgoszcz.elektron.presentation.common.glass.glassEdge
import pl.zse.bydgoszcz.elektron.presentation.common.glass.glassShadow
import pl.zse.bydgoszcz.elektron.presentation.common.theme.LocalGlass
import pl.zse.bydgoszcz.elektron.presentation.common.glass.GlassBarSize
import pl.zse.bydgoszcz.elektron.presentation.common.glass.labelStyle
import pl.zse.bydgoszcz.elektron.presentation.common.glass.glassBarSide
import androidx.compose.foundation.layout.statusBars
import pl.zse.bydgoszcz.elektron.presentation.common.theme.Pane
import androidx.compose.runtime.SideEffect
import androidx.compose.foundation.ScrollState
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush

data class BottomDestination(
    val route: String,
    val label: String,
    val icon: ImageVector,
    val selectedIcon: ImageVector
)

val bottomDestinations = listOf(
    BottomDestination(ElektronRoutes.DASHBOARD, "Strona główna", Icons.Outlined.Home, Icons.Filled.Home),
    BottomDestination(ElektronRoutes.TIMETABLE, "Plan", Icons.Outlined.CalendarMonth, Icons.Filled.CalendarMonth),
    BottomDestination(ElektronRoutes.SUBSTITUTIONS, "Zastępstwa", Icons.Outlined.EventBusy, Icons.Filled.EventBusy),
    BottomDestination(ElektronRoutes.ANNOUNCEMENTS, "Ogłoszenia", Icons.Outlined.Campaign, Icons.Filled.Campaign),
    BottomDestination(ElektronRoutes.SETTINGS, "Ustawienia", Icons.Outlined.Settings, Icons.Filled.Settings)
)

private val transitDestination = BottomDestination(ElektronRoutes.TRANSIT, "Przejazdy", Icons.Outlined.DirectionsTransit, Icons.Filled.DirectionsTransit)
private val moreDestination = BottomDestination(MoreMenu.ROUTE, "Więcej", Icons.Outlined.MoreHoriz, Icons.Filled.MoreHoriz)

/** Przycisk albo zakładka po nazwie trasy (także "Więcej"); null - nieznana. */
fun bottomDestination(route: String): BottomDestination? = when (route) {
    ElektronRoutes.TRANSIT -> transitDestination
    MoreMenu.ROUTE -> moreDestination
    else -> bottomDestinations.firstOrNull { it.route == route }
}

fun bottomDestinationsForTransit(enabled: Boolean, order: List<String> = emptyList()): List<BottomDestination> {
    val all = bottomDestinations.toMutableList().apply { if (enabled) add(3, transitDestination) }.associateBy { it.route }
    return NavigationOrder.normalize(order).mapNotNull(all::get)
}

fun visibleBottomDestinations(hidden: Set<String>, showTransit: Boolean, order: List<String> = emptyList()): List<BottomDestination> =
    bottomDestinationsForTransit(showTransit, order).filter { it.route == ElektronRoutes.SETTINGS || it.route !in hidden }

/** Skąd przeciągana jest ikona: z dolnego pasku albo z panelu "Więcej". */
enum class DockSource { BAR, PANEL }

/**
 * Wspólny stan dolnego pasku i panelu "Więcej" - ikona przechodzi między nimi w jednym geście, jak
 * między ekranem głównym a folderem na Androidzie. Pozycje w pikselach okna (pasek, panel i warstwa
 * z przeciąganą ikoną leżą w różnych miejscach drzewa). Podgląd ([bar], [panel]) zmienia się w trakcie
 * przeciągania; zapis dopiero po puszczeniu ([finish]).
 */
@Stable
class DockState(initialBar: List<String>, initialPanel: List<String>) {
    /** Zapisany układ (z ustawień). */
    var savedBar by mutableStateOf(initialBar); private set
    var savedPanel by mutableStateOf(initialPanel); private set
    var bar by mutableStateOf(initialBar)
    var panel by mutableStateOf(initialPanel)
    var open by mutableStateOf(false)
    var dragged by mutableStateOf<String?>(null); private set
    var source by mutableStateOf(DockSource.BAR); private set
    /** Palec w pikselach okna. */
    var finger by mutableStateOf(Offset.Zero); private set
    /** Palec nad środkiem przycisku "Więcej" - puszczenie wkłada ikonę do panelu. */
    var hoverMore by mutableStateOf(false); private set
    /** Palec nad paskiem (ikona trzyma się wtedy linii pasku, jak dawniej). */
    var overBar by mutableStateOf(true); private set
    var pending by mutableStateOf(false)
    var barRect by mutableStateOf(Rect.Zero)
    var panelGridRect by mutableStateOf(Rect.Zero)
    var panelRect by mutableStateOf(Rect.Zero)
    /** Wymiary szklanego paska (motyw "Szkło"). */
    internal var glassBar by mutableStateOf<GlassBarSize?>(null)
    var columns = 4
    var rtl = false
    var slackPx = 0f

    val dragging: Boolean get() = dragged != null

    fun sync(newBar: List<String>, newPanel: List<String>) {
        savedBar = newBar; savedPanel = newPanel
        if (!dragging && !pending) { bar = newBar; panel = newPanel }
        if (MoreMenu.ROUTE !in newBar) open = false
    }

    /** Środek przycisku "Więcej" jako część szerokości pasku (nad nim stoi panel). */
    fun moreCenter(): Float {
        val index = bar.indexOf(MoreMenu.ROUTE)
        return if (index < 0) 0.5f else NavigationOrder.slotLeft(index, 1f, bar.size, rtl) + 0.5f / bar.size
    }

    /** Środek zakładki [route] na pasku; z panelu - środek "Więcej"; null - nie ma jej w żadnym z nich. */
    fun centerOf(route: String?): Float? {
        val index = bar.indexOf(if (route in panel) MoreMenu.ROUTE else route)
        return if (index < 0) null else NavigationOrder.slotLeft(index, 1f, bar.size, rtl) + 0.5f / bar.size
    }

    /** Czy [route] może trafić do panelu: nie "Więcej" i na pasku zostaje choć jedna zakładka. */
    fun canFold(route: String): Boolean =
        MoreMenu.ROUTE in bar && route != MoreMenu.ROUTE && bar.count { it != MoreMenu.ROUTE && it != route } >= 1

    fun start(route: String, from: DockSource, at: Offset) {
        if (pending) return
        dragged = route; source = from; finger = at; hoverMore = false; overBar = from == DockSource.BAR
    }

    fun move(to: Offset) {
        val route = dragged ?: return
        finger = to
        val inPanel = open && canFold(route) && panelRect.inflate(slackPx).contains(to)
        val inBar = !inPanel && to.y >= barRect.top - slackPx
        overBar = inBar
        when {
            inPanel -> {
                hoverMore = false
                bar = bar - route
                val rest = panel - route
                panel = rest.toMutableList().apply { add(panelIndex(to, rest.size), route) }
            }
            inBar -> {
                // Panel zostaje otwarty do puszczenia (zamknięty w trakcie zabrałby gest) - zamyka się po upuszczeniu na pasek.
                if (route in panel) panel = panel - route
                val withRoute = if (route in bar) bar else bar.toMutableList().apply {
                    add(NavigationOrder.targetIndex(to.x - barRect.left, barRect.width, size + 1, rtl), route)
                }
                val moreIndex = withRoute.indexOf(MoreMenu.ROUTE)
                val slot = NavigationOrder.targetIndex(to.x - barRect.left, barRect.width, withRoute.size, rtl)
                val slotLeft = barRect.left + NavigationOrder.slotLeft(slot, barRect.width, withRoute.size, rtl)
                val slotWidth = barRect.width / withRoute.size
                if (slot == moreIndex && route != MoreMenu.ROUTE) {
                    // Nad "Więcej": środek (połowa szerokości) - do panelu; zamiana miejsc dopiero za środkiem, w dalszej
                    // ćwiartce przycisku (dawniej sam brzeg przesuwał "Więcej", zanim palec doszedł do środka).
                    val fromLeft = NavigationOrder.slotLeft(withRoute.indexOf(route), barRect.width, withRoute.size, rtl) < slotLeft - barRect.left
                    val within = (to.x - slotLeft) / slotWidth
                    hoverMore = canFold(route) && within in 0.25f..0.75f
                    val pastMore = if (fromLeft) within > 0.8f else within < 0.2f
                    bar = if (pastMore && !hoverMore) NavigationOrder.move(withRoute, route, slot) else withRoute
                } else {
                    hoverMore = false
                    bar = NavigationOrder.move(withRoute, route, slot)
                }
            }
            else -> hoverMore = false
        }
    }

    /** Komórka panelu pod palcem (wstawienie do listy [count] pozostałych ikon). */
    private fun panelIndex(at: Offset, count: Int): Int {
        if (panelGridRect.width <= 0f) return count
        return gridIndex(at.x - panelGridRect.left, at.y - panelGridRect.top, count + 1, panelGridRect.width).coerceIn(0, count)
    }
    var cellHeightPx = 0f

    /** Rzędy panelu są wyśrodkowane: niepełny rząd (np. 3 ikony) zaczyna się od takiego przesunięcia. */
    fun rowOffset(row: Int, count: Int, width: Float): Float {
        val inRow = (count - row * columns).coerceIn(0, columns)
        return (columns - inRow) * (width / columns) / 2
    }

    /** Lewa krawędź komórki [index] przy [count] ikonach w panelu szerokości [width]. */
    fun cellLeft(index: Int, count: Int, width: Float): Float {
        val row = index / columns
        val column = index % columns
        val inRow = (count - row * columns).coerceIn(1, columns)
        val visual = if (rtl) inRow - 1 - column else column
        return rowOffset(row, count, width) + visual * (width / columns)
    }

    /** Ikona (indeks) pod punktem panelu przy [count] ikonach - z wyśrodkowaniem rzędów. */
    fun gridIndex(x: Float, y: Float, count: Int, width: Float): Int {
        val cellWidth = width / columns
        val cellHeight = cellHeightPx.takeIf { it > 0f } ?: cellWidth
        val rows = ((count + columns - 1) / columns).coerceAtLeast(1)
        val row = (y / cellHeight).toInt().coerceIn(0, rows - 1)
        val inRow = (count - row * columns).coerceIn(1, columns)
        val visual = ((x - rowOffset(row, count, width)) / cellWidth).toInt().coerceIn(0, inRow - 1)
        val column = if (rtl) inRow - 1 - visual else visual
        return row * columns + column
    }

    /** Puszczenie: nowy układ do zapisu (null - bez zmian albo upuszczone poza paskiem i panelem). */
    fun finish(): Pair<List<String>, List<String>>? {
        val route = dragged ?: return null
        if (hoverMore) { bar = bar - route; panel = (panel - route) + route }
        val placed = route in bar || route in panel
        // Jak folder na Androidzie: ikona wyciągnięta z panelu na pasek zamyka panel.
        if (source == DockSource.PANEL && route in bar) open = false
        dragged = null; hoverMore = false; overBar = true
        if (!placed || (bar == savedBar && panel == savedPanel)) { bar = savedBar; panel = savedPanel; return null }
        return bar to panel
    }

    fun cancel() { dragged = null; hoverMore = false; overBar = true; bar = savedBar; panel = savedPanel }
}

/** Wysokość pasku: ikona, odstępy i jedna linia podpisu (rośnie z czcionką systemową). */
@Composable
private fun barHeight(): Dp = (68 + 16 * LocalDensity.current.fontScale).dp

/** Jedna wielkość podpisów dla [captions] w komórce [cellWidth]: najdłuższy mieści się w jednej linii. */
@Composable
private fun rememberLabelStyle(captions: List<String>, cellWidth: Dp): TextStyle {
    val density = LocalDensity.current
    val base = MaterialTheme.typography.labelSmall
    val measurer = rememberTextMeasurer()
    val widthPx = with(density) { (cellWidth - 8.dp).toPx() }
    return remember(captions, widthPx, base, density) {
        val widest = captions.maxOfOrNull { measurer.measure(it, base, maxLines = 1, softWrap = false).size.width } ?: 0
        // Najwyżej do 50%, a przy literach powiększonych w telefonie do ok. 80% zwykłej wielkości - sześć zakładek mieści
        // się wtedy bez ucinania ("Zastęp…"). 3% zapasu - pomiar "na styk" kończył się wielokropkiem.
        val smallest = minOf(0.5f, 0.8f / density.fontScale)
        val scale = if (widest <= 0 || widest <= widthPx * 0.97f) 1f else (widthPx * 0.97f / widest).coerceAtLeast(smallest)
        fun TextUnit.scaled() = if (isSpecified) this * scale else this
        if (scale == 1f) base else base.copy(fontSize = base.fontSize.scaled(), letterSpacing = base.letterSpacing.scaled())
    }
}

private fun caption(route: String, label: String) = if (route == ElektronRoutes.DASHBOARD) "Start" else label

/** Ikona w kółku z podpisem - ta sama na pasku, w panelu i w przeciąganiu. */
@Composable
private fun DockIcon(dest: BottomDestination, selected: Boolean, lifted: Boolean, highlighted: Boolean, width: Dp,
    labelStyle: TextStyle, interaction: MutableInteractionSource?, modifier: Modifier = Modifier, dropping: Boolean = false) {
    val colors = MaterialTheme.colorScheme
    val glass = LocalGlass.current
    val color = when {
        glass != null -> if (selected) glass.selected else colors.onSurface
        selected -> colors.primary
        else -> colors.onSurfaceVariant
    }
    // Nad "Więcej" przeciągana ikona maleje i chowa podpis, a "Więcej" rośnie pod nią - jak ikona nad folderem.
    val scale by animateFloatAsState(when { dropping -> 0.72f; lifted -> 1.12f; highlighted -> 1.22f; else -> 1f }, label = "dockLift")
    val labelAlpha by animateFloatAsState(if (dropping) 0f else 1f, label = "dockLabel")
    val labelHeight = (16 * LocalDensity.current.fontScale).dp
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier.size(minOf(48.dp, width)).graphicsLayer { scaleX = scale; scaleY = scale }
                .shadow(if (lifted) 4.dp else 0.dp, CircleShape)
                .clip(CircleShape)
                .background(when {
                    highlighted -> colors.primaryContainer
                    glass != null -> if (selected || lifted) glass.pill else glass.button
                    selected || lifted -> colors.secondaryContainer
                    else -> colors.surfaceContainer
                })
                .then(if (glass != null) Modifier.glassEdge(glass, CircleShape) else Modifier)
                .then(if (interaction != null) Modifier.indication(interaction, LocalIndication.current) else Modifier),
            contentAlignment = Alignment.Center
        ) {
            Icon(if (selected || highlighted || glass != null) dest.selectedIcon else dest.icon, null,
                tint = if (highlighted) colors.onPrimaryContainer else color, modifier = Modifier.size(24.dp))
        }
        Spacer(Modifier.height(4.dp))
        Box(Modifier.width(width).height(labelHeight).padding(horizontal = 4.dp), contentAlignment = Alignment.TopCenter) {
            Text(caption(dest.route, dest.label), color = color, style = labelStyle,
                textAlign = TextAlign.Center, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.clearAndSetSemantics { }.graphicsLayer { alpha = labelAlpha })
        }
    }
}

/** Zakładka w szklanym pasku: pełna ikona i podpis razem w kapsułce zaznaczenia, bez kółka pod ikoną. */
@Composable
private fun GlassDockIcon(dest: BottomDestination, selected: Boolean, highlighted: Boolean, size: GlassBarSize,
    interaction: MutableInteractionSource, modifier: Modifier = Modifier, dropping: Boolean = false) {
    val glass = LocalGlass.current ?: return
    val pressed by interaction.collectIsPressedAsState()
    val color by animateColorAsState(if (selected) glass.selected else MaterialTheme.colorScheme.onSurface, tween(220), label = "tabColor")
    val scale by animateFloatAsState(when { dropping -> 0.72f; highlighted -> 1.16f; pressed -> 0.9f; else -> 1f },
        spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessMediumLow), label = "tabPress")
    val labelAlpha by animateFloatAsState(if (dropping) 0f else 1f, label = "tabLabel")
    Column(Modifier.fillMaxHeight().graphicsLayer { scaleX = scale; scaleY = scale },
        verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(dest.selectedIcon, null, tint = color, modifier = modifier.size(size.icon))
        // Stała wysokość wiersza: podpis zakończony wielokropkiem (bardzo dużo zakładek) nie podnosi swojej ikony.
        Text(caption(dest.route, dest.label), color = color, style = size.labelStyle(), textAlign = TextAlign.Center,
            maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.width(size.slot).height(size.line).clearAndSetSemantics { }.graphicsLayer { alpha = labelAlpha })
    }
}

/** "1 zakładka", "3 zakładki", "5 zakładek". */
private fun tabs(count: Int): String = "$count " + when {
    count == 1 -> "zakładka"
    count % 10 in 2..4 && count % 100 !in 12..14 -> "zakładki"
    else -> "zakładek"
}

/**
 * Dolny pasek. Przytrzymanie ikony i przeciągnięcie zmienia kolejność; z włączonym "Więcej" ikonę można też
 * upuścić na środek "Więcej" (albo w otwarty panel), a ikonę z panelu - na pasek. [onCommit] dostaje nowy
 * pasek i panel; wywołuje done(sukces).
 */
@Composable
fun ElektronBottomBar(
    currentRoute: String?,
    onNavigate: (String) -> Unit,
    dock: DockState,
    onCommit: (List<String>, List<String>, (Boolean) -> Unit) -> Unit,
    /** Motyw "Szkło": treść widoczna przez pasek (null - bez rozmycia). */
    backdrop: GlassBackdrop? = null,
    /** Motyw "Szkło": środek kapsułki zaznaczenia (część szerokości), gdy strony są przesuwane palcem. */
    follow: () -> Float? = { null }
) {
    if (dock.bar.isEmpty()) return
    val glass = LocalGlass.current
    if (glass == null) Column {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
            DockSlots(currentRoute, onNavigate, dock, onCommit,
                Modifier.fillMaxWidth().windowInsetsPadding(NavigationBarDefaults.windowInsets).height(barHeight()), padding = 8.dp) {
                DockIcon(it.dest, it.selected, lifted = false, highlighted = it.highlighted, width = it.width,
                    labelStyle = it.labelStyle, interaction = it.interaction, modifier = Modifier.tourTarget("nav:${it.dest.route}"))
            }
        }
    } else {
        val shade = animateFloatAsState(if (dock.open) MORE_SCRIM_GLASS else 0f, tween(280), label = "barShade")
        val captions = dock.bar.mapNotNull { r -> bottomDestination(r)?.let { caption(r, it.label) } }
        GlassBar(glass, backdrop, captions, dim = { shade.value }) { size ->
            SideEffect { dock.glassBar = size }
            GlassPill(glass, dock.bar.size, wider = size.wider) {
                if (dock.open) dock.moreCenter() else follow() ?: dock.centerOf(currentRoute)
            }
            DockSlots(currentRoute, onNavigate, dock, onCommit, Modifier.fillMaxSize(), padding = 0.dp) {
                GlassDockIcon(it.dest, selected = it.current, highlighted = it.highlighted, size = size,
                    interaction = it.interaction, modifier = Modifier.tourTarget("nav:${it.dest.route}"))
            }
        }
    }
}

/** Zakładka na pasku do narysowania. [current] - jedyna podświetlona w szklanym pasku ("Więcej", gdy panel jest otwarty). */
private class DockSlot(val dest: BottomDestination, val selected: Boolean, val current: Boolean, val highlighted: Boolean,
    val width: Dp, val labelStyle: TextStyle, val interaction: MutableInteractionSource)

/** Zakładki paska: dotknięcie, przytrzymanie i przeciąganie oraz opisy dla TalkBack - te same w obu wyglądach. */
@Composable
private fun DockSlots(
    currentRoute: String?, onNavigate: (String) -> Unit, dock: DockState,
    onCommit: (List<String>, List<String>, (Boolean) -> Unit) -> Unit, modifier: Modifier, padding: Dp,
    icon: @Composable (DockSlot) -> Unit
) {
    val routes = dock.bar
    val density = LocalDensity.current
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    dock.rtl = rtl
    dock.slackPx = with(density) { 24.dp.toPx() }
    val latestCommit by rememberUpdatedState(onCommit)
    val commit: (List<String>, List<String>) -> Unit = { bar, panel ->
        dock.bar = bar; dock.panel = panel; dock.pending = true
        latestCommit(bar, panel) { success ->
            dock.pending = false
            if (!success) { dock.bar = dock.savedBar; dock.panel = dock.savedPanel }
        }
    }
    val latestCommitLocal by rememberUpdatedState(commit)
    var origin by remember { mutableStateOf(Offset.Zero) }
    // Ten sam "Więcej" przytrzymany na środku przez chwilę otwiera panel, jak folder.
    LaunchedEffect(dock.hoverMore) { if (dock.hoverMore) { delay(450); if (dock.hoverMore && dock.dragging) dock.open = true } }
    BoxWithConstraints(modifier.onGloballyPositioned { origin = it.positionInWindow(); dock.barRect = it.boundsInWindow() }) {
        val widthPx = constraints.maxWidth.toFloat()
        val count = routes.size
        val slotWidth = maxWidth / count
        val labelStyle = rememberLabelStyle(routes.mapNotNull { r -> bottomDestination(r)?.let { caption(r, it.label) } }, slotWidth)
        val panelRoutes = dock.panel
        // Klucz bez listy ikon i szerokości: zmieniają się w trakcie przeciągania (ikona do panelu, szklany pasek dopasowuje
        // się do liczby zakładek), a nowy klucz przerwałby gest.
        Box(Modifier.fillMaxSize().pointerInput(rtl) {
            detectDragGesturesAfterLongPress(
                onDragStart = { point ->
                    if (!dock.pending && dock.bar.size > 1) {
                        val index = NavigationOrder.targetIndex(point.x, size.width.toFloat(), dock.bar.size, rtl)
                        dock.bar.getOrNull(index)?.let { dock.start(it, DockSource.BAR, origin + point) }
                    }
                },
                onDrag = { change, amount ->
                    if (dock.dragging) { change.consume(); dock.move(dock.finger + amount) }
                },
                onDragEnd = { dock.finish()?.let { (bar, panel) -> latestCommitLocal(bar, panel) } },
                onDragCancel = { dock.cancel() }
            )
        }) {
            routes.forEachIndexed { index, route ->
                val dest = bottomDestination(route) ?: return@forEachIndexed
                key(route) {
                    val isDragged = dock.dragged == route
                    val targetX = NavigationOrder.slotLeft(index, widthPx, count, rtl)
                    val animatedX by animateFloatAsState(targetX,
                        animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium), label = "tabPosition")
                    val interaction = remember { MutableInteractionSource() }
                    val isMore = route == MoreMenu.ROUTE
                    val selected = if (isMore) dock.open || (currentRoute != null && currentRoute in panelRoutes) else currentRoute == route
                    Box(
                        Modifier.align(AbsoluteAlignment.TopLeft).width(slotWidth).fillMaxHeight()
                            .graphicsLayer { translationX = animatedX; alpha = if (isDragged) 0f else 1f }
                            .clickable(interactionSource = interaction, indication = null,
                                enabled = !dock.dragging && !dock.pending, role = Role.Tab) {
                                if (isMore) dock.open = !dock.open else { dock.open = false; onNavigate(route) }
                            }
                            .semantics(mergeDescendants = true) {
                                this.selected = selected
                                contentDescription = if (isMore) "Więcej, ${tabs(panelRoutes.size)}" else dest.label
                                if (isMore) stateDescription = if (dock.open) "Rozwinięte" else "Zwinięte"
                                else stateDescription = "Pozycja ${index + 1} z $count"
                                customActions = buildList {
                                    if (!dock.pending && index > 0) add(CustomAccessibilityAction("Przesuń wcześniej") {
                                        latestCommitLocal(NavigationOrder.move(dock.bar, route, index - 1), dock.panel); true
                                    })
                                    if (!dock.pending && index < dock.bar.lastIndex) add(CustomAccessibilityAction("Przesuń później") {
                                        latestCommitLocal(NavigationOrder.move(dock.bar, route, index + 1), dock.panel); true
                                    })
                                    if (!dock.pending && dock.canFold(route)) add(CustomAccessibilityAction("Przenieś do Więcej") {
                                        latestCommitLocal(dock.bar - route, dock.panel + route); true
                                    })
                                }
                            }.padding(vertical = padding),
                        contentAlignment = Alignment.TopCenter
                    ) {
                        val current = if (isMore) selected else selected && !dock.open
                        icon(DockSlot(dest, selected, current, highlighted = isMore && dock.hoverMore, slotWidth, labelStyle, interaction))
                    }
                }
            }
        }
    }
}

/**
 * Panel "Więcej" nad dolnym paskiem: siatka ikon jak folder na Androidzie. Dotknięcie otwiera zakładkę,
 * przytrzymanie i przeciągnięcie zmienia kolejność albo przenosi ikonę na pasek. Rysowany w obszarze treści
 * (dolna krawędź nad paskiem), z przyciemnieniem, które zamyka panel po dotknięciu. Bez podpowiedzi panel jest tak
 * szeroki, jak wymaga liczba ikon, i stoi nad przyciskiem "Więcej"; z podpowiedzią zajmuje całą szerokość.
 */
@Composable
fun BoxScope.MorePanel(currentRoute: String?, dock: DockState, onNavigate: (String) -> Unit,
    onCommit: (List<String>, List<String>, (Boolean) -> Unit) -> Unit,
    /** Motyw "Szkło": treść widoczna przez panel i miejsce pływającego paska pod panelem. */
    backdrop: GlassBackdrop? = null, bottomInset: Dp = 0.dp,
    /** Pasek stanu nad treścią - przyciemniony razem z nią (dawniej zostawał nad nią jasny pasek). */
    topInset: Dp = 0.dp) {
    val glass = LocalGlass.current
    val visible = dock.open && MoreMenu.ROUTE in dock.bar
    val scrimAlpha by animateFloatAsState(if (visible) { if (glass != null) MORE_SCRIM_GLASS else 0.32f } else 0f, tween(280), label = "moreScrim")
    val scrim = MaterialTheme.colorScheme.scrim
    if (scrimAlpha > 0f) Box(Modifier.matchParentSize()
        .drawBehind { drawRect(scrim, Offset(0f, -topInset.toPx()), Size(size.width, size.height + topInset.toPx()), scrimAlpha) }
        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null,
            onClickLabel = "Zwiń Więcej") { if (!dock.dragging) dock.open = false }
        // Nazwa dla TalkBack - dawniej przycisk bez nazwy (sam opis akcji).
        .semantics { contentDescription = "Zamknij panel Więcej" })
    val density = LocalDensity.current
    val latestCommit by rememberUpdatedState(onCommit)
    val commit: (List<String>, List<String>) -> Unit = { bar, panel ->
        dock.bar = bar; dock.panel = panel; dock.pending = true
        latestCommit(bar, panel) { success ->
            dock.pending = false
            if (!success) { dock.bar = dock.savedBar; dock.panel = dock.savedPanel }
        }
    }
    val latestCommitLocal by rememberUpdatedState(commit)
    val cellHeight = barHeight()
    val items = dock.panel
    val hintText = hint(if (items.isEmpty()) "Przytrzymaj ikonę na pasku i upuść ją na „Więcej”, aby ją tu przenieść."
        else "Przytrzymaj ikonę, aby zmienić kolejność albo przenieść ją na pasek.")
    val wanted = PanelPlace(
        cells = when {
            hintText != null -> dock.columns
            items.isEmpty() -> EMPTY_PANEL_CELLS
            else -> minOf(items.size, dock.columns)
        },
        center = dock.moreCenter()
    )
    // W trakcie przeciągania panel może tylko urosnąć - zwężony albo przesunięty uciekałby spod palca.
    val held = remember { arrayOf(wanted) }
    held[0] = if (dock.dragging) held[0].copy(cells = maxOf(held[0].cells, wanted.cells)) else wanted
    val place = held[0]
    AnimatedVisibility(visible, modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = bottomInset)
        // W motywie "Szkło" treść sięga górnej krawędzi ekranu; wysoki panel (duże litery) kończy się pod paskiem stanu.
        .then(if (glass == null) Modifier else Modifier.windowInsetsPadding(WindowInsets.statusBars)),
        // Płynne rozwinięcie od przycisku "Więcej": wysokość, lekkie powiększenie i przenikanie w jednym tempie.
        enter = expandVertically(tween(340, easing = FastOutSlowInEasing), expandFrom = Alignment.Bottom) +
            scaleIn(tween(340, easing = FastOutSlowInEasing), initialScale = 0.92f,
                transformOrigin = TransformOrigin(place.center, 1f)) + fadeIn(tween(260)),
        exit = shrinkVertically(tween(260, easing = FastOutSlowInEasing), shrinkTowards = Alignment.Bottom) +
            scaleOut(tween(260), targetScale = 0.94f, transformOrigin = TransformOrigin(place.center, 1f)) +
            fadeOut(tween(200))) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            // W motywie "Szkło" panel ma boki równo z pływającym paskiem.
            val margin = if (glass == null) 12.dp else glassBarSide(maxWidth)
            val inset = 8.dp
            // Siatka zawsze ma pełną szerokość (stałe komórki); węższy panel pokazuje jej środek.
            val gridWidth = maxWidth - (margin + inset) * 2
            val cellWidth = gridWidth / dock.columns
            val panelSpring = spring<Float>(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium)
            val panelWidth = animateFloatAsState(with(density) { (cellWidth * place.cells + inset * 2).toPx() }, panelSpring, label = "panelWidth")
            // Środek "Więcej" na szklanym pasku, który bywa węższy niż ekran.
            val bar = dock.glassBar
            val panelCenter = animateFloatAsState(if (glass == null || bar == null) place.center
                else 0.5f + (bar.slot * bar.count) / maxWidth * (place.center - 0.5f), panelSpring, label = "panelCenter")
            Surface(Modifier.padding(vertical = 8.dp)
                // Animowane wartości odczytane dopiero przy układaniu - bez ponownego składania panelu w każdej klatce.
                .layout { measurable, constraints ->
                    val side = margin.roundToPx()
                    val width = panelWidth.value.roundToInt().coerceIn(0, constraints.maxWidth - 2 * side)
                    val panel = measurable.measure(constraints.copy(minWidth = width, maxWidth = width))
                    val left = (panelCenter.value * constraints.maxWidth - width / 2f).roundToInt()
                        .coerceIn(side, constraints.maxWidth - side - width)
                    layout(constraints.maxWidth, panel.height) { panel.place(left, 0) }
                }
                .onGloballyPositioned { dock.panelRect = it.boundsInWindow() }.tourTarget("more:panel")
                .then(if (glass == null) Modifier else Modifier.glassShadow(glass, GLASS_PANEL)
                    .glass(glass, backdrop, GLASS_PANEL, optics = GlassOptics.PANEL, dim = { scrimAlpha })),
                shape = if (glass == null) RoundedCornerShape(28.dp) else GLASS_PANEL,
                color = if (glass == null) MaterialTheme.colorScheme.surfaceContainerHigh else Color.Transparent,
                contentColor = MaterialTheme.colorScheme.onSurface,
                tonalElevation = if (glass == null) 3.dp else 0.dp, shadowElevation = if (glass == null) 6.dp else 0.dp) {
                // Przez szkło prześwituje dowolna treść - podpowiedź jest na nim mocniejsza niż zwykły szary tekst.
                val quiet = if (glass == null) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.86f)
                // Bez nagłówka "Więcej" - panel wyjaśnia sam przycisk pod nim.
                Column(Modifier.padding(horizontal = inset, vertical = 12.dp)) {
                    val rows = ((items.size + dock.columns - 1) / dock.columns).coerceAtLeast(1)
                    Box(Modifier.fillMaxWidth().height(cellHeight * rows), contentAlignment = Alignment.Center) {
                        val widthPx = with(density) { gridWidth.toPx() }
                        val cellHeightPx = with(density) { cellHeight.toPx() }
                        dock.cellHeightPx = cellHeightPx
                        var origin by remember { mutableStateOf(Offset.Zero) }
                        val labelStyle = rememberLabelStyle(items.mapNotNull { r -> bottomDestination(r)?.let { caption(r, it.label) } }, cellWidth)
                        if (items.isEmpty()) Text(hintText ?: "Brak ikon w „Więcej”.",
                            style = MaterialTheme.typography.bodySmall, color = quiet,
                            textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 16.dp))
                        Box(Modifier.wrapContentWidth(unbounded = true).width(gridWidth).fillMaxHeight()
                            // Cała siatka, także część schowana poza krawędzią węższego panelu (boundsInWindow by ją przycięło).
                            .onGloballyPositioned { origin = it.positionInWindow(); dock.panelGridRect = Rect(origin, it.size.toSize()) }
                            .pointerInput(widthPx, cellHeightPx, dock.rtl) {
                                detectDragGesturesAfterLongPress(
                                    onDragStart = { point ->
                                        if (!dock.pending && dock.panel.isNotEmpty()) {
                                            val index = dock.gridIndex(point.x, point.y, dock.panel.size, widthPx)
                                            dock.panel.getOrNull(index)?.let { dock.start(it, DockSource.PANEL, origin + point) }
                                        }
                                    },
                                    onDrag = { change, amount -> if (dock.dragging) { change.consume(); dock.move(dock.finger + amount) } },
                                    onDragEnd = { dock.finish()?.let { (bar, panel) -> latestCommitLocal(bar, panel) } },
                                    onDragCancel = { dock.cancel() }
                                )
                            }) {
                            items.forEachIndexed { index, route ->
                                val dest = bottomDestination(route) ?: return@forEachIndexed
                                key(route) {
                                    // Rzędy wyśrodkowane (3 ikony na środku, nie przy lewej krawędzi).
                                    val x by animateFloatAsState(dock.cellLeft(index, items.size, widthPx),
                                        spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium), label = "panelX")
                                    val y by animateFloatAsState((index / dock.columns) * cellHeightPx,
                                        spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium), label = "panelY")
                                    val interaction = remember { MutableInteractionSource() }
                                    val selected = currentRoute == route
                                    Box(Modifier.align(AbsoluteAlignment.TopLeft).width(cellWidth).height(cellHeight)
                                        .graphicsLayer { translationX = x; translationY = y; alpha = if (dock.dragged == route) 0f else 1f }
                                        .clickable(interactionSource = interaction, indication = null, enabled = !dock.dragging && !dock.pending,
                                            role = Role.Tab) { dock.open = false; onNavigate(route) }
                                        .semantics(mergeDescendants = true) {
                                            this.selected = selected
                                            contentDescription = dest.label
                                            stateDescription = "W Więcej, pozycja ${index + 1} z ${items.size}"
                                            customActions = buildList {
                                                if (!dock.pending && index > 0) add(CustomAccessibilityAction("Przesuń wcześniej") {
                                                    latestCommitLocal(dock.bar, NavigationOrder.move(dock.panel, route, index - 1)); true
                                                })
                                                if (!dock.pending && index < dock.panel.lastIndex) add(CustomAccessibilityAction("Przesuń później") {
                                                    latestCommitLocal(dock.bar, NavigationOrder.move(dock.panel, route, index + 1)); true
                                                })
                                                if (!dock.pending) add(CustomAccessibilityAction("Przenieś na pasek") {
                                                    val more = dock.bar.indexOf(MoreMenu.ROUTE).coerceAtLeast(0)
                                                    latestCommitLocal(dock.bar.toMutableList().apply { add(more, route) }, dock.panel - route); true
                                                })
                                            }
                                        }.padding(vertical = 8.dp),
                                        contentAlignment = Alignment.TopCenter) {
                                        DockIcon(dest, selected, lifted = false, highlighted = false, width = cellWidth,
                                            labelStyle = labelStyle, interaction = interaction)
                                    }
                                }
                            }
                        }
                    }
                    if (hintText != null && items.isNotEmpty()) {
                        Text(hintText, style = MaterialTheme.typography.labelSmall, color = quiet,
                            textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 4.dp, start = 8.dp, end = 8.dp))
                    }
                }
            }
        }
    }
}

/** Szklany panel "Więcej" i lżejsze niż zwykle przyciemnienie ekranu pod nim - szkło samo odcina się od treści. */
private val GLASS_PANEL = RoundedCornerShape(32.dp)
private const val MORE_SCRIM_GLASS = 0.22f

/** Szerokość panelu "Więcej" w komórkach i jego środek jako część szerokości ekranu. */
private data class PanelPlace(val cells: Int, val center: Float)

/** Pusty panel: miejsce na napis "Brak ikon w „Więcej”.". */
private const val EMPTY_PANEL_CELLS = 3

/**
 * Przeciągana ikona ponad paskiem i panelem (rysowana raz, w jednej warstwie, więc płynnie przechodzi
 * między nimi). Nad paskiem trzyma się jego linii, jak dawniej; poza nim podąża za palcem.
 */
@Composable
fun BoxScope.DockDragLayer(dock: DockState, currentRoute: String?, backdrop: GlassBackdrop? = null) {
    val route = dock.dragged ?: return
    val dest = bottomDestination(route) ?: return
    var origin by remember { mutableStateOf(Offset.Zero) }
    val density = LocalDensity.current
    val slotWidth = with(density) {
        if (dock.barRect.width > 0f && dock.bar.isNotEmpty()) (dock.barRect.width / dock.bar.size.coerceAtLeast(1)).toDp() else 72.dp
    }
    val widthPx = with(density) { slotWidth.toPx() }
    val labelStyle = rememberLabelStyle(listOf(caption(route, dest.label)), slotWidth)
    val glass = LocalGlass.current
    val bar = dock.glassBar?.takeIf { glass != null }
    val lockedY = dock.barRect.top + if (glass != null) 0f else with(density) { 8.dp.toPx() }
    val fingerTop = dock.finger.y - if (glass != null) dock.barRect.height / 2 else with(density) { 32.dp.toPx() }
    val y by animateFloatAsState(if (dock.overBar) lockedY else fingerTop,
        spring(stiffness = Spring.StiffnessHigh), label = "dragY")
    Box(Modifier.matchParentSize().onGloballyPositioned { origin = it.positionInWindow() }) {
        Box(Modifier.zIndex(10f).offset { IntOffset((dock.finger.x - widthPx / 2 - origin.x).roundToInt(), (y - origin.y).roundToInt()) }
            .width(slotWidth)) {
            if (glass == null || bar == null) DockIcon(dest, selected = currentRoute == route, lifted = true, highlighted = false, width = slotWidth,
                labelStyle = labelStyle, interaction = null, dropping = dock.hoverMore)
            else {
                // Uniesiona zakładka to kropla szkła: ta sama kapsułka co zaznaczenie, odrobinę większa, z cieniem.
                val scale by animateFloatAsState(if (dock.hoverMore) 0.74f else 1.08f,
                    spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessMediumLow), label = "dropLift")
                Box(Modifier.wrapContentWidth(unbounded = true).width(slotWidth + bar.wider).height(bar.pill)
                    .graphicsLayer { scaleX = scale; scaleY = scale }.glassShadow(glass, CircleShape)
                    .glass(glass, backdrop, CircleShape, Pane(glass.pill.copy(alpha = 0.72f), glass.bar.limit)), contentAlignment = Alignment.Center) {
                    GlassDockIcon(dest, selected = currentRoute == route, highlighted = false, size = bar,
                        interaction = remember { MutableInteractionSource() }, dropping = dock.hoverMore)
                }
            }
        }
    }
}

/**
 * Szerokie okno (telefon w poziomie, tablet): pasek boczny zamiast dolnego. Dolny pasek zabierał w poziomie ok. 1/4
 * wysokości ekranu. Wszystkie zakładki (także te z panelu "Więcej") wprost w pasku, w kolejności stron; zmiana
 * kolejności przeciąganiem zostaje w pionie, na dolnym pasku. Przy niskim oknie lista ikon się przewija.
 */
@Composable
fun ElektronNavigationRail(destinations: List<BottomDestination>, currentRoute: String?, onNavigate: (String) -> Unit) {
    val glass = LocalGlass.current
    // W motywie "Szkło" pasek boczny też jest osobną szybą z odstępem od krawędzi; leży obok treści, więc bez rozmycia.
    val pane = RoundedCornerShape(36.dp)
    NavigationRail(
        modifier = if (glass == null) Modifier else Modifier.windowInsetsPadding(NavigationRailDefaults.windowInsets)
            .padding(start = 12.dp, top = 12.dp, bottom = 12.dp).clip(pane)
            .background(MaterialTheme.colorScheme.surfaceContainerHighest).glassEdge(glass, pane),
        windowInsets = if (glass == null) NavigationRailDefaults.windowInsets else WindowInsets(0),
        containerColor = if (glass == null) MaterialTheme.colorScheme.surfaceContainer else Color.Transparent
    ) {
        val scroll = rememberScrollState()
        Column(
            if (glass == null) Modifier.fillMaxHeight().verticalScroll(scroll)
                else Modifier.fillMaxHeight().fadingEnds(scroll, MaterialTheme.colorScheme.surfaceContainerHighest)
                    .verticalScroll(scroll).padding(vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            destinations.forEach { dest ->
                val selected = dest.route == currentRoute
                NavigationRailItem(
                    selected = selected,
                    onClick = { onNavigate(dest.route) },
                    colors = if (glass == null) NavigationRailItemDefaults.colors() else NavigationRailItemDefaults.colors(
                        selectedIconColor = glass.selected, selectedTextColor = glass.selected, indicatorColor = glass.pill,
                        unselectedIconColor = MaterialTheme.colorScheme.onSurface, unselectedTextColor = MaterialTheme.colorScheme.onSurface),
                    icon = { Icon(if (selected || glass != null) dest.selectedIcon else dest.icon, contentDescription = null,
                        modifier = Modifier.tourTarget("nav:${dest.route}")) },
                    label = { Text(caption(dest.route, dest.label), modifier = Modifier.padding(horizontal = 6.dp).clearAndSetSemantics { }, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    modifier = Modifier.semantics { contentDescription = dest.label }
                )
            }
        }
    }
}

/** Ikony niemieszczące się w szklanym pasku bocznym gasną do jego [color] przy zaokrąglonych końcach, zamiast się urywać. */
private fun Modifier.fadingEnds(scroll: ScrollState, color: Color): Modifier = drawWithContent {
    drawContent()
    val clear = color.copy(alpha = 0f)
    val part = Size(size.width, 40.dp.toPx())
    val bottom = size.height - part.height
    if (scroll.canScrollBackward) drawRect(Brush.verticalGradient(0f to color, 1f to clear, endY = part.height), size = part)
    if (scroll.canScrollForward) drawRect(Brush.verticalGradient(0f to clear, 0.8f to color, startY = bottom, endY = size.height),
        topLeft = Offset(0f, bottom), size = part)
}

/** Pasek boczny zamiast dolnego: okno od 600 dp szerokości w poziomie albo od 840 dp (tablet). */
@Composable
fun useNavigationRail(): Boolean {
    val size = LocalWindowInfo.current.containerSize
    val width = with(LocalDensity.current) { size.width.toDp() }
    return width >= 600.dp && (size.width > size.height || width >= 840.dp)
}
