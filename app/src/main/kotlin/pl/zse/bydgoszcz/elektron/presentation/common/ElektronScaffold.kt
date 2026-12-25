package pl.zse.bydgoszcz.elektron.presentation.common

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import pl.zse.bydgoszcz.elektron.presentation.common.glass.LocalDockInset
import pl.zse.bydgoszcz.elektron.presentation.common.glass.LocalGlassBackdrop
import pl.zse.bydgoszcz.elektron.presentation.common.glass.LocalOverScreen
import pl.zse.bydgoszcz.elektron.presentation.common.glass.OverScreen
import pl.zse.bydgoszcz.elektron.presentation.common.glass.glassSource
import pl.zse.bydgoszcz.elektron.presentation.common.glass.glassTopEdge
import pl.zse.bydgoszcz.elektron.presentation.common.glass.rememberGlassBackdrop
import pl.zse.bydgoszcz.elektron.presentation.common.theme.LocalGlass

/**
 * Ile miejsca u góry zajmuje pasek tytułu unoszący się nad treścią (motyw "Szkło"): listy zaczynają się pod nim,
 * a przewijana treść pod nim przechodzi. 0 - pasek zabiera wysokość, jak w zwykłym wyglądzie.
 */
val LocalTopInset = compositionLocalOf { 0.dp }

/** Odstęp nad pierwszym elementem listy, na którym kończy się gaśnięcie treści pod paskiem tytułu. */
private val EDGE_OVERLAP = 6.dp

/**
 * Ekran z paskiem tytułu. W zwykłym wyglądzie to Scaffold bez zmian. W motywie "Szkło" treść zajmuje cały ekran
 * i przechodzi pod szklanymi przyciskami u góry; odstępy list podaje [screenPadding].
 */
@Composable
fun ElektronScaffold(
    topBar: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    bottomBar: @Composable () -> Unit = {},
    snackbarHost: @Composable () -> Unit = {},
    content: @Composable (PaddingValues) -> Unit
) {
    val look = LocalGlass.current
    val glass = look != null
    val backdrop = if (glass && LocalGlassBackdrop.current != null) rememberGlassBackdrop() else null
    val background = MaterialTheme.colorScheme.background
    val over = if (glass) OverScreen(backdrop) else null
    Scaffold(
        modifier = modifier,
        containerColor = background,
        bottomBar = bottomBar,
        snackbarHost = { CompositionLocalProvider(LocalOverScreen provides over, content = snackbarHost) },
        topBar = {
            // Dotyk obok przycisków nie trafia w rozmytą treść pod tytułem.
            Box(if (look == null) Modifier else Modifier.glassTopEdge(backdrop, background, look.haze, EDGE_OVERLAP)
                .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent() } }) {
                CompositionLocalProvider(LocalOverScreen provides over, content = topBar)
            }
        }
    ) { padding ->
        val direction = LocalLayoutDirection.current
        val around = if (!glass) padding
            else PaddingValues(start = padding.calculateStartPadding(direction), end = padding.calculateEndPadding(direction))
        CompositionLocalProvider(
            LocalTopInset provides if (glass) padding.calculateTopPadding() + EDGE_OVERLAP else 0.dp,
            LocalDockInset provides LocalDockInset.current + if (glass) padding.calculateBottomPadding() else 0.dp,
            LocalOverScreen provides null
        ) {
            Box(if (backdrop == null) Modifier.fillMaxSize() else Modifier.fillMaxSize().glassSource(backdrop).background(background)) {
                content(around)
            }
        }
    }
}

/** Odstępy listy na ekranie: pod paskiem tytułu i nad pływającym paskiem na dole. */
@Composable
@ReadOnlyComposable
fun screenPadding(horizontal: Dp = 16.dp, top: Dp = 0.dp, bottom: Dp = 24.dp): PaddingValues =
    PaddingValues(start = horizontal, end = horizontal, top = top + LocalTopInset.current, bottom = bottom + LocalDockInset.current)

/** Pasek tytułu ekranu. Nad szklaną treścią nie ma własnego tła - zastępuje je gaśnięcie z [ElektronScaffold]. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ElektronTopBar(
    title: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    navigationIcon: @Composable () -> Unit = {},
    actions: @Composable RowScope.() -> Unit = {},
    expandedHeight: Dp = TopAppBarDefaults.TopAppBarExpandedHeight,
    scrollBehavior: TopAppBarScrollBehavior? = null
) {
    val background = if (LocalOverScreen.current == null) MaterialTheme.colorScheme.background else Color.Transparent
    TopAppBar(
        title = title, modifier = modifier, navigationIcon = navigationIcon, actions = actions,
        expandedHeight = expandedHeight, scrollBehavior = scrollBehavior,
        colors = TopAppBarDefaults.topAppBarColors(containerColor = background, scrolledContainerColor = background)
    )
}

/** Odświeżanie przeciągnięciem w dół. W motywie "Szkło" wskaźnik wysuwa się spod paska tytułu, nie spod krawędzi ekranu. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ElektronRefreshBox(
    isRefreshing: Boolean, onRefresh: () -> Unit, modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit
) {
    val glass = LocalGlass.current
    val state = rememberPullToRefreshState()
    PullToRefreshBox(isRefreshing, onRefresh, modifier, state = state, indicator = {
        val place = Modifier.align(Alignment.TopCenter)
        if (glass == null) PullToRefreshDefaults.Indicator(state, isRefreshing, place)
        else PullToRefreshDefaults.Indicator(state, isRefreshing, place.padding(top = LocalTopInset.current),
            containerColor = glass.pill.copy(alpha = 1f), color = glass.selected)
    }) { Box(Modifier.fillMaxSize().pulledByFinger(), content = content) }
}
