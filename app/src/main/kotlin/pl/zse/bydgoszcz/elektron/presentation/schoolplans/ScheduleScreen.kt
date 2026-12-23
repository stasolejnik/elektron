package pl.zse.bydgoszcz.elektron.presentation.schoolplans

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.TextStyle
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import pl.zse.bydgoszcz.elektron.data.remote.sources.zse.SchoolEndpoints
import pl.zse.bydgoszcz.elektron.data.repository.SchoolSchedulesRepository
import pl.zse.bydgoszcz.elektron.domain.model.DateTexts
import pl.zse.bydgoszcz.elektron.domain.model.DayOfWeek
import pl.zse.bydgoszcz.elektron.domain.model.Lesson
import pl.zse.bydgoszcz.elektron.domain.model.LessonClock
import pl.zse.bydgoszcz.elektron.domain.model.LessonGroup
import pl.zse.bydgoszcz.elektron.domain.model.ScheduleLesson
import pl.zse.bydgoszcz.elektron.domain.model.ScheduleSubstitutions
import pl.zse.bydgoszcz.elektron.domain.model.SchoolCalendar
import pl.zse.bydgoszcz.elektron.domain.model.SchoolSchedule
import pl.zse.bydgoszcz.elektron.domain.model.ShortenedLessons
import pl.zse.bydgoszcz.elektron.domain.model.Substitution
import pl.zse.bydgoszcz.elektron.domain.model.SubstitutionDisplay
import pl.zse.bydgoszcz.elektron.domain.util.AppClock
import pl.zse.bydgoszcz.elektron.presentation.common.ElektronScaffold
import pl.zse.bydgoszcz.elektron.presentation.common.LessonNumber
import pl.zse.bydgoszcz.elektron.presentation.common.LocalPersonalization
import pl.zse.bydgoszcz.elektron.presentation.common.LocalTopInset
import pl.zse.bydgoszcz.elektron.presentation.common.PagingButton
import pl.zse.bydgoszcz.elektron.presentation.common.PlanModeSwitch
import pl.zse.bydgoszcz.elektron.presentation.common.SafeUrls
import pl.zse.bydgoszcz.elektron.presentation.common.glass.GlassIcons
import pl.zse.bydgoszcz.elektron.presentation.common.glass.glassGap
import pl.zse.bydgoszcz.elektron.presentation.common.rememberNow
import pl.zse.bydgoszcz.elektron.presentation.common.rememberTitleSize
import pl.zse.bydgoszcz.elektron.presentation.common.screenPadding
import pl.zse.bydgoszcz.elektron.presentation.common.theme.glassBorder
import pl.zse.bydgoszcz.elektron.presentation.timetable.TimetableViewModel
import pl.zse.bydgoszcz.elektron.presentation.timetable.WeekGrid
import pl.zse.bydgoszcz.elektron.presentation.timetable.rememberEdgePagingConnection

// Plan nauczyciela albo sali: nagłówek, Dzień/Tydzień, dni i tygodnie przewijane jak w zakładce Plan.

@Composable
internal fun ScheduleScreen(
    vm: SchoolPlansViewModel, target: ScheduleTarget, weekMode: Boolean, onWeekMode: (Boolean) -> Unit,
    onBack: () -> Unit,
    /** Kolejny plan ze szczegółów lekcji i ten plan z oglądanym dniem (do niego wraca Wstecz). */
    onOpen: (ScheduleTarget, ScheduleTarget) -> Unit
) {
    val id = target.id
    val context = LocalContext.current
    val current by vm.schedule.collectAsStateWithLifecycle()
    val loadedChanges by vm.changes.collectAsStateWithLifecycle()
    val changes = loadedChanges.orEmpty()
    val teachers by vm.teachers.collectAsStateWithLifecycle()
    val rooms by vm.rooms.collectAsStateWithLifecycle()
    val state = current?.takeIf { it.first == id }?.second ?: SchoolPlansViewModel.ScheduleState.Loading
    val kind = SchoolSchedule.kindOf(id)
    val aliases = LocalPersonalization.current.teachers
    val namesById = remember(teachers, aliases) {
        teachers.orEmpty().associate { it.id to (aliases.names[it.name] ?: it.name) }
    }
    val teacherName: (String) -> String? = namesById::get
    val person = teachers?.firstOrNull { it.id == id }
    val alias = person?.let { aliases.names[it.name] }
    val place = rooms?.firstOrNull { it.id == id }
    val title = when {
        person != null -> alias ?: person.name
        place != null -> roomTitle(place.label)
        state is SchoolPlansViewModel.ScheduleState.Ready -> state.loaded.schedule.title
        else -> if (kind == SchoolSchedule.Kind.TEACHER) "Plan nauczyciela" else "Plan sali"
    }
    val subtitle = when {
        person != null -> (person.name.takeIf { alias != null } ?: "Nauczyciel") + " · ${person.code}"
        place != null -> listOfNotNull(place.description?.let(::roomDescription) ?: "Sala", place.guardians?.let { "opiekun: $it" }).joinToString(" · ")
        else -> null
    }
    val ready = state as? SchoolPlansViewModel.ScheduleState.Ready
    val pages = ready?.takeIf { loadedChanges != null }?.let { rememberSchedulePages(it.loaded.schedule, target, changes[AppClock.today()], weekMode) }

    ElektronScaffold(topBar = { PlansTopBar {
        Row(Modifier.fillMaxWidth().padding(start = 4.dp + glassGap(6.dp), end = 4.dp + glassGap(6.dp), top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            GlassIcons { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Wstecz") } }
            Column(Modifier.weight(1f).padding(start = 4.dp + glassGap(6.dp), end = glassGap(8.dp))) {
                // Przy największych literach na małym ekranie tytuł maleje, zamiast się urywać ("Adamc…"). Zwykłe nazwisko
                // zostaje w jednej linii, dwie są na dłuższe własne nazwy.
                val font = MaterialTheme.typography.headlineSmall
                Text(title, style = font, fontWeight = FontWeight.SemiBold, maxLines = if (title.length < 18) 1 else 2,
                    overflow = TextOverflow.Ellipsis, autoSize = rememberTitleSize(font), modifier = Modifier.semantics { heading() })
                subtitle?.let {
                    Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2,
                        overflow = TextOverflow.Ellipsis)
                }
            }
            val refreshing = ready?.refreshing == true || state is SchoolPlansViewModel.ScheduleState.Loading
            GlassIcons {
                IconButton(onClick = { vm.open(id, force = true) }, enabled = !refreshing) {
                    if (refreshing) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                    else Icon(Icons.Filled.Refresh, contentDescription = "Odśwież plan")
                }
                IconButton(onClick = {
                    SafeUrls.open(context, if (kind == SchoolSchedule.Kind.TEACHER) SchoolEndpoints.Timetable.teacherPlan(id) else SchoolEndpoints.Timetable.roomPlan(id))
                }) { Icon(Icons.AutoMirrored.Outlined.OpenInNew, contentDescription = "Otwórz na stronie szkoły") }
            }
        }
        // Dzień / Tydzień i strzałki poprzedni / następny - jak w zakładce Plan.
        if (pages != null) Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 4.dp + glassGap(6.dp), top = 8.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            PlanModeSwitch(weekMode, onWeekMode, Modifier.weight(1f))
            GlassIcons(Modifier.padding(start = glassGap(8.dp)), inset = 0.dp) {
                IconButton(enabled = pages.pager.currentPage > 0, onClick = { pages.turn(-1) }) {
                    Icon(Icons.Filled.KeyboardArrowUp, contentDescription = if (weekMode) "Poprzedni tydzień" else "Poprzedni dzień")
                }
                IconButton(enabled = pages.pager.currentPage < pages.pager.pageCount - 1, onClick = { pages.turn(1) }) {
                    Icon(Icons.Filled.KeyboardArrowDown, contentDescription = if (weekMode) "Następny tydzień" else "Następny dzień")
                }
            }
        }
    } }) { padding ->
        when (state) {
            SchoolPlansViewModel.ScheduleState.Loading -> Box(Modifier.fillMaxSize().padding(padding).padding(top = LocalTopInset.current),
                contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            is SchoolPlansViewModel.ScheduleState.Failed -> Column(
                Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(screenPadding(top = 16.dp, bottom = 16.dp)),
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Nie udało się pobrać planu. ${state.message}", style = MaterialTheme.typography.bodyMedium)
                PagingButton("Spróbuj ponownie", retry = true) { vm.open(id, force = true) }
            }
            is SchoolPlansViewModel.ScheduleState.Ready -> if (pages != null) {
                val loaded = state.loaded
                val schedule = loaded.schedule
                // Szczegóły lekcji (dotknięcie w dniu albo tygodniu): "dzień epoki|numer lekcji".
                var details by rememberSaveable(target.encoded) { mutableStateOf<String?>(null) }
                details?.let { d ->
                    val date = LocalDate.ofEpochDay(d.substringBefore('|').toLong())
                    val number = d.substringAfter('|').toInt()
                    val adjusted = remember(schedule, changes[date]) { schedule.forDay(changes[date]) }
                    if (number !in adjusted.bells) LaunchedEffect(d) { details = null }
                    else ScheduleLessonSheet(adjusted, date, number, owner = place?.label?.let(::roomShort) ?: title, teacherName = teacherName,
                        substitutions = vm::substitutions,
                        onOpen = { other -> details = null; onOpen(ScheduleTarget(other, date), target.copy(seen = date)) }, onDismiss = { details = null })
                }
                val edgePaging = rememberEdgePagingConnection(pages.pager)
                // Dni / tygodnie jako strony pionowe: po dojechaniu do końca listy dalsze przeciągnięcie przynosi następny
                // dzień (na początku - poprzedni), tak samo jak w planie ucznia.
                key(weekMode) {
                    VerticalPager(state = pages.pager, beyondViewportPageCount = 1, userScrollEnabled = false, key = { it },
                        modifier = Modifier.fillMaxSize().padding(padding)) { page ->
                        val pageModifier = Modifier.fillMaxSize().nestedScroll(edgePaging)
                        if (weekMode) {
                            val monday = TimetableViewModel.mondayForPage(pages.base, page)
                            ScheduleWeek(schedule, monday, changes, focusDate = target.date, modifier = pageModifier, onHeading = pages::home,
                                onLesson = { number, d -> details = "${monday.plusDays(d - 1L).toEpochDay()}|$number" })
                        } else {
                            val date = TimetableViewModel.dayForPage(pages.base, page)
                            ScheduleDay(loaded, date, changes[date], focus = target.number?.takeIf { date == target.date }, teacherName = teacherName,
                                substitutions = vm::substitutions, roomLabel = place?.label,
                                onLesson = { number -> details = "${date.toEpochDay()}|$number" }, onHeading = pages::home, modifier = pageModifier)
                        }
                    }
                }
            }
        }
    }
}

/** Dni albo tygodnie planu jako strony. [base] - dzień startowy, od niego liczone są numery stron. */
private class SchedulePages(val base: LocalDate, val week: Boolean, val pager: PagerState, private val scope: CoroutineScope) {
    fun turn(by: Int) { scope.launch { pager.animateScrollToPage((pager.currentPage + by).coerceIn(0, pager.pageCount - 1)) } }
    /** Dotknięcie nagłówka dnia albo tygodnia: powrót do dnia startowego. */
    fun home() {
        scope.launch { pager.animateScrollToPage(if (week) TimetableViewModel.pageForWeek(base, base) else TimetableViewModel.pageForDay(base, base)) }
    }
}

@Composable
private fun rememberSchedulePages(schedule: SchoolSchedule, target: ScheduleTarget, change: ShortenedLessons.Day?, weekMode: Boolean): SchedulePages {
    val today = AppClock.today()
    // Dzień startowy: z wolnych sal albo ze szczegółów lekcji, dziś, a po ostatniej lekcji tego planu - następny dzień
    // nauki (jak w zakładce Plan). Ustalany raz: od niego liczą się numery stron, więc po zmianie informacji szkoły o dzisiejszych
    // godzinach oglądany dzień przeskakiwał o jeden.
    val base = LocalDate.ofEpochDay(rememberSaveable(target.encoded, schedule.id) {
        val lastBell = schedule.forDay(change).bells.values.maxOfOrNull { it.second } ?: LocalTime.MIN.takeIf { schedule.bells.isNotEmpty() }
        (target.date ?: TimetableViewModel.preferredDay(today, AppClock.time(), lastBell)).toEpochDay()
    })
    // Ostatnio oglądany dzień - przełączenie Dzień/Tydzień i powrót z kolejnego planu zostają przy nim.
    var anchor by rememberSaveable(target.encoded) { mutableLongStateOf((target.seen ?: base).toEpochDay()) }
    val scope = rememberCoroutineScope()
    return key(target.encoded, weekMode) {
        val initial = LocalDate.ofEpochDay(anchor)
        val pager = rememberPagerState(if (weekMode) TimetableViewModel.pageForWeek(base, initial) else TimetableViewModel.pageForDay(base, initial)) { TimetableViewModel.PAGE_COUNT }
        LaunchedEffect(pager.settledPage) {
            anchor = (if (weekMode) TimetableViewModel.mondayForPage(base, pager.settledPage).let { m ->
                LocalDate.ofEpochDay(anchor).let { a -> m.plusDays((a.dayOfWeek.value - 1L).coerceIn(0, 4)) } }
                else TimetableViewModel.dayForPage(base, pager.settledPage)).toEpochDay()
        }
        remember(base, pager) { SchedulePages(base, weekMode, pager, scope) }
    }
}

@Composable
private fun ScheduleDay(
    loaded: SchoolSchedulesRepository.Loaded, date: LocalDate, change: ShortenedLessons.Day?, focus: Int?,
    teacherName: (String) -> String?,
    substitutions: (LocalDate) -> Flow<List<Substitution>>,
    roomLabel: String?,
    onLesson: (number: Int) -> Unit, onHeading: () -> Unit, modifier: Modifier
) {
    val schedule = remember(loaded.schedule, change) { loaded.schedule.forDay(change) }
    val day = date.dayOfWeek.value
    // Zastępstwa z tego dnia (wszystkie klasy) - przy lekcjach oddziałów z planu.
    val subs by remember(date) { substitutions(date) }.collectAsStateWithLifecycle(initialValue = emptyList())
    // Plan sali: zastępstwa przeniesione do niej (np. "s. 204") na lekcjach bez planu - jak przy wolnych salach.
    val moved = remember(schedule, subs, roomLabel) {
        if (schedule.kind == SchoolSchedule.Kind.ROOM) ScheduleSubstitutions.movedTo(roomLabel, subs).filter { it.lessonNumber in schedule.bells }.groupBy { it.lessonNumber } else emptyMap()
    }
    val rows = remember(schedule, day, moved) { schedule.rows(day, moved.keys) }
    val now by rememberNow()
    // Święto, przerwa, ferie: strona szkoły ma zwykły plan tygodnia - przygaszony, z powodem w nagłówku.
    val dayOff = SchoolCalendar.dayOff(date)
        .takeIf { SchoolCalendar.enabled }
    val live = dayOff == null && date == now.toLocalDate()
    val listState = rememberLazyListState()
    // Najbliższa lekcja (dla "Za X min"), gdy żadna nie trwa.
    val nextNumber = if (!live) null else {
        val time = now.toLocalTime()
        val numbers = rows.filterIsInstance<SchoolSchedule.Row.Lessons>().map { it.number }
        if (numbers.any { n -> schedule.bells[n]?.let { time >= it.first && time < it.second } == true }) null
        else numbers.firstOrNull { n -> schedule.bells[n]?.let { time < it.first } == true }
    }
    // Otwarte z wolnych sal: przewiń do wyróżnionej lekcji.
    LaunchedEffect(focus, rows) {
        val index = rows.indexOfFirst { row -> focus != null && when (row) {
            is SchoolSchedule.Row.Lessons -> row.number == focus
            is SchoolSchedule.Row.Moved -> row.number == focus
            is SchoolSchedule.Row.Gap -> focus in row.from..row.to
        } }
        if (index >= 0) listState.scrollToItem(index + 1, scrollOffset = -40)
    }
    LazyColumn(modifier, state = listState, contentPadding = screenPadding(horizontal = 12.dp, top = 4.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)) {
        item(key = "summary") {
            val lessons = rows.filterIsInstance<SchoolSchedule.Row.Lessons>()
            val summary = when {
                dayOff != null -> "Dzień wolny · $dayOff"
                lessons.isEmpty() -> "Brak lekcji w tym dniu."
                else -> {
                    val first = schedule.bells[lessons.first().number]?.first
                    val last = schedule.bells[lessons.last().number]?.second
                    lessonsCount(lessons.size) + (if (first != null && last != null) " · ${DateTexts.hours(first, last)}" else "")
                }
            }
            DayHeading(dayTitle(date), listOfNotNull(change?.summary(), summary).joinToString("\n"), onHeading)
        }
        items(rows, key = { row -> when (row) {
            is SchoolSchedule.Row.Lessons -> "l${row.number}"
            is SchoolSchedule.Row.Moved -> "m${row.number}"
            is SchoolSchedule.Row.Gap -> "g${row.from}"
        } }) { row ->
          Box(if (dayOff != null) Modifier.graphicsLayer { alpha = 0.65f } else Modifier) {
            when (row) {
                is SchoolSchedule.Row.Gap -> GapRow(row, schedule, focused = focus != null && focus in row.from..row.to)
                is SchoolSchedule.Row.Moved -> MovedRow(row.number, schedule.bells[row.number], moved[row.number].orEmpty())
                is SchoolSchedule.Row.Lessons -> {
                    val bell = schedule.bells[row.number]
                    val time = now.toLocalTime()
                    val ongoing = live && bell != null && time >= bell.first && time < bell.second
                    // "Za X min" jak w zakładce Plan: najbliższa lekcja, najwyżej 30 min przed nią.
                    val badge = if (live && bell != null && row.number == nextNumber) {
                        LessonClock.minutesCeil(time, bell.first).takeIf { it in 1..30 }?.let { "Za $it min" }
                    } else null
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        row.lessons.forEach { lesson ->
                            LessonRow(lesson, bell, if (ongoing) time else null, badge, focused = focus == row.number, kind = schedule.kind,
                                changes = ScheduleSubstitutions.forLesson(lesson, subs),
                                teacherName = teacherName, onClick = { onLesson(row.number) })
                        }
                    }
                }
            }
          }
        }
        item(key = "footer") { ScheduleFooter(loaded) }
    }
}

/** Lekcja bez planu sali, na którą zastępstwo przenosi zajęcia (karta w kolorze zastępstw, jak w zakładce Plan). */
@Composable
private fun MovedRow(number: Int, bell: Pair<LocalTime, LocalTime>?, subs: List<Substitution>) {
    val colors = MaterialTheme.colorScheme
    Card(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = colors.tertiaryContainer, contentColor = colors.onTertiaryContainer),
        border = glassBorder()) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            LessonNumber(number, substitution = true)
            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                Text("Zastępstwo w tej sali", style = MaterialTheme.typography.titleMedium)
                subs.forEach { sub ->
                    Text(listOfNotNull(classOf(sub), SubstitutionDisplay.headline(sub, infoFirst = true)).joinToString(" · "),
                        style = MaterialTheme.typography.bodyMedium, color = colors.onTertiaryContainer.copy(alpha = 0.8f))
                }
            }
            bell?.let { Text(bellText(it), style = MaterialTheme.typography.labelMedium, color = colors.onTertiaryContainer.copy(alpha = 0.8f),
                modifier = Modifier.align(Alignment.Top).padding(start = 8.dp, top = 2.dp)) }
        }
    }
}

/** Nagłówek strony dnia / tygodnia: data i podsumowanie; dotknięcie wraca do dnia startowego (jak tytuł w zakładce Plan). */
@Composable
private fun DayHeading(title: String, summary: String?, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.small).clickable(onClickLabel = "Wróć do dnia startowego", onClick = onClick)
        .padding(start = 4.dp, top = 4.dp, bottom = 4.dp)) {
        Text(title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() })
        summary?.let { Text(it, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
}

private val dayMonth = java.time.format.DateTimeFormatter.ofPattern("d MMMM", PL)

private fun dayTitle(date: LocalDate): String =
    date.dayOfWeek.getDisplayName(TextStyle.FULL, PL).replaceFirstChar { it.titlecase(PL) } + ", " + date.format(dayMonth)

/** Okienko w planie: lekcje bez zajęć między innymi lekcjami; wyróżnione, gdy to lekcja z wolnych sal. */
@Composable
private fun GapRow(gap: SchoolSchedule.Row.Gap, schedule: SchoolSchedule, focused: Boolean) {
    val colors = MaterialTheme.colorScheme
    val from = schedule.bells[gap.from]?.first
    val to = schedule.bells[gap.to]?.second
    val label = if (schedule.kind == SchoolSchedule.Kind.ROOM) "Sala wolna" else "Okienko"
    Surface(
        shape = MaterialTheme.shapes.large,
        color = if (focused) colors.secondaryContainer else Color.Transparent,
        border = if (focused) glassBorder() else BorderStroke(1.dp, colors.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(Modifier.padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(if (gap.from == gap.to) "${gap.from}" else "${gap.from}-${gap.to}", style = MaterialTheme.typography.titleSmall,
                color = if (focused) colors.onSecondaryContainer else colors.onSurfaceVariant, modifier = Modifier.widthIn(min = 28.dp))
            Text(label, style = MaterialTheme.typography.bodyMedium, fontWeight = if (focused) FontWeight.SemiBold else null,
                color = if (focused) colors.onSecondaryContainer else colors.onSurfaceVariant, modifier = Modifier.weight(1f).padding(start = 8.dp))
            if (from != null && to != null) Text(DateTexts.hours(from, to), style = MaterialTheme.typography.bodyMedium,
                color = if (focused) colors.onSecondaryContainer else colors.onSurfaceVariant)
        }
    }
}

/** Siatka tygodnia (ta sama co w zakładce Plan) z przedmiotem i oddziałem w kafelku; dotknięcie otwiera salę albo nauczyciela. */
@Composable
private fun ScheduleWeek(
    schedule: SchoolSchedule, monday: LocalDate, changes: Map<LocalDate, ShortenedLessons.Day>, focusDate: LocalDate?, modifier: Modifier, onHeading: () -> Unit,
    onLesson: (number: Int, day: Int) -> Unit
) {
    val week = remember(schedule, monday, changes) { weekColumns(schedule, monday, changes) }
    Column(modifier.padding(top = 4.dp + LocalTopInset.current)) {
        Box(Modifier.padding(horizontal = 12.dp)) {
            DayHeading("Tydzień", "${monday.format(DM)} - ${monday.plusDays(4).format(DM)}", onHeading)
        }
        WeekGrid(
            week, Modifier.fillMaxSize(), notes = emptyMap(), onNote = {},
            onLessonClick = { lesson -> onLesson(lesson.number, lesson.dayOfWeek.isoNumber) },
            focusedDay = focusDate?.takeIf { it >= monday && it <= monday.plusDays(4) }, ownPlan = false
        )
    }
}

/** Plan nauczyciela / sali jako kolumny siatki tygodnia: lekcje w tym samym czasie - jedna lekcja z kilkoma grupami. */
internal fun weekColumns(schedule: SchoolSchedule, monday: LocalDate, changes: Map<LocalDate, ShortenedLessons.Day> = emptyMap()): List<TimetableViewModel.DayColumn> =
    (1..5).map { d ->
        val date = monday.plusDays(d - 1L)
        val adjusted = schedule.forDay(changes[date])
        val lessons = adjusted.day(d).groupBy { it.number }.mapNotNull { (number, same) ->
            val bell = adjusted.bells[number] ?: return@mapNotNull null
            Lesson(
                id = "${schedule.id}|$d|$number", classId = schedule.id, className = "", date = date,
                dayOfWeek = DayOfWeek.fromIso(d)!!, number = number,
                timeFrom = bell.first, timeTo = bell.second,
                groups = same.map { l ->
                    val tile = listOfNotNull(l.subject, l.classes.joinToString(", ").ifEmpty { null }).joinToString(" · ").ifEmpty { "Lekcja" }
                    LessonGroup(tile, l.teacher, null, null, l.room, null, null, null)
                },
                note = null, substitution = null
            )
        }.sortedBy { it.number }
        TimetableViewModel.DayColumn(date, date.dayOfWeek, lessons)
    }

/**
 * Lekcja w planie nauczyciela / sali - wygląd jak w zakładce Plan: karta, numer w kolorze akcentu, trwająca lekcja
 * z obramowaniem, "zostało X min" i paskiem postępu ([now] - bieżąca godzina, gdy lekcja trwa), [badge] - "Za X min".
 */
@Composable
private fun LessonRow(
    lesson: ScheduleLesson, bell: Pair<LocalTime, LocalTime>?, now: LocalTime?, badge: String?, focused: Boolean,
    kind: SchoolSchedule.Kind, changes: List<Substitution> = emptyList(),
    teacherName: (String) -> String?, onClick: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val large = LocalDensity.current.fontScale >= 1.3f
    val ongoing = now != null && bell != null
    // Druga linia: oddziały i sala (plan nauczyciela) albo oddziały i nauczyciel (plan sali), jak sala i nauczyciel
    // w zakładce Plan. Dotknięcie karty - szczegóły lekcji. Nauczyciel jak w Planie: inicjał sklejony z nazwiskiem.
    val linkText = if (kind == SchoolSchedule.Kind.TEACHER) lesson.room?.let(::roomShort)
        else lesson.teacher?.let { code -> lesson.teacherId?.let(teacherName)?.replace(INITIAL_SPACE, "$1\u00A0") ?: code }
    val open = Modifier.clickable(onClickLabel = "Szczegóły lekcji", onClick = onClick)
    // Zastępstwo: karta w kolorze zastępstw (jak w zakładce Plan); wyróżnienia w kolorze tekstu karty.
    val changed = changes.isNotEmpty()
    val bg = when { changed -> colors.tertiaryContainer; focused -> colors.secondaryContainer; else -> colors.surfaceContainerHighest }
    val fg = if (changed) colors.onTertiaryContainer else colors.onSurface
    val subtle = if (changed) colors.onTertiaryContainer.copy(alpha = 0.8f) else colors.onSurfaceVariant
    val emphasis = if (changed) colors.onTertiaryContainer else colors.primary
    Card(
        modifier = Modifier.fillMaxWidth().clip(MaterialTheme.shapes.large).then(open).semantics(mergeDescendants = true) {},
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = bg, contentColor = fg),
        border = if (ongoing) BorderStroke(1.5.dp, emphasis) else glassBorder()
    ) {
        Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 14.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically) {
            LessonNumber(lesson.number, current = ongoing, substitution = changed)
            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                Text(lesson.subject ?: "Lekcja", style = MaterialTheme.typography.titleMedium, maxLines = 2,
                    overflow = TextOverflow.Ellipsis)
                val line = buildAnnotatedString {
                    val classes = lesson.classes.joinToString(", ")
                    if (classes.isNotEmpty()) append(classes)
                    if (linkText != null) {
                        if (classes.isNotEmpty()) append(" · ")
                        append(linkText)
                    }
                }
                if (line.isNotEmpty()) Text(line, style = MaterialTheme.typography.bodyMedium, color = subtle,
                    maxLines = if (large) 3 else 2, overflow = TextOverflow.Ellipsis)
                // Zastępstwo w tym oddziale na tej lekcji - karta w kolorze zastępstw, jak w zakładce Plan.
                changes.forEach { sub ->
                    Text("Zmiana: " + listOfNotNull(classOf(sub).takeIf { lesson.classes.size > 1 }, SubstitutionDisplay.headline(sub, infoFirst = true),
                        SubstitutionDisplay.place(sub, infoFirst = true)).joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium, color = fg,
                        maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                badge?.let { Text(it, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, color = emphasis,
                    modifier = Modifier.padding(top = 2.dp)) }
                // Duża czcionka: godziny pod treścią zamiast w kolumnie obok (jak w zakładce Plan).
                if (large) bell?.let { Times(it, now, Alignment.Start, Modifier.padding(top = 2.dp), subtle, emphasis) }
            }
            if (!large) bell?.let { Times(it, now, Alignment.End, Modifier.align(Alignment.Top).widthIn(min = 52.dp).padding(start = 8.dp, top = 2.dp), subtle, emphasis) }
        }
        if (now != null && bell != null) {
            LinearProgressIndicator(
                progress = { LessonClock.progress(bell.first, bell.second, now) },
                modifier = Modifier.fillMaxWidth().height(4.dp),
                color = emphasis, trackColor = emphasis.copy(alpha = 0.15f),
                drawStopIndicator = {}, gapSize = 0.dp
            )
        }
    }
}

/** Godziny lekcji i - gdy trwa - "zostało X min" (jak w zakładce Plan). */
@Composable
private fun Times(bell: Pair<LocalTime, LocalTime>, now: LocalTime?, alignment: Alignment.Horizontal, modifier: Modifier,
    timeColor: Color, emphasis: Color) {
    Column(modifier, horizontalAlignment = alignment) {
        Text(bellText(bell), style = MaterialTheme.typography.labelMedium, maxLines = 1, softWrap = false, color = timeColor)
        if (now != null) Text("zostało ${LessonClock.minutesCeil(now, bell.second)} min", style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false, color = emphasis,
            modifier = Modifier.padding(top = 2.dp))
    }
}

@Composable
private fun ScheduleFooter(loaded: SchoolSchedulesRepository.Loaded) {
    val lines = buildList {
        loaded.schedule.validFrom?.let { add("Obowiązuje od $it") }
        add("Pobrano ${fetched(loaded.fetchedAt)}")
        if (loaded.pageChanged) add("Strona szkoły zmieniła wygląd - zapisany plan")
        else if (loaded.offline) add("Bez połączenia - zapisany plan")
    }
    Text(lines.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 8.dp))
}
