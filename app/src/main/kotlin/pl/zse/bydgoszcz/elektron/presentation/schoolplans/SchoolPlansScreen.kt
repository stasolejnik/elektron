package pl.zse.bydgoszcz.elektron.presentation.schoolplans

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.SaveableStateHolder
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.time.LocalDate
import pl.zse.bydgoszcz.elektron.presentation.common.ElektronScaffold
import pl.zse.bydgoszcz.elektron.presentation.common.LocalPersonalization
import pl.zse.bydgoszcz.elektron.presentation.common.LocalTopInset
import pl.zse.bydgoszcz.elektron.presentation.common.MAX_CONTENT_WIDTH
import pl.zse.bydgoszcz.elektron.presentation.common.SearchField
import pl.zse.bydgoszcz.elektron.presentation.common.crampedByKeyboard
import pl.zse.bydgoszcz.elektron.presentation.common.glass.GlassIcons
import pl.zse.bydgoszcz.elektron.presentation.common.glass.glassGap
import pl.zse.bydgoszcz.elektron.presentation.common.screenPadding
import pl.zse.bydgoszcz.elektron.presentation.common.theme.LocalGlass

/**
 * Plany szkoły: nauczyciele, sale i wolne sale - pełnoekranowa warstwa w głównym oknie (zob. [SchoolPlansLauncher]).
 * [initialPlan] - od razu plan nauczyciela albo sali (ze szczegółów lekcji, [ScheduleTarget.encoded]), [initialTab] -
 * zakładka listy. Wstecz cofa do poprzedniego planu, potem do list, na końcu zamyka plany.
 */
@Composable
fun SchoolPlansScreen(initialPlan: String? = null, initialTab: Int = 0, vm: SchoolPlansViewModel = hiltViewModel(), onDismiss: () -> Unit) {
    // Otwarte plany (dzień i lekcja - z wolnych sal: ten dzień i wyróżniona lekcja).
    var stack by rememberSaveable { mutableStateOf(listOfNotNull(initialPlan)) }
    val lists = rememberSaveableStateHolder()
    var tab by rememberSaveable { mutableIntStateOf(initialTab) }
    // Wyszukiwanie osobno dla nauczycieli i sal, zostaje po powrocie z planu.
    var queries by rememberSaveable { mutableStateOf(listOf("", "")) }
    // Dzień albo tydzień - wspólne dla kolejnych planów (jak w zakładce Plan).
    var weekMode by rememberSaveable { mutableStateOf(false) }
    val opened = stack.lastOrNull()?.let(::ScheduleTarget)
    LaunchedEffect(opened?.id) { if (opened != null) vm.open(opened.id) else vm.close() }
    // Otwarte ze szczegółów lekcji: Wstecz z pierwszego planu wraca do lekcji, nie do list.
    fun back() { if (stack.size > 1 || (stack.size == 1 && initialPlan == null)) stack = stack.dropLast(1) else onDismiss() }
    /** [from] - plan, z którego otwarto kolejny, z oglądanym dniem: Wstecz wraca właśnie do niego. */
    fun push(target: ScheduleTarget, from: ScheduleTarget? = null) {
        if (target.id == opened?.id && target.date == opened.date) return
        stack = ((if (from == null) stack else stack.dropLast(1) + from.encoded) + target.encoded).takeLast(MAX_STACK)
    }

    BackHandler { back() }
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        // Tablet i poziomo: treść wyśrodkowana, nie na całą szerokość. Boki (wycięcie, pasek z przyciskami) i klawiatura przy
        // wyszukiwaniu tutaj, a góra i dół w ElektronScaffold: w motywie "Szkło" listy przechodzą pod nagłówkiem.
        Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)).imePadding(),
            contentAlignment = Alignment.TopCenter) {
            Box(Modifier.widthIn(max = MAX_CONTENT_WIDTH).fillMaxSize()) {
                if (opened == null) Lists(vm, lists, tab, onTab = { tab = it }, query = queries.getOrElse(tab) { "" },
                    onQuery = { text -> queries = queries.mapIndexed { i, old -> if (i == tab) text else old } }, onOpen = { push(it) }, onClose = onDismiss)
                else ScheduleScreen(vm, opened, weekMode, onWeekMode = { weekMode = it }, onBack = ::back, onOpen = ::push)
            }
        }
    }
}

/**
 * Plan do pokazania: id ("n12", "s65"), opcjonalnie dzień startowy (z wolnych sal i ze szczegółów lekcji), lekcja do
 * wyróżnienia i ostatnio oglądany dzień (po powrocie z kolejnego planu).
 */
internal data class ScheduleTarget(val id: String, val date: LocalDate? = null, val number: Int? = null, val seen: LocalDate? = null) {
    constructor(encoded: String) : this(encoded.substringBefore('|'), day(encoded, 1), encoded.split('|').getOrNull(2)?.toIntOrNull(), day(encoded, 3))
    val encoded: String get() = listOf(id, date?.toEpochDay(), number, seen?.toEpochDay()).joinToString("|") { it?.toString().orEmpty() }

    private companion object {
        fun day(encoded: String, part: Int): LocalDate? = encoded.split('|').getOrNull(part)?.toLongOrNull()?.let(LocalDate::ofEpochDay)
    }
}

private const val MAX_STACK = 12

@Composable
private fun Lists(vm: SchoolPlansViewModel, lists: SaveableStateHolder, tab: Int, onTab: (Int) -> Unit, query: String, onQuery: (String) -> Unit,
    onOpen: (ScheduleTarget) -> Unit, onClose: () -> Unit) {
    ElektronScaffold(topBar = { PlansTopBar {
        // Nagłówek jak na innych ekranach aplikacji (duży tytuł), zamknięcie po lewej.
        if (!crampedByKeyboard()) {
            Row(Modifier.fillMaxWidth().padding(start = 4.dp + glassGap(6.dp), end = 16.dp, top = 8.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                GlassIcons { IconButton(onClick = onClose) { Icon(Icons.Filled.Close, contentDescription = "Zamknij") } }
                Text("Plany szkoły", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(start = 4.dp + glassGap(6.dp)).semantics { heading() })
            }
            SchoolPlanTabs(tab, onTab)
        }
        when (tab) { 0 -> "Szukaj nauczyciela"; 1 -> "Szukaj sali (numer albo przedmiot)"; else -> null }?.let { hint ->
            // Osobne pole dla każdej zakładki: kursor i zaznaczenie nie przechodzą między nimi.
            key(tab) {
                SearchField(query, hint, modifier = Modifier.padding(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 8.dp)
                    .semantics { if (query.isNotEmpty()) contentDescription = hint }, onQuery = onQuery)
            }
        }
    } }) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            lists.SaveableStateProvider(tab) {
                when (tab) {
                    0 -> {
                        val teachers by vm.teachers.collectAsStateWithLifecycle()
                        val aliases = LocalPersonalization.current.teachers
                        SearchList(teachers, query, "Brak listy nauczycieli. Odśwież plan lekcji, gdy będzie internet.",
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
                        SearchList(rooms, query, "Brak listy sal. Odśwież plan lekcji, gdy będzie internet.",
                            matches = { r, q -> searchable(r.label).contains(q) || searchable(r.description.orEmpty()).contains(q) }, itemKey = { it.id }) { r ->
                            PlanItemCard(lead = r.label, title = roomDescription(r.description), subtitle = r.guardians?.let { "opiekun: $it" },
                                onClickLabel = "Pokaż plan sali") { onOpen(ScheduleTarget(r.id)) }
                        }
                    }
                    else -> FreeRoomsTab(vm, onOpen)
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun <T> SearchList(
    items: List<T>?, query: String, empty: String, matches: (T, String) -> Boolean, itemKey: (T) -> Any,
    /** Nagłówki sekcji (np. pierwsza litera nazwiska); null - bez sekcji. */
    section: ((T) -> String)? = null,
    row: @Composable (T) -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val q = remember(query) { searchable(query.trim()) }
    val shown = remember(items, q, matches) { if (q.isEmpty()) items else items?.filter { matches(it, q) } }
    val top = Modifier.padding(top = LocalTopInset.current)
    when {
        shown == null -> Box(top.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        items.isNullOrEmpty() -> Box(top) { Message(empty) }
        shown.isEmpty() -> Box(top) { Message("Nic nie pasuje do „${query.trim()}”.") }
        else -> {
            val listState = key(q) { rememberLazyListState() }
            // Przyklejona litera schowałaby się pod szklanym nagłówkiem - tam litery przewijają się z listą.
            val sticky = LocalGlass.current == null
            LazyColumn(Modifier.fillMaxSize(), state = listState, contentPadding = screenPadding(horizontal = 12.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (section == null || q.isNotEmpty()) items(shown, key = itemKey) { row(it) }
                else shown.groupBy(section).forEach { (letter, group) ->
                    val header: @Composable () -> Unit = {
                        Text(letter, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = colors.primary,
                            modifier = Modifier.fillMaxWidth().background(colors.background).padding(start = 4.dp, top = 6.dp, bottom = 2.dp)
                                .semantics { heading() })
                    }
                    if (sticky) stickyHeader(key = "s_$letter") { header() } else item(key = "s_$letter") { header() }
                    items(group, key = itemKey) { row(it) }
                }
            }
        }
    }
}
