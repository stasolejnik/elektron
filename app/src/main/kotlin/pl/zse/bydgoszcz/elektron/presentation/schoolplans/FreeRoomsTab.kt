package pl.zse.bydgoszcz.elektron.presentation.schoolplans

import pl.zse.bydgoszcz.elektron.presentation.common.PagingButton
import pl.zse.bydgoszcz.elektron.presentation.common.currentDateFlow
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import pl.zse.bydgoszcz.elektron.domain.model.DateTexts
import pl.zse.bydgoszcz.elektron.domain.model.FreeRooms
import pl.zse.bydgoszcz.elektron.domain.util.AppClock
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import pl.zse.bydgoszcz.elektron.presentation.common.ElektronChip
import pl.zse.bydgoszcz.elektron.presentation.common.screenPadding

/**
 * Wolne sale: wybór dnia (5 najbliższych dni nauki) i lekcji, lista sal wolnych według planów sal i zastępstw,
 * przy każdej - do której lekcji jest wolna. Dotknięcie otwiera plan sali na ten dzień z wyróżnioną lekcją.
 */
@Composable
internal fun FreeRoomsTab(vm: SchoolPlansViewModel, onOpen: (ScheduleTarget) -> Unit) {
    val state by vm.free.collectAsStateWithLifecycle()
    val loadedChanges by vm.changes.collectAsStateWithLifecycle()
    val changes = loadedChanges.orEmpty()
    val today by remember { currentDateFlow() }.collectAsStateWithLifecycle(initialValue = AppClock.today())
    LaunchedEffect(today) { vm.loadFree() }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = screenPadding(horizontal = 0.dp, bottom = 16.dp)) {
        item(key = "days") {
            ChipRow {
                state.days.forEach { date ->
                    ElektronChip(selected = date == state.date, onClick = { vm.selectDay(date) }, label = { Text(dayLabel(date, today)) })
                }
            }
        }
        changes[state.date]?.let { item(key = "schoolChange") { Message(it.summary()) } }
        if (state.bells.isNotEmpty()) item(key = "numbers") {
            // Wybrana lekcja zawsze widoczna (domyślna bywa np. 7., poza ekranem).
            val chips = rememberLazyListState()
            val numbers = state.bells.keys.toList()
            LaunchedEffect(state.number, numbers) {
                val index = numbers.indexOf(state.number)
                if (index >= 0) chips.animateScrollToItem((index - 1).coerceAtLeast(0))
            }
            LazyRow(state = chips, contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(numbers, key = { it }) { number ->
                    val bell = state.bells.getValue(number)
                    ElektronChip(selected = number == state.number, onClick = { vm.selectNumber(number) },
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
                    PagingButton("Spróbuj ponownie", retry = true) { vm.loadFree(force = true) }
                }
            }
        }
        state.dayOff?.let { item(key = "dayoff") { Message("Dzień wolny: $it. Plany sal pokazują zwykły tydzień.") } }
        val result = state.result
        if (result != null && state.progress == null) {
            val bell = state.number?.let { state.bells[it] }
            item(key = "header") {
                Text(
                    "${freeCount(result.free.size)} na ${state.number}. lekcji" + (bell?.let { " (${DateTexts.hours(it.first, it.second)})" } ?: ""),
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
                    if (state.pageChanged) add(SchoolPlansViewModel.PAGE_CHANGED + " Wynik może być niepełny.")
                    else if (result.missing == 1) add("Nie udało się pobrać planu jednej sali.")
                    else if (result.missing > 1) add("Nie udało się pobrać planów ${result.missing} sal.")
                    if (state.refreshing) add("Sprawdzam, czy plany sal się zmieniły…")
                    else state.fetchedAt?.let { add("Plany pobrane ${fetched(it)}" + if (state.offline) " (bez połączenia - zapisane)." else ".") }
                }
                Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    notes.forEach { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    PagingButton("Odśwież plany sal", loading = state.refreshing, retry = true) {
                        vm.loadFree(force = true)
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
