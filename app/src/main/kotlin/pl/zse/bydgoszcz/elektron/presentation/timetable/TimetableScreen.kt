package pl.zse.bydgoszcz.elektron.presentation.timetable

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.ui.platform.LocalDensity
import pl.zse.bydgoszcz.elektron.domain.model.SchoolCalendar
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.Visibility
import pl.zse.bydgoszcz.elektron.domain.util.AppClock
import android.content.Intent
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.EditNote
import pl.zse.bydgoszcz.elektron.domain.model.TimetableShare
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableStateOf
import pl.zse.bydgoszcz.elektron.presentation.common.tourTarget
import pl.zse.bydgoszcz.elektron.domain.model.LessonNote
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarHost
import pl.zse.bydgoszcz.elektron.presentation.common.rememberNow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.Animatable
import pl.zse.bydgoszcz.elektron.presentation.common.findActivity
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.Lifecycle
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.DisposableEffect
import pl.zse.bydgoszcz.elektron.presentation.common.LocalPersonalization
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.snapshotFlow
import pl.zse.bydgoszcz.elektron.presentation.common.pressable
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.style.TextOverflow
import pl.zse.bydgoszcz.elektron.presentation.common.currentDateFlow
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.TextButton
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Apartment
import androidx.compose.material.icons.automirrored.outlined.Notes
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.sp
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import pl.zse.bydgoszcz.elektron.domain.model.Lesson
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import kotlinx.coroutines.flow.onStart
import pl.zse.bydgoszcz.elektron.presentation.schoolplans.LocalSchoolPlans
import androidx.compose.material3.AlertDialog
import java.time.DayOfWeek
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimetableScreen(
    /** Plan jest aktualnie wybraną zakładką (zmiana -> dzień startowy, patrz niżej). */
    isShown: Boolean = true,
    viewModel: TimetableViewModel = hiltViewModel(),
    notesViewModel: LessonNotesViewModel = hiltViewModel()
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    // Zapamiętany tryb (Dzień/Tydzień) znany od pierwszej klatki - bez mignięcia widoku dnia.
    val savedWeekView = LocalPersonalization.current.look.weekView
    val modeFlow = remember(viewModel, savedWeekView) {
        viewModel.viewMode.onStart { viewModel.initSavedMode(savedWeekView) }
    }
    val mode by modeFlow.collectAsStateWithLifecycle(initialValue = viewModel.modeForOpening(savedWeekView))
    val plLocale = Locale.forLanguageTag("pl-PL")
    val dateFmt = DateTimeFormatter.ofPattern("dd.MM", plLocale)
    val scope = rememberCoroutineScope()
    // Szczegóły lekcji po dotknięciu (widok tygodnia i dnia).
    // Wskazanie lekcji (klasa, dzień, id) zamiast obiektu - okno przetrwa obrót ekranu,
    // a treść i tak czytamy z aktualnego planu.
    var detailsRef by rememberSaveable { mutableStateOf<String?>(null) }
    val detailsTarget = remember(detailsRef) {
        detailsRef?.split('\n', limit = 3)?.takeIf { it.size == 3 }?.let { (classId, day, id) ->
            day.toLongOrNull()?.let { Triple(classId, LocalDate.ofEpochDay(it), id) }
        }
    }
    val showDetails: (Lesson?) -> Unit = { lesson -> detailsRef = lesson?.let { "${it.classId}\n${it.date.toEpochDay()}\n${it.id}" } }
    var visiblePlan by remember { mutableStateOf<VisiblePlan?>(null) }
    val shareContext = LocalContext.current
    val shareStyles = LocalPersonalization.current.styles
    val notesState by notesViewModel.state.collectAsStateWithLifecycle()
    var showNotes by rememberSaveable { mutableStateOf(false) }
    if (showNotes) LessonNotesLibrary(notesState.notes.filter { it.classId == state.selectedClassId }, notesViewModel) { showNotes = false }
    var showCalendarExport by rememberSaveable { mutableStateOf(false) }
    if (showCalendarExport) CalendarExportSheet(viewModel::calendarLessons, shareStyles) { showCalendarExport = false }
    // Plany nauczycieli i sal, wolne sale: z ikony nad planem (lista) albo ze szczegółów lekcji (od razu plan sali /
    // nauczyciela). Plany są warstwą w głównym oknie, a szczegóły lekcji - arkuszem w osobnym oknie nad nią, więc arkusz
    // zamykamy na czas planów i otwieramy z powrotem po ich zamknięciu (Wstecz z planu wraca do lekcji).
    val schoolPlans = LocalSchoolPlans.current
    var detailsBeforePlans by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(schoolPlans.isOpen) {
        if (!schoolPlans.isOpen && detailsBeforePlans != null) { detailsRef = detailsBeforePlans; detailsBeforePlans = null }
    }
    val noteIndex = remember(notesState.notes) { notesState.notes.associateBy { it.key } }
    val editingLesson by notesViewModel.editorLesson.collectAsStateWithLifecycle()
    LaunchedEffect(state.selectedClassId) {
        if (detailsTarget?.first != state.selectedClassId) showDetails(null)
    }
    val editNote: (Lesson) -> Unit = { lesson ->
        if (notesState.ready && !notesState.error && (LessonNote.canEdit(lesson, AppClock.now()) || noteIndex.containsKey(LessonNote.key(lesson)))) {
            showDetails(null); notesViewModel.openEditor(lesson)
        }
    }
    val orphanedDraft by notesViewModel.orphanedDraft.collectAsStateWithLifecycle()
    if (orphanedDraft) RestoredNoteDraft(notesViewModel)
    editingLesson?.let { lesson ->
        LessonNoteEditor(lesson, notesState, notesViewModel) { notesViewModel.closeEditor() }
    }
    detailsTarget?.let { (targetClass, targetDate, targetId) ->
        val detailWeek by remember(targetClass, targetDate) { viewModel.week(targetDate.with(DayOfWeek.MONDAY)) }
            .collectAsStateWithLifecycle(initialValue = null)
        val lesson = detailWeek?.flatMap { it.lessons }?.firstOrNull { it.id == targetId }
        if (lesson != null) LessonDetailsSheet(lesson,
            onOpenSchedule = { id -> detailsBeforePlans = detailsRef; detailsRef = null; schoolPlans.openPlan(id) },
            userNote = notesState.notes.firstOrNull { it.key == LessonNote.key(lesson) },
            onEditNote = if (notesState.ready && !notesState.error &&
                (LessonNote.canEdit(lesson, AppClock.now()) || noteIndex.containsKey(LessonNote.key(lesson)))) ({ editNote(lesson) }) else null
        ) { showDetails(null) }
        else if (detailWeek != null) AlertDialog(
            onDismissRequest = { showDetails(null) }, title = { Text("Lekcja nie jest już w Twoim planie") },
            text = { Text("Plan lub wybrane grupy się zmieniły. Zapisane notatki pozostają w bibliotece.") },
            confirmButton = { TextButton(onClick = { showDetails(null) }) { Text("OK") } }
        )
    }
    // Lekcja otwarta z zastępstwa (zakładka Zastępstwa, widżet) - żądanie jednorazowe.
    val requestedLesson by viewModel.lessonDetails.collectAsStateWithLifecycle()
    LaunchedEffect(requestedLesson) {
        requestedLesson?.let {
            viewModel.consumeLessonDetails()
            showDetails(it)
        }
    }

    // Zegar dla plakietek "Trwa teraz" / "Za X min" - aktualny od razu po powrocie do aplikacji.
    val clock = rememberNow().value.toLocalTime()

    // Pager stron (dzień albo tydzień). Nowy stan pagera przy zmianie trybu — strona
    // startowa odpowiada bieżącej dacie, więc przełączenie Dzień/Tydzień nie gubi miejsca.
    val base = viewModel.baseDate
    val pagerState = key(mode) {
        val initial = when (mode) {
            TimetableViewModel.ViewMode.DAY -> TimetableViewModel.pageForDay(base, viewModel.currentAnchor)
            TimetableViewModel.ViewMode.WEEK -> TimetableViewModel.pageForWeek(base, viewModel.currentAnchor)
        }
        rememberPagerState(initialPage = initial) { TimetableViewModel.PAGE_COUNT }
    }
    LaunchedEffect(pagerState, mode) {
        snapshotFlow { pagerState.settledPage }.collect { page ->
            when (mode) {
                TimetableViewModel.ViewMode.DAY -> viewModel.onDaySettled(TimetableViewModel.dayForPage(base, page))
                TimetableViewModel.ViewMode.WEEK -> viewModel.onWeekSettled(TimetableViewModel.mondayForPage(base, page))
            }
        }
    }
    // Nagłówek podąża za stroną w trakcie przesuwania (targetPage), nie dopiero po zatrzymaniu.
    val daysOff by viewModel.daysOff.collectAsStateWithLifecycle(initialValue = emptySet())
    val shownPage = pagerState.targetPage
    val dayMode = mode == TimetableViewModel.ViewMode.DAY
    val headerDate = if (dayMode) TimetableViewModel.dayForPage(base, shownPage)
        else TimetableViewModel.mondayForPage(base, shownPage)
    // Bieżąca data (zmienia się po północy). Aplikacja potrafi wisieć w pamięci całymi dniami,
    // a pager pamięta ostatnio oglądaną stronę — po zmianie daty wracamy do dziś.
    val today by remember { currentDateFlow() }.collectAsStateWithLifecycle(initialValue = AppClock.today())
    val todayPage = when (mode) {
        TimetableViewModel.ViewMode.DAY -> TimetableViewModel.pageForDay(base, today)
        // Weekend: "dziś" w widoku tygodnia to nadchodzący tydzień (jak dzień startowy w widoku dnia).
        TimetableViewModel.ViewMode.WEEK -> TimetableViewModel.pageForWeek(base, TimetableViewModel.nextSchoolDay(today))
    }
    // Powrót do aplikacji po dłuższej nieobecności - dzień startowy od nowa (ViewModel).
    // Obrót ekranu to nie wyjście z aplikacji.
    val activity = LocalContext.current.findActivity()
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> viewModel.onAppStart()
                Lifecycle.Event.ON_STOP -> if (activity?.isChangingConfigurations != true) viewModel.onLeftApp()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    // Dzień startowy liczy ViewModel (patrz OpeningJump). Pager tworzony później startuje już
    // od właściwego dnia; istniejący pager przewija się - niewidocznie, gdy plan nie jest na
    // ekranie, a na ekranie przez krótkie przejście zamiast skoku.
    val jump by viewModel.openingJump.collectAsStateWithLifecycle()
    val fade = remember { Animatable(1f) }
    val shown by rememberUpdatedState(isShown)
    LaunchedEffect(jump?.id, pagerState) {
        val j = jump ?: return@LaunchedEffect
        if (j.id <= viewModel.handledJumpId) return@LaunchedEffect
        val target = when (mode) {
            TimetableViewModel.ViewMode.DAY -> TimetableViewModel.pageForDay(base, j.day)
            TimetableViewModel.ViewMode.WEEK -> TimetableViewModel.pageForWeek(base, j.day)
        }
        if (target != pagerState.currentPage) {
            if (shown) {
                // Kolejny skok (np. otwarcie lekcji z widżetu tuż po starcie) anuluje to przejście -
                // bez przywrócenia plan zostawał przezroczysty, gdy nowy cel był już na ekranie.
                try {
                    fade.snapTo(0f)
                    pagerState.scrollToPage(target)
                    fade.animateTo(1f, tween(180))
                } finally {
                    withContext(NonCancellable) { fade.snapTo(1f) }
                }
            } else {
                pagerState.scrollToPage(target)
            }
        }
        viewModel.markJumpHandled(j.id)
    }
    var lastSeenDay by rememberSaveable { mutableLongStateOf(today.toEpochDay()) }
    LaunchedEffect(today) {
        if (today.toEpochDay() != lastSeenDay) {
            lastSeenDay = today.toEpochDay()
            pagerState.scrollToPage(todayPage)
        }
    }

    // Komunikat po nieudanym odświeżeniu (brak internetu, strona szkoły nie odpowiada).
    val snackbar = remember { SnackbarHostState() }
    val refreshMessage by viewModel.refreshMessage.collectAsStateWithLifecycle()
    LaunchedEffect(refreshMessage) {
        refreshMessage?.let {
            viewModel.consumeRefreshMessage()
            snackbar.showSnackbar(it)
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                title = {
                    // Data ma własny wiersz, żeby nie znikała pod przyciskami na wąskim ekranie.
                    BoxWithConstraints(Modifier.pressable { scope.launch { pagerState.animateScrollToPage(todayPage) } }) {
                        val scale = LocalDensity.current.fontScale
                        val compact = maxWidth.value / scale < 126
                        val title = if (dayMode) {
                            headerDate.dayOfWeek.getDisplayName(if (compact) TextStyle.SHORT else TextStyle.FULL, plLocale)
                                .replaceFirstChar { it.titlecase(plLocale) }
                        } else "Tydzień"
                        val caption = if (dayMode) {
                            headerDate.format(if (compact) dateFmt else DateTimeFormatter.ofPattern("d MMMM", plLocale))
                        } else "${headerDate.format(dateFmt)} - ${headerDate.plusDays(4).format(dateFmt)}"
                        Column {
                            Text(title, style = if (compact) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleLarge,
                                maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(caption, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                },
                actions = {
                    if (dayMode && state.selectedClassId != null) {
                        val date = headerDate
                        val off = date in daysOff
                        if (off || !SchoolCalendar.isDayOff(date)) {
                            IconButton(
                                enabled = !pagerState.isScrollInProgress,
                                onClick = { viewModel.setDayOff(date, !off) }
                            ) {
                                Icon(if (off) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                    contentDescription = if (off) "Przywróć lekcje tego dnia" else "Ukryj lekcje tego dnia")
                            }
                        }
                    }
                    IconButton(
                        onClick = { scope.launch { pagerState.animateScrollToPage((pagerState.currentPage - 1).coerceAtLeast(0)) } },
                        enabled = pagerState.currentPage > 0
                    ) { Icon(Icons.Filled.KeyboardArrowUp, contentDescription = if (dayMode) "Poprzedni dzień" else "Poprzedni tydzień") }
                    IconButton(
                        onClick = { scope.launch { pagerState.animateScrollToPage((pagerState.currentPage + 1).coerceAtMost(pagerState.pageCount - 1)) } },
                        // Standardowe 48 dp (dawniej 40 dp - poniżej minimalnego celu dotyku).
                        enabled = pagerState.currentPage < pagerState.pageCount - 1
                    ) { Icon(Icons.Filled.KeyboardArrowDown, contentDescription = if (dayMode) "Następny dzień" else "Następny tydzień") }
                    // Odświeżanie przyciskiem (zawsze skrajnie po prawej): przeciągnięcie w dół
                    // na górze listy przewija do poprzedniego dnia, więc pull-to-refresh tu nie pasuje.
                    if (state.isRefreshing) {
                        CircularProgressIndicator(Modifier.padding(12.dp).size(22.dp), strokeWidth = 2.dp)
                    } else {
                        IconButton(onClick = viewModel::refresh) {
                            Icon(Icons.Filled.Refresh, contentDescription = "Odśwież")
                        }
                    }
                }
            )
        }
    ) { padding ->
        if (state.selectedClassId == null) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                Text("Wybierz klasę w Ustawieniach", style = MaterialTheme.typography.bodyLarge)
            }
            return@Scaffold
        }

        val edgePaging = rememberEdgePagingConnection(pagerState)
        val syncingWeek by viewModel.syncingWeek.collectAsStateWithLifecycle()
        Box(Modifier.fillMaxSize().padding(padding)) {
            Column(Modifier.fillMaxSize()) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    PlanModeSwitch(mode, viewModel::setMode, Modifier.weight(1f).tourTarget("plan:mode"))
                    IconButton(onClick = { showNotes = true }, enabled = notesState.ready && !notesState.error,
                        modifier = Modifier.tourTarget("plan:notes")) {
                        Icon(Icons.Filled.EditNote, contentDescription = "Moje notatki")
                    }
                    IconButton(onClick = { schoolPlans.openList() }) {
                        Icon(Icons.Outlined.Apartment, contentDescription = "Plany nauczycieli i sal")
                    }
                    val plan = visiblePlan?.takeIf {
                        it.page == pagerState.currentPage && it.page == pagerState.targetPage && it.weekMode == (mode == TimetableViewModel.ViewMode.WEEK) &&
                            it.lessons.isNotEmpty() && it.lessons.all { lesson -> lesson.classId == state.selectedClassId }
                    }
                    // Udostępnianie: tekst oglądanego dnia/tygodnia albo plik kalendarza (.ics) z lekcjami na dłuższy okres.
                    var shareMenu by remember { mutableStateOf(false) }
                    Box {
                        IconButton(onClick = { shareMenu = true }, colors = IconButtonDefaults.iconButtonColors(
                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant)) {
                            Icon(Icons.Filled.Share, contentDescription = "Udostępnij plan")
                        }
                        DropdownMenu(expanded = shareMenu, onDismissRequest = { shareMenu = false }) {
                            DropdownMenuItem(
                                text = { Text(if (mode == TimetableViewModel.ViewMode.WEEK) "Tekst planu tygodnia" else "Tekst planu dnia") },
                                leadingIcon = { Icon(Icons.AutoMirrored.Outlined.Notes, contentDescription = null) },
                                enabled = plan != null,
                                onClick = {
                                    shareMenu = false
                                    plan?.let {
                                        val text = if (it.weekMode) TimetableShare.weekText(it.date, it.lessons, shareStyles)
                                            else TimetableShare.text(it.date, it.lessons, shareStyles)
                                        val intent = Intent(Intent.ACTION_SEND).apply {
                                            type = "text/plain"
                                            putExtra(Intent.EXTRA_TEXT, text)
                                        }
                                        shareContext.startActivity(Intent.createChooser(intent,
                                            if (it.weekMode) "Udostępnij plan tygodnia" else "Udostępnij plan dnia"))
                                    }
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Eksport do kalendarza (.ics)") },
                                leadingIcon = { Icon(Icons.Outlined.CalendarMonth, contentDescription = null) },
                                onClick = { shareMenu = false; showCalendarExport = true }
                            )
                        }
                    }
                }

                // Dni/tygodnie jako strony pionowe: przewijasz listę lekcji, a po dojechaniu
                // do końca dalsze przeciąganie przynosi następny dzień (na początku - poprzedni).
                // Strony obok są wyrenderowane z wyprzedzeniem.
                VerticalPager(
                    state = pagerState,
                    beyondViewportPageCount = 1,
                    userScrollEnabled = false,
                    key = { it },
                    modifier = Modifier.fillMaxSize().graphicsLayer { alpha = fade.value }
                ) { page ->
                    val pageModifier = Modifier.fillMaxSize().nestedScroll(edgePaging)
                    when (mode) {
                        TimetableViewModel.ViewMode.DAY -> {
                            val date = TimetableViewModel.dayForPage(base, page)
                            val week by remember(date) { viewModel.week(date.with(DayOfWeek.MONDAY)) }
                                .collectAsStateWithLifecycle(initialValue = null)
                            val monday = date.with(DayOfWeek.MONDAY)
                            val loading = week == null || syncingWeek == monday || state.isRefreshing
                            val pastWeek = TimetableViewModel.isPastWeek(monday, today)
                            val current = page == pagerState.currentPage
                            val lessons = week?.firstOrNull { it.date == date }?.lessons.orEmpty()
                            SideEffect { if (current) visiblePlan = VisiblePlan(page, false, date, lessons) }
                            DayPage(date, date in daysOff, week, clock, loading, pastWeek, pageModifier, noteIndex, editNote) { showDetails(it) }
                        }
                        TimetableViewModel.ViewMode.WEEK -> {
                            val monday = TimetableViewModel.mondayForPage(base, page)
                            val week by remember(monday) { viewModel.week(monday) }.collectAsStateWithLifecycle(initialValue = null)
                            val loading = week == null || syncingWeek == monday || state.isRefreshing
                            val pastWeek = TimetableViewModel.isPastWeek(monday, today)
                            val current = page == pagerState.currentPage
                            val lessons = week.orEmpty().flatMap { it.lessons }
                            SideEffect { if (current) visiblePlan = VisiblePlan(page, true, monday, lessons) }
                            // Dzień do pokazania: startowy albo otwarty z lekcji (jump), nie anchorDate - ten po
                            // przewinięciu tygodnia wskazuje ten sam dzień tygodnia w nowym tygodniu.
                            WeekPage(week, loading, pastWeek, pageModifier, noteIndex, editNote, jump?.day ?: today, jump?.id) { showDetails(it) }
                        }
                    }
                }
            }
        }
    }
}

/** Obie etykiety pozostają w jednym wierszu również przy powiększonej czcionce. */
@Composable
private fun PlanModeSwitch(
    mode: TimetableViewModel.ViewMode, onSelect: (TimetableViewModel.ViewMode) -> Unit, modifier: Modifier
) {
    val colors = MaterialTheme.colorScheme
    val textSize = remember { TextAutoSize.StepBased(minFontSize = 10.sp, maxFontSize = 15.sp, stepSize = 0.5.sp) }
    Row(modifier.selectableGroup().background(colors.surfaceContainerHighest, MaterialTheme.shapes.large)) {
        TimetableViewModel.ViewMode.entries.forEach { option ->
            val selected = option == mode
            Box(
                Modifier.weight(1f).heightIn(min = 48.dp)
                    .clip(MaterialTheme.shapes.large)
                    .selectable(selected, role = Role.Tab, onClick = { onSelect(option) })
                    .padding(4.dp)
                    .then(if (selected) Modifier.background(colors.primary, MaterialTheme.shapes.medium) else Modifier)
                    .padding(horizontal = 2.dp, vertical = 4.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(if (option == TimetableViewModel.ViewMode.DAY) "Dzień" else "Tydzień",
                    style = MaterialTheme.typography.labelLarge, maxLines = 1, autoSize = textSize,
                    color = if (selected) colors.onPrimary else colors.onSurfaceVariant)
            }
        }
    }
}

private data class VisiblePlan(val page: Int, val weekMode: Boolean, val date: LocalDate, val lessons: List<Lesson>)

