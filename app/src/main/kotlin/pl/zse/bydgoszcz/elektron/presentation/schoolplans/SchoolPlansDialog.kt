package pl.zse.bydgoszcz.elektron.presentation.schoolplans

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import kotlinx.coroutines.launch
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import pl.zse.bydgoszcz.elektron.data.remote.sources.zse.SchoolEndpoints
import pl.zse.bydgoszcz.elektron.domain.model.FreeRooms
import pl.zse.bydgoszcz.elektron.domain.model.LessonClock
import pl.zse.bydgoszcz.elektron.domain.model.Rooms
import pl.zse.bydgoszcz.elektron.domain.model.ScheduleSubstitutions
import pl.zse.bydgoszcz.elektron.domain.model.SubstitutionDisplay
import pl.zse.bydgoszcz.elektron.domain.model.SchoolSchedule
import pl.zse.bydgoszcz.elektron.domain.model.ScheduleLesson
import pl.zse.bydgoszcz.elektron.domain.util.AppClock
import pl.zse.bydgoszcz.elektron.presentation.common.EdgeToEdgeDialogWindow
import pl.zse.bydgoszcz.elektron.presentation.common.SafeUrls
import pl.zse.bydgoszcz.elektron.presentation.common.rememberNow
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

private val PL: Locale = Locale.forLanguageTag("pl-PL")
private val HM: DateTimeFormatter = DateTimeFormatter.ofPattern("H:mm")

/**
 * Plany szkoły: nauczyciele, sale i wolne sale, w pełnoekranowym oknie nad planem. [initialId] - od razu plan
 * nauczyciela albo sali (z szczegółów lekcji), [initialTab] - zakładka listy. Wstecz cofa do poprzedniego planu,
 * potem do list, na końcu zamyka okno.
 */
@Composable
fun SchoolPlansDialog(initialId: String? = null, initialTab: Int = 0, onDismiss: () -> Unit) {
    val vm: SchoolPlansViewModel = hiltViewModel()
    // Otwarte plany jako "id|dzień|lekcja" (dzień i lekcja - z wolnych sal: ten dzień i wyróżniona lekcja).
    var stack by rememberSaveable { mutableStateOf(listOfNotNull(initialId)) }
    var tab by rememberSaveable { mutableIntStateOf(initialTab) }
    // Dzień albo tydzień - wspólne dla kolejnych planów (jak w zakładce Plan).
    var weekMode by rememberSaveable { mutableStateOf(false) }
    val opened = stack.lastOrNull()?.let(::ScheduleTarget)
    LaunchedEffect(opened?.id) { if (opened != null) vm.open(opened.id) else vm.close() }
    // Otwarte ze szczegółów lekcji: Wstecz z pierwszego planu wraca do lekcji, nie do list.
    fun back() { if (stack.size > 1 || (stack.size == 1 && initialId == null)) stack = stack.dropLast(1) else onDismiss() }
    fun push(target: ScheduleTarget) {
        if (target.id != opened?.id || target.date != opened.date) stack = (stack + target.encoded).takeLast(MAX_STACK)
    }

    val navBottom = with(LocalDensity.current) { WindowInsets.navigationBars.getBottom(this).toDp() }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(
        usePlatformDefaultWidth = false, decorFitsSystemWindows = false, dismissOnBackPress = false)) {
        EdgeToEdgeDialogWindow()
        BackHandler { back() }
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
          // Tablet i poziomo: treść wyśrodkowana, nie na całą szerokość.
          Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            Column(Modifier.widthIn(max = pl.zse.bydgoszcz.elektron.presentation.common.MAX_CONTENT_WIDTH).fillMaxSize()
                .statusBarsPadding().displayCutoutPadding().padding(bottom = navBottom)) {
                if (opened == null) Lists(vm, tab, onTab = { tab = it }, onOpen = ::push, onClose = onDismiss)
                else ScheduleScreen(vm, opened, weekMode, onWeekMode = { weekMode = it }, onBack = ::back, onOpen = ::push)
            }
          }
        }
    }
}

/** Plan do pokazania: id ("n12", "s65"), opcjonalnie dzień (z wolnych sal) i lekcja do wyróżnienia. */
internal data class ScheduleTarget(val id: String, val date: LocalDate? = null, val number: Int? = null) {
    constructor(encoded: String) : this(encoded.substringBefore('|'),
        encoded.split('|').getOrNull(1)?.toLongOrNull()?.let(LocalDate::ofEpochDay), encoded.split('|').getOrNull(2)?.toIntOrNull())
    val encoded: String get() = listOf(id, date?.toEpochDay()?.toString().orEmpty(), number?.toString().orEmpty()).joinToString("|")
}

private const val MAX_STACK = 12

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Lists(vm: SchoolPlansViewModel, tab: Int, onTab: (Int) -> Unit, onOpen: (ScheduleTarget) -> Unit, onClose: () -> Unit) {
    // Nagłówek jak na innych ekranach aplikacji (duży tytuł), zamknięcie po lewej.
    Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 16.dp, top = 8.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onClose) { Icon(Icons.Filled.Close, contentDescription = "Zamknij") }
        Text("Plany szkoły", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(start = 4.dp).semantics { heading() })
    }
    AdaptiveTabs(tab) {
        listOf("Nauczyciele", "Sale", "Wolne sale").forEachIndexed { index, title ->
            Tab(selected = tab == index, onClick = { onTab(index) }, text = { Text(title, maxLines = 1) })
        }
    }
    when (tab) {
        0 -> {
            val teachers by vm.teachers.collectAsStateWithLifecycle()
            SearchList(teachers, "Szukaj nauczyciela (nazwisko albo skrót)", "Brak listy nauczycieli. Odśwież plan lekcji, gdy będzie internet.",
                matches = { p, q -> searchable(p.name).contains(q) || searchable(p.code).contains(q) }, key = { it.id },
                section = { it.sortKey.firstOrNull()?.uppercaseChar()?.toString() ?: "#" }) { p ->
                PlanItemCard(lead = p.code, title = p.name, onClickLabel = "Pokaż plan nauczyciela") { onOpen(ScheduleTarget(p.id)) }
            }
        }
        1 -> {
            val rooms by vm.rooms.collectAsStateWithLifecycle()
            SearchList(rooms, "Szukaj sali (numer albo przedmiot)", "Brak listy sal. Odśwież plan lekcji, gdy będzie internet.",
                matches = { r, q -> searchable(r.label).contains(q) || searchable(r.description.orEmpty()).contains(q) }, key = { it.id }) { r ->
                PlanItemCard(lead = r.label, title = roomDescription(r.description), subtitle = r.guardians?.let { "opiekun: $it" },
                    onClickLabel = "Pokaż plan sali") { onOpen(ScheduleTarget(r.id)) }
            }
        }
        else -> FreeRoomsTab(vm, onOpen)
    }
}

/** Tekst do wyszukiwania: małe litery bez polskich znaków ("Ślęzak" znajduje się po "slezak"). */
internal fun searchable(text: String): String =
    java.text.Normalizer.normalize(text.lowercase().replace('ł', 'l'), java.text.Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "")

/** Opis sali z wielkiej litery ("niemiecki" -> "Niemiecki"); bez opisu - "Sala". */
private fun roomDescription(description: String?): String =
    description?.replace('_', ' ')?.replaceFirstChar { it.uppercase() } ?: "Sala"

/**
 * Pozycja list (nauczyciel, sala, wolna sala) w stylu lekcji z zakładki Plan: karta, po lewej skrót nauczyciela
 * albo numer sali w kolorze akcentu, obok nazwa i opis, po prawej dodatkowa informacja i strzałka.
 */
@Composable
private fun PlanItemCard(
    lead: String, title: String, subtitle: String? = null, trailing: String? = null,
    onClickLabel: String, onClick: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val large = LocalDensity.current.fontScale >= 1.5f
    Card(
        modifier = Modifier.fillMaxWidth().clip(MaterialTheme.shapes.large)
            .clickable(onClickLabel = onClickLabel, onClick = onClick).semantics(mergeDescendants = true) {},
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = colors.surfaceContainerHighest)
    ) {
        Row(Modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(lead, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = colors.primary,
                maxLines = 1, modifier = Modifier.widthIn(min = 44.dp))
            Column(Modifier.weight(1f).padding(start = 8.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                val lines = listOfNotNull(subtitle, trailing?.takeIf { large })
                lines.forEach { Text(it, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis) }
            }
            if (!large) trailing?.let {
                Text(it, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant, modifier = Modifier.padding(start = 8.dp))
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = colors.onSurfaceVariant,
                modifier = Modifier.padding(start = 4.dp))
        }
    }
}

/** Zakładki na całą szerokość; przy dużej czcionce (od 150%) przewijane, żeby nazwy się nie ucinały. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AdaptiveTabs(selected: Int, tabs: @Composable () -> Unit) {
    if (LocalDensity.current.fontScale >= 1.5f) PrimaryScrollableTabRow(selectedTabIndex = selected, edgePadding = 8.dp, tabs = tabs)
    else PrimaryTabRow(selectedTabIndex = selected, tabs = tabs)
}

/** "104" -> "Sala 104"; nazwy własne ("Hala2", "pc2") bez dopisku. */
private fun roomTitle(label: String): String = if (label.firstOrNull()?.isDigit() == true) "Sala $label" else label

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun <T> SearchList(
    items: List<T>?, hint: String, empty: String, matches: (T, String) -> Boolean, key: (T) -> Any,
    /** Nagłówki sekcji (np. pierwsza litera nazwiska); null - bez sekcji. */
    section: ((T) -> String)? = null,
    row: @Composable (T) -> Unit
) {
    var query by rememberSaveable { mutableStateOf("") }
    val colors = MaterialTheme.colorScheme
    TextField(
        value = query, onValueChange = { query = it },
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 12.dp),
        placeholder = { Text(hint, maxLines = 1, overflow = TextOverflow.Ellipsis) }, singleLine = true,
        leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
        trailingIcon = if (query.isNotEmpty()) ({
            IconButton(onClick = { query = "" }) { Icon(Icons.Filled.Close, contentDescription = "Wyczyść") }
        }) else null,
        shape = RoundedCornerShape(28.dp),
        colors = TextFieldDefaults.colors(
            focusedContainerColor = colors.surfaceContainerHigh, unfocusedContainerColor = colors.surfaceContainerHigh,
            focusedIndicatorColor = androidx.compose.ui.graphics.Color.Transparent,
            unfocusedIndicatorColor = androidx.compose.ui.graphics.Color.Transparent
        ),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search)
    )
    when {
        items == null -> Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        items.isEmpty() -> Message(empty)
        else -> {
            val q = searchable(query.trim())
            val shown = remember(items, q) { if (q.isEmpty()) items else items.filter { matches(it, q) } }
            if (shown.isEmpty()) Message("Nic nie pasuje do „${query.trim()}”.")
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (section == null || q.isNotEmpty()) items(shown, key = key) { row(it) }
                else shown.groupBy(section).forEach { (letter, group) ->
                    stickyHeader(key = "s_$letter") {
                        Text(letter, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = colors.primary,
                            modifier = Modifier.fillMaxWidth().background(colors.background).padding(start = 4.dp, top = 6.dp, bottom = 2.dp)
                                .semantics { heading() })
                    }
                    items(group, key = key) { row(it) }
                }
            }
        }
    }
}

@Composable
private fun Message(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp))
}

// ---------------------------------------------------------------- Plan nauczyciela / sali

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ScheduleScreen(
    vm: SchoolPlansViewModel, target: ScheduleTarget, weekMode: Boolean, onWeekMode: (Boolean) -> Unit,
    onBack: () -> Unit, onOpen: (ScheduleTarget) -> Unit
) {
    val id = target.id
    val context = LocalContext.current
    val current by vm.schedule.collectAsStateWithLifecycle()
    val teachers by vm.teachers.collectAsStateWithLifecycle()
    val rooms by vm.rooms.collectAsStateWithLifecycle()
    val state = current?.takeIf { it.first == id }?.second ?: SchoolPlansViewModel.ScheduleState.Loading
    val kind = SchoolSchedule.kindOf(id)
    val person = teachers?.firstOrNull { it.id == id }
    val place = rooms?.firstOrNull { it.id == id }
    val title = when {
        person != null -> person.name
        place != null -> roomTitle(place.label)
        state is SchoolPlansViewModel.ScheduleState.Ready -> state.loaded.schedule.title
        else -> if (kind == SchoolSchedule.Kind.TEACHER) "Plan nauczyciela" else "Plan sali"
    }
    val subtitle = when {
        person != null -> "Nauczyciel · ${person.code}"
        place != null -> listOfNotNull(place.description?.let(::roomDescription) ?: "Sala", place.guardians?.let { "opiekun: $it" }).joinToString(" · ")
        else -> null
    }

    Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Wstecz") }
        Column(Modifier.weight(1f).padding(start = 4.dp)) {
            Text(title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold, maxLines = 2,
                overflow = TextOverflow.Ellipsis, modifier = Modifier.semantics { heading() })
            subtitle?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2) }
        }
        val refreshing = (state as? SchoolPlansViewModel.ScheduleState.Ready)?.refreshing == true || state is SchoolPlansViewModel.ScheduleState.Loading
        IconButton(onClick = { vm.open(id, force = true) }, enabled = !refreshing) {
            if (refreshing) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
            else Icon(Icons.Filled.Refresh, contentDescription = "Odśwież plan")
        }
        IconButton(onClick = {
            SafeUrls.open(context, if (kind == SchoolSchedule.Kind.TEACHER) SchoolEndpoints.Timetable.teacherPlan(id) else SchoolEndpoints.Timetable.roomPlan(id))
        }) { Icon(Icons.AutoMirrored.Outlined.OpenInNew, contentDescription = "Otwórz na stronie szkoły") }
    }

    val today = AppClock.today()
    when (state) {
        SchoolPlansViewModel.ScheduleState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        is SchoolPlansViewModel.ScheduleState.Failed -> Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Nie udało się pobrać planu. ${state.message}", style = MaterialTheme.typography.bodyMedium)
            TextButton(onClick = { vm.open(id, force = true) }) { Text("Spróbuj ponownie") }
        }
        is SchoolPlansViewModel.ScheduleState.Ready -> {
            val loaded = state.loaded
            val schedule = loaded.schedule
            val teacherName: (String) -> String? = { tid -> teachers?.firstOrNull { it.id == tid }?.name }
            // Dzień startowy: z wolnych sal, dziś, a po ostatniej lekcji tego planu - następny dzień nauki (jak w zakładce Plan).
            val base = remember(target.encoded, schedule.id) {
                target.date ?: pl.zse.bydgoszcz.elektron.presentation.timetable.TimetableViewModel.nextSchoolDay(today).let { d ->
                    val lastBell = schedule.bells.values.maxOfOrNull { it.second }
                    if (d == today && lastBell != null && AppClock.time() >= lastBell) pl.zse.bydgoszcz.elektron.presentation.timetable.TimetableViewModel.nextSchoolDay(d.plusDays(1)) else d
                }
            }
            // Ostatnio oglądany dzień - przełączenie Dzień/Tydzień zostaje przy nim.
            var anchor by rememberSaveable(target.encoded) { mutableLongStateOf(base.toEpochDay()) }
            // Szczegóły lekcji (dotknięcie w dniu albo tygodniu): "dzień epoki|numer lekcji".
            var details by rememberSaveable(target.encoded) { mutableStateOf<String?>(null) }
            details?.let { d ->
                val date = LocalDate.ofEpochDay(d.substringBefore('|').toLong())
                val number = d.substringAfter('|').toInt()
                ScheduleLessonSheet(schedule, date, number, owner = place?.label?.let(::roomShort) ?: person?.name ?: title, teacherName = teacherName,
                    substitutions = vm::substitutions,
                    onOpen = { other -> details = null; onOpen(ScheduleTarget(other)) }, onDismiss = { details = null })
            }
            key(weekMode) {
                val initial = if (weekMode) pl.zse.bydgoszcz.elektron.presentation.timetable.TimetableViewModel.pageForWeek(base, LocalDate.ofEpochDay(anchor))
                    else pl.zse.bydgoszcz.elektron.presentation.timetable.TimetableViewModel.pageForDay(base, LocalDate.ofEpochDay(anchor))
                val pager = rememberPagerState(initialPage = initial) { pl.zse.bydgoszcz.elektron.presentation.timetable.TimetableViewModel.PAGE_COUNT }
                val scope = rememberCoroutineScope()
                LaunchedEffect(pager.settledPage) {
                    anchor = (if (weekMode) pl.zse.bydgoszcz.elektron.presentation.timetable.TimetableViewModel.mondayForPage(base, pager.settledPage).let { m ->
                        LocalDate.ofEpochDay(anchor).let { a -> m.plusDays((a.dayOfWeek.value - 1L).coerceIn(0, 4)) } }
                        else pl.zse.bydgoszcz.elektron.presentation.timetable.TimetableViewModel.dayForPage(base, pager.settledPage)).toEpochDay()
                }
                // Dzień / Tydzień i strzałki poprzedni / następny - jak w zakładce Plan.
                Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    SingleChoiceSegmentedButtonRow(Modifier.weight(1f)) {
                        SegmentedButton(selected = !weekMode, onClick = { onWeekMode(false) }, shape = SegmentedButtonDefaults.itemShape(0, 2)) { Text("Dzień") }
                        SegmentedButton(selected = weekMode, onClick = { onWeekMode(true) }, shape = SegmentedButtonDefaults.itemShape(1, 2)) { Text("Tydzień") }
                    }
                    IconButton(onClick = { scope.launch { pager.animateScrollToPage(pager.currentPage - 1) } }) {
                        Icon(Icons.Filled.KeyboardArrowUp, contentDescription = if (weekMode) "Poprzedni tydzień" else "Poprzedni dzień")
                    }
                    IconButton(onClick = { scope.launch { pager.animateScrollToPage(pager.currentPage + 1) } }) {
                        Icon(Icons.Filled.KeyboardArrowDown, contentDescription = if (weekMode) "Następny tydzień" else "Następny dzień")
                    }
                }
                val home: () -> Unit = { scope.launch { pager.animateScrollToPage(
                    if (weekMode) pl.zse.bydgoszcz.elektron.presentation.timetable.TimetableViewModel.pageForWeek(base, base) else pl.zse.bydgoszcz.elektron.presentation.timetable.TimetableViewModel.pageForDay(base, base)) } }
                val edgePaging = pl.zse.bydgoszcz.elektron.presentation.timetable.rememberEdgePagingConnection(pager)
                // Dni / tygodnie jako strony pionowe: po dojechaniu do końca listy dalsze przeciągnięcie przynosi następny
                // dzień (na początku - poprzedni), tak samo jak w planie ucznia.
                VerticalPager(state = pager, beyondViewportPageCount = 1, userScrollEnabled = false, key = { it },
                    modifier = Modifier.fillMaxSize()) { page ->
                    val pageModifier = Modifier.fillMaxSize().nestedScroll(edgePaging)
                    if (weekMode) {
                        val monday = pl.zse.bydgoszcz.elektron.presentation.timetable.TimetableViewModel.mondayForPage(base, page)
                        ScheduleWeek(schedule, monday, focusDate = target.date, modifier = pageModifier, onHeading = home,
                            onLesson = { number, d -> details = "${monday.plusDays(d - 1L).toEpochDay()}|$number" })
                    } else {
                        val date = pl.zse.bydgoszcz.elektron.presentation.timetable.TimetableViewModel.dayForPage(base, page)
                        ScheduleDay(loaded, date, focus = target.number?.takeIf { date == target.date }, teacherName = teacherName,
                            substitutions = vm::substitutions, roomLabel = place?.label,
                            onLesson = { number -> details = "${date.toEpochDay()}|$number" }, onHeading = home, modifier = pageModifier)
                    }
                }
            }
        }
    }
}

@Composable
private fun ScheduleDay(
    loaded: pl.zse.bydgoszcz.elektron.data.repository.SchoolSchedulesRepository.Loaded, date: LocalDate, focus: Int?,
    teacherName: (String) -> String?,
    substitutions: (LocalDate) -> kotlinx.coroutines.flow.Flow<List<pl.zse.bydgoszcz.elektron.domain.model.Substitution>>,
    roomLabel: String?,
    onLesson: (number: Int) -> Unit, onHeading: () -> Unit, modifier: Modifier
) {
    val schedule = loaded.schedule
    val day = date.dayOfWeek.value
    // Zastępstwa z tego dnia (wszystkie klasy) - przy lekcjach oddziałów z planu.
    val subs by remember(date) { substitutions(date) }.collectAsStateWithLifecycle(initialValue = emptyList())
    // Plan sali: zastępstwa przeniesione do niej (np. "s. 204") na lekcjach bez planu - jak przy wolnych salach.
    val moved = remember(subs, roomLabel) {
        if (schedule.kind == SchoolSchedule.Kind.ROOM) ScheduleSubstitutions.movedTo(roomLabel, subs).groupBy { it.lessonNumber } else emptyMap()
    }
    val rows = remember(schedule, day, moved) { schedule.rows(day, moved.keys) }
    val now by rememberNow()
    // Święto, przerwa, ferie: strona szkoły ma zwykły plan tygodnia - przygaszony, z powodem w nagłówku.
    val dayOff = pl.zse.bydgoszcz.elektron.domain.model.SchoolCalendar.dayOff(date)
        .takeIf { pl.zse.bydgoszcz.elektron.domain.model.SchoolCalendar.enabled }
    val live = dayOff == null && date == now.toLocalDate()
    val listState = androidx.compose.foundation.lazy.rememberLazyListState()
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
    LazyColumn(modifier, state = listState, contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)) {
        item(key = "summary") {
            val lessons = rows.filterIsInstance<SchoolSchedule.Row.Lessons>()
            val summary = when {
                dayOff != null -> "Dzień wolny · $dayOff"
                lessons.isEmpty() -> "Brak lekcji w tym dniu."
                else -> {
                    val first = schedule.bells[lessons.first().number]?.first
                    val last = schedule.bells[lessons.last().number]?.second
                    lessonsCount(lessons.size) + (if (first != null && last != null) " · ${first.format(HM)}–${last.format(HM)}" else "")
                }
            }
            DayHeading(dayTitle(date), summary, onHeading)
        }
        items(rows, key = { row -> when (row) {
            is SchoolSchedule.Row.Lessons -> "l${row.number}"
            is SchoolSchedule.Row.Moved -> "m${row.number}"
            is SchoolSchedule.Row.Gap -> "g${row.from}"
        } }) { row ->
          Box(if (dayOff != null) Modifier.graphicsLayer { alpha = 0.5f } else Modifier) {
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
private fun MovedRow(number: Int, bell: Pair<LocalTime, LocalTime>?, subs: List<pl.zse.bydgoszcz.elektron.domain.model.Substitution>) {
    val colors = MaterialTheme.colorScheme
    Card(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = colors.tertiaryContainer, contentColor = colors.onTertiaryContainer)) {
        Row(Modifier.padding(horizontal = 14.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("$number", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.widthIn(min = 28.dp))
            Column(Modifier.weight(1f).padding(start = 8.dp)) {
                Text("Zastępstwo w tej sali", style = MaterialTheme.typography.titleMedium)
                subs.forEach { sub ->
                    Text(listOfNotNull(classOf(sub), SubstitutionDisplay.headline(sub, infoFirst = true)).joinToString(" · "),
                        style = MaterialTheme.typography.bodyMedium, color = colors.onTertiaryContainer.copy(alpha = 0.8f))
                }
            }
            bell?.let { Text(bellText(it), style = MaterialTheme.typography.bodyMedium, color = colors.onTertiaryContainer.copy(alpha = 0.8f),
                modifier = Modifier.padding(start = 8.dp)) }
        }
    }
}

/** Nagłówek strony dnia / tygodnia: data i podsumowanie; dotknięcie wraca do dnia startowego (jak tytuł w zakładce Plan). */
@Composable
private fun DayHeading(title: String, summary: String?, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.small).clickable(onClickLabel = "Wróć do dnia startowego", onClick = onClick)
        .padding(start = 4.dp, top = 4.dp, bottom = 4.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.semantics { heading() })
        summary?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
}

/** "Środa • 02.12" - jak tytuł zakładki Plan. */
private fun dayTitle(date: LocalDate): String =
    date.dayOfWeek.getDisplayName(TextStyle.FULL, PL).replaceFirstChar { it.titlecase(PL) } + " • " + date.format(DM)

private val DM: DateTimeFormatter = DateTimeFormatter.ofPattern("dd.MM")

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
        border = if (focused) null else BorderStroke(1.dp, colors.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(Modifier.padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(if (gap.from == gap.to) "${gap.from}" else "${gap.from}–${gap.to}", style = MaterialTheme.typography.titleSmall,
                color = if (focused) colors.onSecondaryContainer else colors.onSurfaceVariant, modifier = Modifier.widthIn(min = 28.dp))
            Text(label, style = MaterialTheme.typography.bodyMedium, fontWeight = if (focused) FontWeight.SemiBold else null,
                color = if (focused) colors.onSecondaryContainer else colors.onSurfaceVariant, modifier = Modifier.weight(1f).padding(start = 8.dp))
            if (from != null && to != null) Text("${from.format(HM)}–${to.format(HM)}", style = MaterialTheme.typography.bodyMedium,
                color = if (focused) colors.onSecondaryContainer else colors.onSurfaceVariant)
        }
    }
}

/** Siatka tygodnia (ta sama co w zakładce Plan) z przedmiotem i oddziałem w kafelku; dotknięcie otwiera salę albo nauczyciela. */
@Composable
private fun ScheduleWeek(
    schedule: SchoolSchedule, monday: LocalDate, focusDate: LocalDate?, modifier: Modifier, onHeading: () -> Unit,
    onLesson: (number: Int, day: Int) -> Unit
) {
    val week = remember(schedule, monday) { weekColumns(schedule, monday) }
    Column(modifier.padding(top = 4.dp)) {
        Box(Modifier.padding(horizontal = 12.dp)) {
            DayHeading("Tydzień ${monday.format(DM)}–${monday.plusDays(4).format(DM)}", null, onHeading)
        }
        pl.zse.bydgoszcz.elektron.presentation.timetable.WeekGrid(
            week, Modifier.fillMaxSize(), notes = emptyMap(), onNote = {},
            onLessonClick = { lesson -> onLesson(lesson.number, lesson.dayOfWeek.isoNumber) },
            focusedDay = focusDate?.takeIf { it >= monday && it <= monday.plusDays(4) }, ownPlan = false
        )
    }
}

/** Plan nauczyciela / sali jako kolumny siatki tygodnia: lekcje w tym samym czasie - jedna lekcja z kilkoma grupami. */
internal fun weekColumns(schedule: SchoolSchedule, monday: LocalDate): List<pl.zse.bydgoszcz.elektron.presentation.timetable.TimetableViewModel.DayColumn> =
    (1..5).map { d ->
        val date = monday.plusDays(d - 1L)
        val lessons = schedule.day(d).groupBy { it.number }.mapNotNull { (number, same) ->
            val bell = schedule.bells[number] ?: return@mapNotNull null
            pl.zse.bydgoszcz.elektron.domain.model.Lesson(
                id = "${schedule.id}|$d|$number", classId = schedule.id, className = "", date = date,
                dayOfWeek = pl.zse.bydgoszcz.elektron.domain.model.DayOfWeek.fromIso(d)!!, number = number,
                timeFrom = bell.first, timeTo = bell.second,
                groups = same.map { l ->
                    val tile = listOfNotNull(l.subject, l.classes.joinToString(", ").ifEmpty { null }).joinToString(" · ").ifEmpty { "Lekcja" }
                    pl.zse.bydgoszcz.elektron.domain.model.LessonGroup(tile, l.teacher, null, null, l.room, null, null, null)
                },
                note = null, substitution = null
            )
        }.sortedBy { it.number }
        pl.zse.bydgoszcz.elektron.presentation.timetable.TimetableViewModel.DayColumn(date, date.dayOfWeek, lessons)
    }

/**
 * Lekcja w planie nauczyciela / sali - wygląd jak w zakładce Plan: karta, numer w kolorze akcentu, trwająca lekcja
 * z obramowaniem, "zostało X min" i paskiem postępu ([now] - bieżąca godzina, gdy lekcja trwa), [badge] - "Za X min".
 */
@Composable
private fun LessonRow(
    lesson: ScheduleLesson, bell: Pair<LocalTime, LocalTime>?, now: LocalTime?, badge: String?, focused: Boolean,
    kind: SchoolSchedule.Kind, changes: List<pl.zse.bydgoszcz.elektron.domain.model.Substitution> = emptyList(),
    teacherName: (String) -> String?, onClick: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val large = LocalDensity.current.fontScale >= 1.5f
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
        border = if (ongoing) BorderStroke(2.dp, emphasis) else null
    ) {
        Row(Modifier.padding(horizontal = 14.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("${lesson.number}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold,
                color = emphasis, textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.widthIn(min = 28.dp))
            Column(Modifier.weight(1f).padding(start = 8.dp)) {
                Text(lesson.subject ?: "Lekcja", style = MaterialTheme.typography.titleMedium, maxLines = if (large) 2 else 1,
                    overflow = TextOverflow.Ellipsis)
                val line = androidx.compose.ui.text.buildAnnotatedString {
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
            if (!large) bell?.let { Times(it, now, Alignment.End, Modifier.widthIn(min = 52.dp).padding(start = 8.dp), subtle, emphasis) }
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
        Text(bellText(bell), style = MaterialTheme.typography.bodyMedium, maxLines = 1, softWrap = false, color = timeColor)
        if (now != null) Text("zostało ${LessonClock.minutesCeil(now, bell.second)} min", style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false, color = emphasis,
            modifier = Modifier.padding(top = 2.dp))
    }
}

/** Inicjał imienia sklejony z nazwiskiem ("J.\u00A0Kowalska") - jak w zakładce Plan. */
private val INITIAL_SPACE = Regex("^(\\p{Lu}\\.) ")

/** Oddział z grupą w zastępstwie ("3D gr. 2"), gdy lekcja ma kilka oddziałów albo zastępstwo jest dla grupy. */
private fun classOf(sub: pl.zse.bydgoszcz.elektron.domain.model.Substitution): String =
    sub.classShortName + (sub.groupNumber?.let { " gr. $it" } ?: "")

/** Sala w planie nauczyciela: numer jako "s. 110", nazwy własne ("Hala2") bez dopisku. */
private fun roomShort(room: String): String = if (room.firstOrNull()?.isDigit() == true) Rooms.label(room) else room

/** "1 lekcja", "3 lekcje", "7 lekcji". */
internal fun lessonsCount(n: Int): String = "$n " + when {
    n == 1 -> "lekcja"
    n % 10 in 2..4 && n % 100 !in 12..14 -> "lekcje"
    else -> "lekcji"
}

/**
 * Szczegóły lekcji z planu nauczyciela / sali (jak w zakładce Plan): dzień, numer i godziny, oddziały, sala i nauczyciel.
 * Sala albo nauczyciel z własnym planem prowadzą do niego. Kilka grup w tym samym czasie - każda osobno.
 * [owner] - nauczyciel albo sala, której plan jest otwarty (w jej planie lekcja nie ma tego pola).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ScheduleLessonSheet(
    schedule: SchoolSchedule, date: LocalDate, number: Int, owner: String,
    teacherName: (String) -> String?,
    substitutions: (LocalDate) -> kotlinx.coroutines.flow.Flow<List<pl.zse.bydgoszcz.elektron.domain.model.Substitution>>,
    onOpen: (String) -> Unit, onDismiss: () -> Unit
) {
    val lessons = remember(schedule, date, number) { schedule.day(date.dayOfWeek.value).filter { it.number == number } }
    val subs by remember(date) { substitutions(date) }.collectAsStateWithLifecycle(initialValue = emptyList())
    val bell = schedule.bells[number]
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
            .padding(start = 24.dp, end = 24.dp, bottom = 24.dp).navigationBarsPadding()) {
            Text(lessons.mapNotNull { it.subject }.distinct().joinToString(" / ").ifEmpty { "Lekcja" },
                style = MaterialTheme.typography.headlineSmall, modifier = Modifier.semantics { heading() })
            Spacer(Modifier.height(16.dp))
            DetailField("Dzień", date.dayOfWeek.getDisplayName(TextStyle.FULL, PL) + ", " + date.format(DateTimeFormatter.ofPattern("dd.MM.yyyy")))
            DetailField("Lekcja", "$number. lekcja" + (bell?.let { " · ${bellText(it)}" } ?: ""))
            if (lessons.isEmpty()) DetailField("Plan", "Tej lekcji nie ma już w planie.")
            lessons.forEachIndexed { i, lesson ->
                if (lessons.size > 1) {
                    if (i > 0) HorizontalDivider(Modifier.padding(vertical = 8.dp))
                    Text(listOfNotNull(lesson.subject, lesson.classes.firstOrNull()).joinToString(" · "), style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(bottom = 8.dp))
                }
                if (lesson.classes.isNotEmpty()) DetailField(if (lesson.classes.size > 1) "Oddziały" else "Oddział", lesson.classes.joinToString(", "))
                if (schedule.kind == SchoolSchedule.Kind.ROOM) DetailField("Sala", owner)
                else lesson.room?.let { room ->
                    DetailField("Sala", roomShort(room), link = lesson.roomId?.let { id -> { onOpen(id) } }, linkLabel = "Pokaż plan sali")
                }
                if (schedule.kind == SchoolSchedule.Kind.TEACHER) DetailField("Nauczyciel", owner)
                else lesson.teacher?.let { code ->
                    val name = lesson.teacherId?.let(teacherName)?.let { "$it ($code)" } ?: code
                    DetailField("Nauczyciel", name, link = lesson.teacherId?.let { id -> { onOpen(id) } }, linkLabel = "Pokaż plan nauczyciela")
                }
                ScheduleSubstitutions.forLesson(lesson, subs).forEach { sub ->
                    DetailField(if (SubstitutionDisplay.freesLesson(sub)) "Zmiana - lekcja się nie odbywa" else "Zastępstwo",
                        listOfNotNull(classOf(sub).takeIf { lesson.classes.size > 1 }, SubstitutionDisplay.headline(sub), SubstitutionDisplay.place(sub),
                            SubstitutionDisplay.notes(sub)).joinToString(" · "), valueColor = MaterialTheme.colorScheme.tertiary)
                }
            }
            Text("Plan ze strony szkoły, zastępstwa ze strony zastępstw (zapisane w aplikacji).", style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
        }
    }
}

/** Pole szczegółów jak w zakładce Plan; z [link] - cały wiersz prowadzi do planu (strzałka po prawej). */
@Composable
private fun DetailField(label: String, value: String, link: (() -> Unit)? = null, linkLabel: String? = null,
    valueColor: Color = Color.Unspecified) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().padding(bottom = if (link == null) 12.dp else 4.dp)
            .then(if (link != null) Modifier.clip(MaterialTheme.shapes.small).clickable(onClickLabel = linkLabel, onClick = link).padding(vertical = 4.dp) else Modifier),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(label.uppercase(), style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.bodyLarge, color = when {
                link != null -> colors.primary
                valueColor != Color.Unspecified -> valueColor
                else -> colors.onSurface
            })
        }
        if (link != null) Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = colors.onSurfaceVariant)
    }
}

@Composable
private fun ScheduleFooter(loaded: pl.zse.bydgoszcz.elektron.data.repository.SchoolSchedulesRepository.Loaded) {
    val lines = buildList {
        loaded.schedule.validFrom?.let { add("Obowiązuje od $it") }
        add("Pobrano ${fetched(loaded.fetchedAt)}")
        if (loaded.offline) add("Bez połączenia - zapisany plan")
    }
    Text(lines.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 8.dp))
}

private fun bellText(bell: Pair<LocalTime, LocalTime>) = "${bell.first.format(HM)}–${bell.second.format(HM)}"

private fun fetched(millis: Long): String {
    val at = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).toLocalDateTime()
    val today = AppClock.today()
    return when (at.toLocalDate()) {
        today -> "dziś, ${at.format(HM)}"
        today.minusDays(1) -> "wczoraj, ${at.format(HM)}"
        else -> at.format(DateTimeFormatter.ofPattern("d.MM, H:mm"))
    }
}

// ---------------------------------------------------------------- Wolne sale

@Composable
private fun FreeRoomsTab(vm: SchoolPlansViewModel, onOpen: (ScheduleTarget) -> Unit) {
    val state by vm.free.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { vm.loadFree() }
    val today = AppClock.today()
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 16.dp)) {
        item(key = "days") {
            ChipRow {
                state.days.forEach { date ->
                    FilterChip(selected = date == state.date, onClick = { vm.selectDay(date) }, label = { Text(dayLabel(date, today)) })
                }
            }
        }
        if (state.bells.isNotEmpty()) item(key = "numbers") {
            // Wybrana lekcja zawsze widoczna (domyślna bywa np. 7., poza ekranem).
            val chips = androidx.compose.foundation.lazy.rememberLazyListState()
            val numbers = state.bells.keys.toList()
            LaunchedEffect(state.number, numbers) {
                val index = numbers.indexOf(state.number)
                if (index >= 0) chips.animateScrollToItem((index - 1).coerceAtLeast(0))
            }
            androidx.compose.foundation.lazy.LazyRow(state = chips, contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(numbers, key = { it }) { number ->
                    val bell = state.bells.getValue(number)
                    FilterChip(selected = number == state.number, onClick = { vm.selectNumber(number) },
                        label = { Text("$number · ${bell.first.format(HM)}") })
                }
            }
        }
        state.progress?.let { (done, total) ->
            item(key = "progress") {
                Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Pobieram plany sal: $done z $total", style = MaterialTheme.typography.bodyMedium)
                    LinearProgressIndicator(progress = { if (total == 0) 0f else done / total.toFloat() }, modifier = Modifier.fillMaxWidth())
                }
            }
        }
        state.error?.let { error ->
            item(key = "error") {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                    Text(error, style = MaterialTheme.typography.bodyMedium)
                    TextButton(onClick = { vm.loadFree(force = true) }) { Text("Spróbuj ponownie") }
                }
            }
        }
        state.dayOff?.let { item(key = "dayoff") { Message("Dzień wolny: $it. Plany sal pokazują zwykły tydzień.") } }
        val result = state.result
        if (result != null && state.progress == null) {
            val bell = state.number?.let { state.bells[it] }
            item(key = "header") {
                Text(
                    "${freeCount(result.free.size)} na ${state.number}. lekcji" + (bell?.let { " (${it.first.format(HM)}–${it.second.format(HM)})" } ?: ""),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 4.dp).semantics { heading() }
                )
            }
            if (result.free.isEmpty()) item(key = "none") { Message("Według planu wszystkie sale są zajęte.") }
            items(result.free, key = { it.id }) { room ->
                Box(Modifier.padding(horizontal = 12.dp, vertical = 3.dp)) {
                    PlanItemCard(lead = room.label, title = roomDescription(room.description),
                        trailing = freeUntil(room, state.number, state.bells), onClickLabel = "Pokaż plan sali") {
                        onOpen(ScheduleTarget(room.id, state.date, state.number))
                    }
                }
            }
            item(key = "footer") {
                val notes = buildList {
                    if (result.bySubstitution.isNotEmpty()) add("Zajęte przez zastępstwa: " + result.bySubstitution.joinToString(", ") { roomTitle(it) } + ".")
                    add("Według planów sal i zastępstw zapisanych w aplikacji. Lekcje odwołane w zastępstwach nie zwalniają sali.")
                    if (result.missing > 0) add("Bez planu ${result.missing} sal - nie udało się ich pobrać.")
                    state.fetchedAt?.let { add("Plany pobrane ${fetched(it)}" + if (state.offline) " (bez połączenia - zapisane)." else ".") }
                }
                Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    notes.forEach { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    TextButton(onClick = { vm.loadFree(force = true) }, contentPadding = PaddingValues(horizontal = 0.dp)) {
                        Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Pobierz plany sal na nowo")
                    }
                }
            }
        }
    }
}

@Composable
private fun ChipRow(content: @Composable RowScope.() -> Unit) {
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp), content = content)
}

private fun dayLabel(date: LocalDate, today: LocalDate): String = when (date) {
    today -> "Dziś"
    today.plusDays(1) -> "Jutro"
    else -> date.dayOfWeek.getDisplayName(TextStyle.SHORT, PL).removeSuffix(".").replaceFirstChar { it.uppercase() } +
        " " + date.format(DateTimeFormatter.ofPattern("d.MM"))
}

/** "1 wolna sala", "3 wolne sale", "12 wolnych sal". */
internal fun freeCount(n: Int): String = "$n " + when {
    n == 1 -> "wolna sala"
    n % 10 in 2..4 && n % 100 !in 12..14 -> "wolne sale"
    else -> "wolnych sal"
}

/** Do kiedy sala jest wolna: "tylko ta lekcja", "do 5. lekcji", "do końca dnia". */
internal fun freeUntil(room: FreeRooms.Room, number: Int?, bells: Map<Int, Pair<LocalTime, LocalTime>>): String = when {
    number == null || room.freeThrough == number -> "tylko ta lekcja"
    room.freeThrough >= (bells.keys.maxOrNull() ?: room.freeThrough) -> "do końca dnia"
    else -> "do ${room.freeThrough}. lekcji"
}
