package pl.zse.bydgoszcz.elektron.presentation.schoolplans

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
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
import pl.zse.bydgoszcz.elektron.domain.model.Rooms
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
    var stack by rememberSaveable { mutableStateOf(listOfNotNull(initialId)) }
    var tab by rememberSaveable { mutableIntStateOf(initialTab) }
    val opened = stack.lastOrNull()
    LaunchedEffect(opened) { if (opened != null) vm.open(opened) else vm.close() }
    // Otwarte ze szczegółów lekcji: Wstecz z pierwszego planu wraca do lekcji, nie do list.
    fun back() { if (stack.size > 1 || (stack.size == 1 && initialId == null)) stack = stack.dropLast(1) else onDismiss() }
    fun push(id: String) { if (id != stack.lastOrNull()) stack = (stack + id).takeLast(MAX_STACK) }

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
                else ScheduleScreen(vm, opened, canGoBack = true, onBack = ::back, onOpen = ::push)
            }
          }
        }
    }
}

private const val MAX_STACK = 12

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Lists(vm: SchoolPlansViewModel, tab: Int, onTab: (Int) -> Unit, onOpen: (String) -> Unit, onClose: () -> Unit) {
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
                matches = { p, q -> p.name.contains(q, true) || p.code.contains(q, true) }, key = { it.id },
                section = { it.sortKey.firstOrNull()?.uppercaseChar()?.toString() ?: "#" }) { p ->
                PlanItemCard(lead = p.code, title = p.name, onClickLabel = "Pokaż plan nauczyciela") { onOpen(p.id) }
            }
        }
        1 -> {
            val rooms by vm.rooms.collectAsStateWithLifecycle()
            SearchList(rooms, "Szukaj sali (numer albo przedmiot)", "Brak listy sal. Odśwież plan lekcji, gdy będzie internet.",
                matches = { r, q -> r.label.contains(q, true) || r.description?.contains(q, true) == true }, key = { it.id }) { r ->
                PlanItemCard(lead = r.label, title = roomDescription(r.description), subtitle = r.guardians?.let { "opiekun: $it" },
                    onClickLabel = "Pokaż plan sali") { onOpen(r.id) }
            }
        }
        else -> FreeRoomsTab(vm, onOpen)
    }
}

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
            val q = query.trim()
            val shown = remember(items, q) { if (q.isEmpty()) items else items.filter { matches(it, q) } }
            if (shown.isEmpty()) Message("Nic nie pasuje do „$q”.")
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
private fun ScheduleScreen(vm: SchoolPlansViewModel, id: String, canGoBack: Boolean, onBack: () -> Unit, onOpen: (String) -> Unit) {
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
        place != null -> listOfNotNull("Sala", place.description).joinToString(" · ")
        else -> null
    }

    Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        if (canGoBack) IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Wstecz") }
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
    val todayIndex = today.dayOfWeek.value.takeIf { it in 1..5 } ?: 1
    // 0 - dzień nie wybrany: dziś, a po ostatniej lekcji z tego planu - następny dzień nauki (jak w zakładce Plan).
    var chosenDay by rememberSaveable(id) { mutableIntStateOf(0) }
    val lastBell = (state as? SchoolPlansViewModel.ScheduleState.Ready)?.loaded?.schedule?.bells?.values?.maxOfOrNull { it.second }
    val day = chosenDay.takeIf { it != 0 } ?: if (today.dayOfWeek.value in 1..5 && lastBell != null && AppClock.time() >= lastBell)
        todayIndex % 5 + 1 else todayIndex
    AdaptiveTabs(day - 1) {
        (1..5).forEach { d ->
            val name = java.time.DayOfWeek.of(d).getDisplayName(TextStyle.SHORT, PL).removeSuffix(".").replaceFirstChar { it.uppercase() }
            Tab(selected = day == d, onClick = { chosenDay = d }, text = { Text(name, maxLines = 1) })
        }
    }

    when (state) {
        SchoolPlansViewModel.ScheduleState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        is SchoolPlansViewModel.ScheduleState.Failed -> Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Nie udało się pobrać planu. ${state.message}", style = MaterialTheme.typography.bodyMedium)
            TextButton(onClick = { vm.open(id, force = true) }) { Text("Spróbuj ponownie") }
        }
        is SchoolPlansViewModel.ScheduleState.Ready -> {
            val schedule = state.loaded.schedule
            val lessons = remember(schedule, day) { schedule.day(day) }
            val now by rememberNow()
            val live = now.toLocalDate() == today && day == todayIndex
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (lessons.isEmpty()) item { Message("Brak lekcji w tym dniu.") }
                items(lessons, key = { "${it.number}|${it.classes}|${it.subject}|${it.room}|${it.teacher}" }) { lesson ->
                    val bell = schedule.bells[lesson.number]
                    val ongoing = live && bell != null && now.toLocalTime() >= bell.first && now.toLocalTime() < bell.second
                    LessonRow(lesson, bell, ongoing, schedule.kind, teacherName = { tid -> teachers?.firstOrNull { it.id == tid }?.name }, onOpen = onOpen)
                }
                item { ScheduleFooter(state.loaded) }
            }
        }
    }
}

@Composable
private fun LessonRow(
    lesson: ScheduleLesson, bell: Pair<LocalTime, LocalTime>?, ongoing: Boolean, kind: SchoolSchedule.Kind,
    teacherName: (String) -> String?, onOpen: (String) -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val large = LocalDensity.current.fontScale >= 1.5f
    // Druga linia: oddziały i sala (plan nauczyciela) albo oddziały i nauczyciel (plan sali). Dotknięcie karty
    // otwiera plan tej sali / tego nauczyciela.
    val linkId = if (kind == SchoolSchedule.Kind.TEACHER) lesson.roomId else lesson.teacherId
    val linkText = if (kind == SchoolSchedule.Kind.TEACHER) lesson.room?.let(Rooms::label)
        else lesson.teacher?.let { code -> lesson.teacherId?.let(teacherName)?.let { "$it ($code)" } ?: code }
    val open = linkId?.let { id -> Modifier.clickable(onClickLabel = if (kind == SchoolSchedule.Kind.TEACHER) "Pokaż plan sali" else "Pokaż plan nauczyciela") { onOpen(id) } } ?: Modifier
    Surface(
        shape = MaterialTheme.shapes.large,
        color = if (ongoing) colors.primaryContainer else colors.surfaceContainerHighest,
        contentColor = if (ongoing) colors.onPrimaryContainer else colors.onSurface,
        modifier = Modifier.fillMaxWidth().clip(MaterialTheme.shapes.large).then(open)
    ) {
        Row(Modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("${lesson.number}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold,
                color = if (ongoing) colors.onPrimaryContainer else colors.primary, modifier = Modifier.widthIn(min = 28.dp))
            Column(Modifier.weight(1f)) {
                Text(lesson.subject ?: "Lekcja", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                val subtle = if (ongoing) colors.onPrimaryContainer.copy(alpha = 0.8f) else colors.onSurfaceVariant
                Text(listOfNotNull(lesson.classes.joinToString(", ").ifEmpty { null }, linkText).joinToString(" · "),
                    style = MaterialTheme.typography.bodyMedium, color = subtle)
                // Duża czcionka: godziny pod treścią zamiast w kolumnie obok (jak w zakładce Plan).
                if (large) bell?.let { Text(bellText(it), style = MaterialTheme.typography.bodyMedium, color = subtle) }
            }
            if (!large) bell?.let {
                Text(bellText(it), style = MaterialTheme.typography.bodyMedium,
                    color = if (ongoing) colors.onPrimaryContainer else colors.onSurfaceVariant, modifier = Modifier.padding(start = 8.dp))
            }
        }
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
private fun FreeRoomsTab(vm: SchoolPlansViewModel, onOpen: (String) -> Unit) {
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
            ChipRow {
                state.bells.forEach { (number, bell) ->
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
                        trailing = freeUntil(room, state.number, state.bells), onClickLabel = "Pokaż plan sali") { onOpen(room.id) }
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
