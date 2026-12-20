package pl.zse.bydgoszcz.elektron.presentation.schoolplans

import pl.zse.bydgoszcz.elektron.presentation.common.LocalPersonalization
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.time.LocalDate
import pl.zse.bydgoszcz.elektron.presentation.common.MAX_CONTENT_WIDTH
import androidx.compose.foundation.ExperimentalFoundationApi

/**
 * Plany szkoły: nauczyciele, sale i wolne sale - pełnoekranowa warstwa w głównym oknie (zob. [SchoolPlansLauncher]).
 * [initialId] - od razu plan nauczyciela albo sali (ze szczegółów lekcji), [initialTab] - zakładka listy. Wstecz cofa
 * do poprzedniego planu, potem do list, na końcu zamyka plany.
 */
@Composable
fun SchoolPlansScreen(initialId: String? = null, initialTab: Int = 0, onDismiss: () -> Unit) {
    val vm: SchoolPlansViewModel = hiltViewModel()
    // Otwarte plany jako "id|dzień|lekcja" (dzień i lekcja - z wolnych sal: ten dzień i wyróżniona lekcja).
    var stack by rememberSaveable { mutableStateOf(listOfNotNull(initialId)) }
    val lists = rememberSaveableStateHolder()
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

    BackHandler { back() }
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        // Tablet i poziomo: treść wyśrodkowana, nie na całą szerokość. Wcięcia systemowe (pasek stanu, wycięcie,
        // pasek nawigacji, klawiatura przy wyszukiwaniu) - warstwa leży pod nimi w oknie od krawędzi do krawędzi.
        Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing), contentAlignment = Alignment.TopCenter) {
            Column(Modifier.widthIn(max = MAX_CONTENT_WIDTH).fillMaxSize()) {
                if (opened == null) lists.SaveableStateProvider(tab) {
                    Lists(vm, tab, onTab = { tab = it }, onOpen = ::push, onClose = onDismiss)
                } else ScheduleScreen(vm, opened, weekMode, onWeekMode = { weekMode = it }, onBack = ::back, onOpen = ::push)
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
    SchoolPlanTabs(tab, onTab)
    when (tab) {
        0 -> {
            val teachers by vm.teachers.collectAsStateWithLifecycle()
            val aliases = LocalPersonalization.current.teachers
            SearchList(teachers, "Szukaj nauczyciela", "Brak listy nauczycieli. Odśwież plan lekcji, gdy będzie internet.",
                matches = { p, q ->
                    searchable(p.name).contains(q) || searchable(p.code).contains(q) ||
                        aliases.names[p.name]?.let { searchable(it).contains(q) } == true
                }, itemKey = { it.id },
                section = { it.sortKey.firstOrNull()?.uppercaseChar()?.toString() ?: "#" }) { p ->
                val alias = aliases.names[p.name]
                PlanItemCard(lead = p.code, title = alias ?: p.name, subtitle = p.name.takeIf { alias != null },
                    onClickLabel = "Pokaż plan nauczyciela") { onOpen(ScheduleTarget(p.id)) }
            }
        }
        1 -> {
            val rooms by vm.rooms.collectAsStateWithLifecycle()
            SearchList(rooms, "Szukaj sali (numer albo przedmiot)", "Brak listy sal. Odśwież plan lekcji, gdy będzie internet.",
                matches = { r, q -> searchable(r.label).contains(q) || searchable(r.description.orEmpty()).contains(q) }, itemKey = { it.id }) { r ->
                PlanItemCard(lead = r.label, title = roomDescription(r.description), subtitle = r.guardians?.let { "opiekun: $it" },
                    onClickLabel = "Pokaż plan sali") { onOpen(ScheduleTarget(r.id)) }
            }
        }
        else -> FreeRoomsTab(vm, onOpen)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun <T> SearchList(
    items: List<T>?, hint: String, empty: String, matches: (T, String) -> Boolean, itemKey: (T) -> Any,
    /** Nagłówki sekcji (np. pierwsza litera nazwiska); null - bez sekcji. */
    section: ((T) -> String)? = null,
    row: @Composable (T) -> Unit
) {
    var query by rememberSaveable { mutableStateOf("") }
    val colors = MaterialTheme.colorScheme
    TextField(
        value = query, onValueChange = { query = it },
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 12.dp)
            .semantics { if (query.isNotEmpty()) contentDescription = hint },
        placeholder = { Text(hint, maxLines = 1, overflow = TextOverflow.Ellipsis) }, singleLine = true,
        leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
        trailingIcon = if (query.isNotEmpty()) ({
            IconButton(onClick = { query = "" }) { Icon(Icons.Filled.Close, contentDescription = "Wyczyść") }
        }) else null,
        shape = RoundedCornerShape(28.dp),
        colors = TextFieldDefaults.colors(
            focusedContainerColor = colors.surfaceContainerHigh, unfocusedContainerColor = colors.surfaceContainerHigh,
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent
        ),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search)
    )
    when {
        items == null -> Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        items.isEmpty() -> Message(empty)
        else -> {
            val q = remember(query) { searchable(query.trim()) }
            val shown = remember(items, q, matches) { if (q.isEmpty()) items else items.filter { matches(it, q) } }
            if (shown.isEmpty()) Message("Nic nie pasuje do „${query.trim()}”.")
            val listState = key(q) { rememberLazyListState() }
            LazyColumn(Modifier.fillMaxSize(), state = listState, contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (section == null || q.isNotEmpty()) items(shown, key = itemKey) { row(it) }
                else shown.groupBy(section).forEach { (letter, group) ->
                    stickyHeader(key = "s_$letter") {
                        Text(letter, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = colors.primary,
                            modifier = Modifier.fillMaxWidth().background(colors.background).padding(start = 4.dp, top = 6.dp, bottom = 2.dp)
                                .semantics { heading() })
                    }
                    items(group, key = itemKey) { row(it) }
                }
            }
        }
    }
}
