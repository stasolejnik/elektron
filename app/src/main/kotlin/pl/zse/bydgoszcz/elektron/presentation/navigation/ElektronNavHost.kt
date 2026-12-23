package pl.zse.bydgoszcz.elektron.presentation.navigation

import pl.zse.bydgoszcz.elektron.domain.util.AppClock

import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.core.Animatable
import pl.zse.bydgoszcz.elektron.presentation.timetable.TimetableViewModel
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import pl.zse.bydgoszcz.elektron.presentation.subjects.SubjectsScreen
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.material3.ScaffoldDefaults
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.runtime.key
import pl.zse.bydgoszcz.elektron.presentation.schoolplans.LocalSchoolPlans
import pl.zse.bydgoszcz.elektron.presentation.schoolplans.SchoolPlansLauncher
import pl.zse.bydgoszcz.elektron.presentation.schoolplans.SchoolPlansScreen
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.Spring
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import kotlinx.coroutines.launch
import pl.zse.bydgoszcz.elektron.presentation.announcements.AnnouncementsScreen
import pl.zse.bydgoszcz.elektron.presentation.common.ElektronBottomBar
import pl.zse.bydgoszcz.elektron.presentation.common.DockDragLayer
import pl.zse.bydgoszcz.elektron.presentation.common.MorePanel
import pl.zse.bydgoszcz.elektron.presentation.transit.TransitViewModel
import pl.zse.bydgoszcz.elektron.presentation.transit.TransitScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import pl.zse.bydgoszcz.elektron.presentation.dashboard.DashboardScreen
import pl.zse.bydgoszcz.elektron.presentation.groups.GroupsScreen
import pl.zse.bydgoszcz.elektron.presentation.settings.SettingsScreen
import pl.zse.bydgoszcz.elektron.presentation.substitutions.SubstitutionsScreen
import pl.zse.bydgoszcz.elektron.presentation.timetable.TimetableScreen
import pl.zse.bydgoszcz.elektron.domain.model.LessonLinks
import pl.zse.bydgoszcz.elektron.domain.model.LessonTarget
import kotlin.math.abs
import pl.zse.bydgoszcz.elektron.domain.model.MoreMenu
import pl.zse.bydgoszcz.elektron.presentation.announcements.AnnouncementsViewModel
import pl.zse.bydgoszcz.elektron.presentation.common.DockState
import pl.zse.bydgoszcz.elektron.presentation.common.ElektronNavigationRail
import pl.zse.bydgoszcz.elektron.presentation.common.LocalScreenVisible
import pl.zse.bydgoszcz.elektron.presentation.common.LocalTour
import pl.zse.bydgoszcz.elektron.presentation.common.MAX_CONTENT_WIDTH
import pl.zse.bydgoszcz.elektron.presentation.common.TourOverlay
import pl.zse.bydgoszcz.elektron.presentation.common.TourStart
import pl.zse.bydgoszcz.elektron.presentation.common.TourState
import pl.zse.bydgoszcz.elektron.presentation.common.bottomDestination
import pl.zse.bydgoszcz.elektron.presentation.common.tourSteps
import pl.zse.bydgoszcz.elektron.presentation.common.useNavigationRail
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.CircularProgressIndicator
import pl.zse.bydgoszcz.elektron.presentation.common.ElektronSnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.CompositionLocalProvider
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.dp
import pl.zse.bydgoszcz.elektron.presentation.common.glass.GlassFade
import pl.zse.bydgoszcz.elektron.presentation.common.glass.LocalDockInset
import pl.zse.bydgoszcz.elektron.presentation.common.glass.LocalGlassBackdrop
import pl.zse.bydgoszcz.elektron.presentation.common.glass.glassSource
import pl.zse.bydgoszcz.elektron.presentation.common.glass.rememberGlassBackdrop
import pl.zse.bydgoszcz.elektron.presentation.common.theme.LocalGlass
import pl.zse.bydgoszcz.elektron.presentation.common.glass.LocalOverScreen
import pl.zse.bydgoszcz.elektron.presentation.common.glass.OverScreen

/**
 * Główny układ aplikacji: sekcje jako strony poziomego pagera — przesunięcie palcem
 * w lewo/prawo przełącza Stronę główną, Plan, Zastępstwa, Ogłoszenia i Ustawienia.
 * Dolny pasek podąża za przesunięciem. Sąsiednie sekcje są wyrenderowane z wyprzedzeniem.
 *
 * "Twoje grupy" (z Ustawień) to wysuwana warstwa nad sekcjami, zamykana przyciskiem wstecz.
 */
@Composable
fun ElektronNavHost(
    deepLink: String? = null,
    onDeepLinkConsumed: () -> Unit = {},
    startRoute: String = ElektronRoutes.DASHBOARD,
    /** Przewodnik po aplikacji przy wejściu (świeża instalacja). */
    autoTour: Boolean = false,
    onTourFinished: () -> Unit = {}
) {
    val scope = rememberCoroutineScope()
    val transitViewModel: TransitViewModel = hiltViewModel()
    val transitSettings by transitViewModel.settings.collectAsStateWithLifecycle()
    // Restore pager indices only after knowing whether the extra tab exists.
    // Otherwise a rotation on Odjazdy can restore the Ogłoszenia page instead.
    if (!transitSettings.ready) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        return
    }
    val navPrefs = transitSettings.preferences
    // Układ z "Więcej": strony przy przesuwaniu (zawartość panelu w miejscu przycisku), przyciski pasku i panel.
    val available: (String) -> Boolean = { it != ElektronRoutes.TRANSIT || navPrefs.visible }
    val slots = if (navPrefs.moreEnabled) navPrefs.navigationSlots else navPrefs.navigationOrder
    val moreContent = navPrefs.moreContent
    val shownOnBar: (String) -> Boolean = { it == MoreMenu.ROUTE || it == ElektronRoutes.SETTINGS || it !in navPrefs.hiddenTabs }
    val bottomDestinations = MoreMenu.pages(slots, moreContent, available)
        .mapNotNull { bottomDestination(it) }
    val barRoutes = MoreMenu.bar(slots, moreContent, available).filter(shownOnBar)
    val panelRoutes = moreContent.filter { available(it) && shownOnBar(it) }
    val dock = remember { DockState(barRoutes, panelRoutes) }
    LaunchedEffect(barRoutes, panelRoutes) { dock.sync(barRoutes, panelRoutes) }
    // Strona startowa tylko przy pierwszym utworzeniu (stan pagera jest zapisywany, więc obrót
    // ekranu czy powrót z tła nie przeskakują z powrotem).
    // Deep link (widżet, powiadomienie, skrót) ma pierwszeństwo przed inteligentnym startem —
    // inaczej zimny start z widżetu w godzinach lekcji pokazywał Plan i przeskakiwał dalej.
    var savedActiveRoute by rememberSaveable { mutableStateOf<String?>(null) }
    val initialRoute = routeForDeepLink(deepLink) ?: savedActiveRoute ?: startRoute
    val startPage = bottomDestinations.indexOfFirst { it.route == initialRoute }.coerceAtLeast(0)
    // Pager may still invoke callbacks from the previous composition while page count changes.
    // Count and keys must read the same current list, with safe access for retained pages.
    val currentDestinations by rememberUpdatedState(bottomDestinations)
    val pagerState = rememberPagerState(initialPage = startPage) { currentDestinations.size }
    val previousDestinations = remember { mutableStateOf(bottomDestinations) }
    var reorderRoute by remember { mutableStateOf<String?>(null) }
    var routeRestored by remember { mutableStateOf(false) }
    val preservedRoute = previousDestinations.value.getOrNull(pagerState.currentPage)?.route ?: ElektronRoutes.DASHBOARD
    LaunchedEffect(bottomDestinations) {
        if (!routeRestored) {
            pagerState.scrollToPage(bottomDestinations.indexOfFirst { it.route == initialRoute }.coerceAtLeast(0))
            routeRestored = true
        }
        if (previousDestinations.value != bottomDestinations) {
            val index = bottomDestinations.indexOfFirst { it.route == (reorderRoute ?: preservedRoute) }.coerceAtLeast(0)
            pagerState.scrollToPage(index)
            previousDestinations.value = bottomDestinations
            reorderRoute = null
        }
    }
    var showGroups by rememberSaveable { mutableStateOf(false) }
    var showSubjects by rememberSaveable { mutableStateOf(false) }
    // Plany szkoły (warstwa jak "Twoje grupy"): SchoolPlansLauncher.LIST - lista, inaczej plan do otwarcia (ScheduleTarget).
    var schoolPlans by rememberSaveable { mutableStateOf<String?>(null) }
    val overlayOpen = showGroups || showSubjects || schoolPlans != null

    // Zmiana sekcji: do sąsiedniej - przesunięcie; do dalszej - krótkie przenikanie.
    // Dawniej do dalszej sekcji pager skakał najpierw na stronę obok celu i stamtąd się
    // przesuwał, więc przez ułamek sekundy widać było zupełnie inną zakładkę.
    val sectionAlpha = remember { Animatable(1f) }
    val animateTo: suspend (Int) -> Unit = { index ->
        val current = pagerState.currentPage
        if (abs(index - current) > 1) {
            try {
                sectionAlpha.animateTo(0f, tween(90))
                pagerState.scrollToPage(index)
                sectionAlpha.animateTo(1f, tween(160))
            } finally {
                withContext(NonCancellable) { sectionAlpha.snapTo(1f) }
            }
        } else {
            pagerState.animateScrollToPage(
                index,
                animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow)
            )
        }
    }
    // Dzień startowy planu: liczony przy wyjściu z zakładki planu (w tle - po powrocie plan
    // już stoi na właściwym dniu) i przy wejściu do niej (mógł minąć koniec lekcji).
    val timetableViewModel: TimetableViewModel = hiltViewModel()
    val announcementsViewModel: AnnouncementsViewModel = hiltViewModel()
    LaunchedEffect(pagerState) {
        var last = previousDestinations.value.getOrNull(pagerState.settledPage)?.route
        snapshotFlow {
            if (previousDestinations.value != currentDestinations) null
            else currentDestinations.getOrNull(pagerState.settledPage)?.route
        }.collect { route ->
            if (route != null) {
                if (route != last && (route == ElektronRoutes.TIMETABLE || last == ElektronRoutes.TIMETABLE)) timetableViewModel.applyOpeningDay()
                last = route
                savedActiveRoute = route
            }
        }
    }

    val goTo: (String) -> Unit = { route ->
        val index = bottomDestinations.indexOfFirst { it.route == route }
        if (index >= 0) scope.launch { animateTo(index) }
    }

    // Zastępstwa w aplikacji zawsze prowadzą do szczegółów lekcji.
    val openLesson: (LessonTarget) -> Unit = { target ->
        timetableViewModel.openLesson(target)
        goTo(ElektronRoutes.TIMETABLE)
    }

    LaunchedEffect(deepLink) {
        deepLink?.let { link ->
            val route = routeForDeepLink(link)
            if (route != null) {
                announcementsViewModel.closeArticle()
                showGroups = false
                showSubjects = false
                schoolPlans = null
                val lesson = LessonLinks.parseDeepLink(link, AppClock.today())
                if (lesson != null) timetableViewModel.openLesson(lesson, fromWidget = LessonLinks.isWidgetLink(link))
                goTo(route)
            }
            onDeepLinkConsumed()
        }
    }

    // Wstecz: najpierw zamyka "Twoje grupy"/"Przedmioty", potem wraca na stronę główną, dopiero potem wychodzi.
    BackHandler(enabled = !overlayOpen && currentDestinations.getOrNull(pagerState.currentPage)?.route != ElektronRoutes.DASHBOARD) {
        goTo(ElektronRoutes.DASHBOARD)
    }
    // Plany szkoły mają własne Wstecz (poprzedni plan, listy) - tu tylko "Twoje grupy" i "Przedmioty".
    BackHandler(enabled = showGroups || showSubjects) { showGroups = false; showSubjects = false }
    // Otwarty panel "Więcej" zamyka się pierwszy.
    BackHandler(enabled = dock.open && !overlayOpen) { dock.open = false }
    val currentRoute = bottomDestinations.getOrNull(pagerState.targetPage)?.route
    val commitLayout: (List<String>, List<String>, (Boolean) -> Unit) -> Unit = { bar, panel, done ->
        reorderRoute = currentDestinations.getOrNull(pagerState.currentPage)?.route
        // Ukryte (albo wyłączone Przejazdy) zakładki z panelu zostają w nim, na końcu.
        val keep = moreContent.filter { it !in panel && it !in bar }
        transitViewModel.setNavigationLayout(bar, panel + keep) { success ->
            if (!success) reorderRoute = null
            done(success)
        }
    }

    // Motyw "Szkło": treść stron sięga pod pływający pasek i jest widoczna przez szkło paska i panelu "Więcej".
    val glass = LocalGlass.current != null
    val pages = if (LocalGlassBackdrop.current != null) rememberGlassBackdrop() else null
    val pageDragged by pagerState.interactionSource.collectIsDraggedAsState()
    // Kapsułka zaznaczenia idzie za palcem między zakładkami sąsiednich stron (strony z "Więcej" mają środek tego przycisku).
    val pillFollow: () -> Float? = follow@{
        if (!pageDragged) return@follow null
        val at = (pagerState.currentPage + pagerState.currentPageOffsetFraction).coerceIn(0f, currentDestinations.lastIndex.toFloat())
        val from = dock.centerOf(currentDestinations.getOrNull(at.toInt())?.route) ?: return@follow null
        val to = dock.centerOf(currentDestinations.getOrNull(at.toInt() + 1)?.route) ?: from
        from + (to - from) * (at - at.toInt())
    }

    // Szerokie okno (poziomo, tablet): pasek boczny zamiast dolnego, treść wyśrodkowana z ograniczoną szerokością.
    val rail = useNavigationRail()
    // Przewodnik po prawdziwej aplikacji: kroki zależą od pasku i Przejazdów, przechodzi po zakładkach sam.
    // Pasek boczny pokazuje wszystkie zakładki, więc nie ma na nim "Więcej".
    val tour = remember { TourState() }
    val latestTourFinished by rememberUpdatedState(onTourFinished)
    tour.stepsProvider = {
        tourSteps(
            moreEnabled = !rail && navPrefs.moreEnabled && MoreMenu.ROUTE in barRoutes && panelRoutes.isNotEmpty(),
            transitVisible = navPrefs.visible, onBar = { if (rail) shownOnBar(it) else it in barRoutes })
    }
    // Przewodnik przewija zakładki (bez przenikania dalszych - pod przyciemnieniem wyglądało jak mignięcie).
    val slideTo: (String) -> Unit = { route ->
        val index = bottomDestinations.indexOfFirst { it.route == route }
        if (index >= 0 && index != pagerState.currentPage) scope.launch {
            pagerState.animateScrollToPage(index, animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow))
        }
    }
    tour.onFinished = { dock.open = false; slideTo(ElektronRoutes.DASHBOARD); latestTourFinished() }
    TourStart(tour, autoTour)
    LaunchedEffect(tour.active, tour.index) {
        val step = tour.step ?: return@LaunchedEffect
        showGroups = false; showSubjects = false; schoolPlans = null
        dock.open = step.openMore
        step.route?.let(slideTo)
    }

    val navigationError by transitViewModel.navigationError.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(navigationError) {
        navigationError?.let { snackbar.showSnackbar(it); transitViewModel.navigationError.value = null }
    }
    CompositionLocalProvider(LocalTour provides tour,
        LocalSchoolPlans provides SchoolPlansLauncher(schoolPlans != null) { schoolPlans = it }) {
    Box(Modifier.fillMaxSize()) {
        // Plany szkoły w pełni na ekranie (po animacji wejścia): treść pod nimi nie jest rysowana - klatki przewijania
        // planów nie przerysowują zasłoniętych zakładek.
        val plansVisible = remember { MutableTransitionState(false) }
        plansVisible.targetState = schoolPlans != null
        val behindCovered = plansVisible.isIdle && plansVisible.currentState
        Scaffold(
            modifier = Modifier.drawWithContent { if (!behindCovered) drawContent() }
                .then(if (overlayOpen || tour.active) Modifier.clearAndSetSemantics {} else Modifier),
            // Początek okna zabezpiecza już NavigationRail. Zachowaj przeciwległą krawędź.
            contentWindowInsets = if (rail) ScaffoldDefaults.contentWindowInsets.only(
                WindowInsetsSides.Vertical + WindowInsetsSides.End) else ScaffoldDefaults.contentWindowInsets,
            snackbarHost = {
                CompositionLocalProvider(LocalOverScreen provides if (glass) OverScreen(pages) else null) { ElektronSnackbarHost(snackbar) }
            },
            bottomBar = {
                if (!rail) ElektronBottomBar(currentRoute, goTo, dock, commitLayout, pages, pillFollow)
            }
        ) { padding ->
          Row(Modifier.fillMaxSize()) {
          if (rail) ElektronNavigationRail(
              bottomDestinations.filter { shownOnBar(it.route) }, currentRoute, goTo)
          // Szklany pasek (a w poziomie kreska gestów) nie zabiera wysokości: strony dostają to miejsce jako odstęp na końcu
          // list (LocalDockInset).
          val bottom = padding.calculateBottomPadding()
          val dockInset = if (glass) bottom else 0.dp
          // Góra należy do pasków tytułu stron: przewijana treść przechodzi pod nimi aż do górnej krawędzi ekranu.
          val direction = LocalLayoutDirection.current
          val start = padding.calculateStartPadding(direction)
          val end = padding.calculateEndPadding(direction)
          val around = if (glass) PaddingValues(start, 0.dp, end, 0.dp) else padding
          val body = Modifier.weight(1f).fillMaxHeight().padding(around)
              .consumeWindowInsets(if (glass) PaddingValues(start, 0.dp, end, bottom) else padding)
          Box(if (rail) body.consumeWindowInsets(ScaffoldDefaults.contentWindowInsets.only(WindowInsetsSides.Start)) else body) {
            HorizontalPager(
                state = pagerState,
                beyondViewportPageCount = 1,
                // Domyślnie przy spokojnym ruchu trzeba było przeciągnąć POŁOWĘ ekranu (próg 0.5),
                // inaczej strona wracała. 20% + szybsze domknięcie = łatwe przełączanie sekcji.
                flingBehavior = PagerDefaults.flingBehavior(
                    state = pagerState,
                    snapPositionalThreshold = 0.2f,
                    snapAnimationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium)
                ),
                key = { destinationPageKey(currentDestinations, it) },
                // consumeWindowInsets: sekcje mają własne Scaffoldy — bez tego dolne wcięcie
                // (pasek nawigacji) liczyłoby się podwójnie.
                // Tło pod stronami: szkło ma pod sobą pełny obraz także na brzegach i przy przenikaniu zakładek.
                modifier = Modifier.fillMaxSize().then(if (pages == null) Modifier
                    else Modifier.glassSource(pages).background(MaterialTheme.colorScheme.background))
                    .graphicsLayer { alpha = sectionAlpha.value }
            ) { page ->
                CompositionLocalProvider(
                    LocalScreenVisible provides
                        (pagerState.settledPage == page && !overlayOpen),
                    LocalDockInset provides dockInset
                ) {
                // Na szerokim ekranie treść nie rozciąga się na całą szerokość (karty po 2400 px były nieczytelne).
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                Box(Modifier.widthIn(max = MAX_CONTENT_WIDTH).fillMaxSize()) {
                when (currentDestinations.getOrNull(page)?.route) {
                    ElektronRoutes.DASHBOARD -> DashboardScreen(
                        onOpenTimetable = { day -> day?.let(timetableViewModel::openDay); goTo(ElektronRoutes.TIMETABLE) },
                        onOpenSubstitutions = { goTo(ElektronRoutes.SUBSTITUTIONS) },
                        onOpenTransit = { goTo(ElektronRoutes.TRANSIT) },
                        onOpenAnnouncement = { id ->
                            // Ten sam ViewModel co w zakładce (zasięg Activity) - okno podglądu pokazuje Ogłoszenia.
                            announcementsViewModel.openArticle(id)
                            goTo(ElektronRoutes.ANNOUNCEMENTS)
                        },
                        transitViewModel = transitViewModel
                    )
                    ElektronRoutes.TIMETABLE -> TimetableScreen(isShown = pagerState.settledPage == page)
                    ElektronRoutes.SUBSTITUTIONS -> SubstitutionsScreen(onOpenLesson = openLesson)
                    ElektronRoutes.TRANSIT -> TransitScreen(transitViewModel)
                    ElektronRoutes.ANNOUNCEMENTS -> AnnouncementsScreen()
                    ElektronRoutes.SETTINGS -> SettingsScreen(
                        onOpenGroups = { showGroups = true },
                        onOpenSubjects = { showSubjects = true },
                        transitViewModel = transitViewModel,
                        // Po trasie, nie po numerze strony: włączenie Przejazdów przesuwa numery stron, a Ustawienia nadal są na ekranie.
                        shown = savedActiveRoute == ElektronRoutes.SETTINGS
                    )
                }
                }
                }
                }
            }
            if (glass && !rail) GlassFade(MaterialTheme.colorScheme.background, dockInset)
            // Panel "Więcej" nad paskiem (w obszarze treści, więc jego dół to górna krawędź pasku).
            if (!rail) MorePanel(currentRoute, dock, goTo, commitLayout, pages, dockInset)
          }
          }
        }
        // Przeciągana ikona ponad paskiem i panelem.
        if (!rail) DockDragLayer(dock, currentRoute, pages)

        AnimatedVisibility(
            visible = showGroups,
            enter = slideInHorizontally(tween(280)) { it } + fadeIn(tween(200)),
            exit = slideOutHorizontally(tween(240)) { it } + fadeOut(tween(200))
        ) {
            // Warstwa przechwytuje dotyk na całej powierzchni — inaczej przesunięcie palcem
            // po jej pustych miejscach (np. pasku tytułu) przełączało niewidoczną sekcję pod spodem.
            Box(Modifier.fillMaxSize().pointerInput(Unit) {
                awaitPointerEventScope { while (true) awaitPointerEvent() }
            }) {
                GroupsScreen(asSetupStep = false, onClose = { showGroups = false })
            }
        }

        AnimatedVisibility(
            visible = showSubjects,
            enter = slideInHorizontally(tween(280)) { it } + fadeIn(tween(200)),
            exit = slideOutHorizontally(tween(240)) { it } + fadeOut(tween(200))
        ) {
            // Jak wyżej - warstwa przechwytuje dotyk.
            Box(Modifier.fillMaxSize().pointerInput(Unit) {
                awaitPointerEventScope { while (true) awaitPointerEvent() }
            }) {
                SubjectsScreen(onClose = { showSubjects = false })
            }
        }

        // Ostatni cel zostaje na czas animacji zamykania (stan jest już null).
        var shownPlans by remember { mutableStateOf<String?>(null) }
        if (schoolPlans != null) shownPlans = schoolPlans
        AnimatedVisibility(
            visibleState = plansVisible,
            enter = slideInHorizontally(tween(280)) { it } + fadeIn(tween(200)),
            exit = slideOutHorizontally(tween(240)) { it } + fadeOut(tween(200))
        ) {
            // Jak wyżej - warstwa przechwytuje dotyk.
            Box(Modifier.fillMaxSize().pointerInput(Unit) {
                awaitPointerEventScope { while (true) awaitPointerEvent() }
            }) {
                key(shownPlans) {
                    SchoolPlansScreen(initialPlan = shownPlans?.takeIf { it != SchoolPlansLauncher.LIST }) { schoolPlans = null }
                }
            }
        }
        TourOverlay(tour)
    }
    }
}

/**
 * Deep link ("dashboard", "timetable", ..., "lesson/<epochDay>/<numer>") -> trasa sekcji;
 * null dla nieznanych/pustych i błędnych linków lekcji.
 */
private fun routeForDeepLink(link: String?): String? = when {
    LessonLinks.isLessonDeepLink(link) ->
        if (LessonLinks.parseDeepLink(link, AppClock.today()) != null) ElektronRoutes.TIMETABLE else null
    else -> sectionRoute(link)
}

private fun sectionRoute(link: String?): String? = when (link) {
    "dashboard" -> ElektronRoutes.DASHBOARD
    "timetable" -> ElektronRoutes.TIMETABLE
    "substitutions" -> ElektronRoutes.SUBSTITUTIONS
    "announcements" -> ElektronRoutes.ANNOUNCEMENTS
    "transit" -> ElektronRoutes.TRANSIT
    "settings" -> ElektronRoutes.SETTINGS
    else -> null
}
